package com.kuronami.revox.core.raster;

import com.kuronami.revox.core.grid.VoxelColor;
import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.mesh.BakedVoxelMesh;
import java.util.Arrays;

/**
 * Exact 6-connected 3D-DDA supercover rasterizer for 1D lines and polylines.
 *
 * <p>Consecutive painted cells always differ by exactly one axis step (Manhattan distance 1).
 * For short lines fitting inside a 36^3 {@link VoxelField} (span <= 2.25 blocks),
 * {@link #rasterizePolyline} and {@link #paintPolyline} populate a {@link VoxelField}.
 * For unbounded polylines of arbitrary length (e.g., 1..8 block hanging chains, 48-block leashes,
 * fishing lines), {@link #meshPolyline} rasterizes and 6-neighbour-culls directly into a
 * {@link BakedVoxelMesh} with zero 36^3 truncation, zero dropped voxels, and strict CCW outward
 * winding. Non-finite coordinates are rejected safely.</p>
 */
public final class LineVoxelizer {
    public static final double LINE_VOXEL = 1.0 / 16.0;
    private static final float VOXEL_F = 1.0f / 16.0f;
    private static final int SIZE = VoxelField.SIZE;
    private static final int SHADOW_COLOR = VoxelColor.FLAG_OCCUPIED | VoxelColor.RGB_MASK;
    private static final long COORD_BIAS = 1_048_576L; // 2^20; supports +/-1M voxels (~65k blocks)
    private static final long EMPTY_KEY = Long.MIN_VALUE;

    private int[] pathX = new int[1024];
    private int[] pathY = new int[1024];
    private int[] pathZ = new int[1024];
    private int pathCount;
    private int lastRasterizedVoxels;

    // Reusable open-addressed hash table for unbounded 6-neighbor culling in meshPolyline.
    private long[] hashKeys = new long[2048];
    private int[] hashColors = new int[2048];
    private int hashMask = 2047;

    public LineVoxelizer() {
        Arrays.fill(hashKeys, EMPTY_KEY);
    }

    public int lastRasterizedVoxels() {
        return lastRasterizedVoxels;
    }

    public int lastPathLength() {
        return pathCount;
    }

    public void rasterizePolyline(VoxelField field, double[] points, int pointCount,
                                  int[] colorPattern, int patternRepeatVoxels) {
        rasterizeInternal(field, points, pointCount, colorPattern, patternRepeatVoxels, true);
    }

    /**
     * Paints a 6-connected polyline into an already-reset {@code field} without clearing existing
     * voxels.
     */
    public void paintPolyline(VoxelField field, double[] points, int pointCount,
                              int[] colorPattern, int patternRepeatVoxels) {
        rasterizeInternal(field, points, pointCount, colorPattern, patternRepeatVoxels, false);
    }

    /**
     * Unbounded 6-connected polyline rasterizer + 6-neighbor-culled mesher: supports ropes,
     * fishing lines, and chains of arbitrary length (e.g. 8.5B chains, 48B leashes) with zero
     * 36^3 truncation and strict CCW outward winding.
     */
    public void meshPolyline(double[] points, int pointCount,
                             int[] colorPattern, int patternRepeatVoxels,
                             BakedVoxelMesh colorOut, BakedVoxelMesh shadowOut) {
        if (colorOut != null) {
            colorOut.clear();
        }
        if (shadowOut != null) {
            shadowOut.clear();
        }
        pathCount = 0;
        lastRasterizedVoxels = 0;
        if (points == null || pointCount < 2 || points.length < pointCount * 3) {
            return;
        }
        for (int s = 0; s < pointCount - 1; s++) {
            int a = s * 3;
            int b = a + 3;
            double x0 = points[a], y0 = points[a + 1], z0 = points[a + 2];
            double x1 = points[b], y1 = points[b + 1], z1 = points[b + 2];
            if (!Double.isFinite(x0) || !Double.isFinite(y0) || !Double.isFinite(z0)
                    || !Double.isFinite(x1) || !Double.isFinite(y1) || !Double.isFinite(z1)) {
                continue;
            }
            traceSegment(x0 * 16.0, y0 * 16.0, z0 * 16.0, x1 * 16.0, y1 * 16.0, z1 * 16.0);
        }
        if (pathCount == 0) {
            return;
        }

        // Size open-addressed hash table to <= 50% load factor.
        int needed = Math.max(64, Integer.highestOneBit(pathCount * 3) << 1);
        if (hashKeys.length < needed) {
            hashKeys = new long[needed];
            hashColors = new int[needed];
            hashMask = needed - 1;
        }
        Arrays.fill(hashKeys, EMPTY_KEY);

        int repeat = Math.max(1, patternRepeatVoxels);
        int patternLen = (colorPattern == null || colorPattern.length == 0) ? 1 : colorPattern.length;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        // Deduplicate into hash set while preserving color order.
        int uniqueCount = 0;
        for (int i = 0; i < pathCount; i++) {
            int vx = pathX[i];
            int vy = pathY[i];
            int vz = pathZ[i];
            long key = packKey(vx, vy, vz);
            int rgb = (colorPattern == null || colorPattern.length == 0)
                    ? 0xFFFFFF
                    : (colorPattern[(i / repeat) % patternLen] & 0xFFFFFF);
            int packed = VoxelColor.packRgb(rgb, false);
            if (putVoxel(key, packed)) {
                pathX[uniqueCount] = vx;
                pathY[uniqueCount] = vy;
                pathZ[uniqueCount] = vz;
                uniqueCount++;
                if (vx < minX) minX = vx;
                if (vy < minY) minY = vy;
                if (vz < minZ) minZ = vz;
                if (vx > maxX) maxX = vx;
                if (vy > maxY) maxY = vy;
                if (vz > maxZ) maxZ = vz;
            }
        }
        lastRasterizedVoxels = uniqueCount;
        if (uniqueCount == 0) {
            return;
        }

        for (int i = 0; i < uniqueCount; i++) {
            int vx = pathX[i];
            int vy = pathY[i];
            int vz = pathZ[i];
            int color = getVoxel(packKey(vx, vy, vz));
            float xa = vx * VOXEL_F;
            float xb = (vx + 1) * VOXEL_F;
            float ya = vy * VOXEL_F;
            float yb = (vy + 1) * VOXEL_F;
            float za = vz * VOXEL_F;
            float zb = (vz + 1) * VOXEL_F;

            if (!hasVoxel(packKey(vx + 1, vy, vz))) {
                emit(colorOut, shadowOut, xb, ya, zb, xb, ya, za, xb, yb, za, xb, yb, zb, color, (byte) 0);
            }
            if (!hasVoxel(packKey(vx - 1, vy, vz))) {
                emit(colorOut, shadowOut, xa, ya, za, xa, ya, zb, xa, yb, zb, xa, yb, za, color, (byte) 1);
            }
            if (!hasVoxel(packKey(vx, vy + 1, vz))) {
                emit(colorOut, shadowOut, xa, yb, za, xa, yb, zb, xb, yb, zb, xb, yb, za, color, (byte) 2);
            }
            if (!hasVoxel(packKey(vx, vy - 1, vz))) {
                emit(colorOut, shadowOut, xa, ya, za, xb, ya, za, xb, ya, zb, xa, ya, zb, color, (byte) 3);
            }
            if (!hasVoxel(packKey(vx, vy, vz + 1))) {
                emit(colorOut, shadowOut, xa, ya, zb, xb, ya, zb, xb, yb, zb, xa, yb, zb, color, (byte) 4);
            }
            if (!hasVoxel(packKey(vx, vy, vz - 1))) {
                emit(colorOut, shadowOut, xb, ya, za, xa, ya, za, xa, yb, za, xb, yb, za, color, (byte) 5);
            }
        }

        float bMinX = minX * VOXEL_F, bMinY = minY * VOXEL_F, bMinZ = minZ * VOXEL_F;
        float bMaxX = (maxX + 1) * VOXEL_F, bMaxY = (maxY + 1) * VOXEL_F, bMaxZ = (maxZ + 1) * VOXEL_F;
        if (colorOut != null && colorOut.quadCount() > 0) {
            colorOut.setBounds(bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ);
        }
        if (shadowOut != null && shadowOut.quadCount() > 0) {
            shadowOut.setBounds(bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ);
        }
    }

    private static void emit(BakedVoxelMesh colorOut, BakedVoxelMesh shadowOut,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             int color, byte dir) {
        if (colorOut != null) {
            colorOut.addQuadFast(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, color, dir);
        }
        if (shadowOut != null) {
            shadowOut.addQuadFast(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, SHADOW_COLOR, dir);
        }
    }

    private static long packKey(int vx, int vy, int vz) {
        return (((vx + COORD_BIAS) & 0x1FFFFFL) << 42)
                | (((vy + COORD_BIAS) & 0x1FFFFFL) << 21)
                | ((vz + COORD_BIAS) & 0x1FFFFFL);
    }

    private static int mixSlot(long key, int mask) {
        long h = key ^ (key >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return (int) h & mask;
    }

    private boolean putVoxel(long key, int color) {
        int slot = mixSlot(key, hashMask);
        while (true) {
            long k = hashKeys[slot];
            if (k == EMPTY_KEY) {
                hashKeys[slot] = key;
                hashColors[slot] = color;
                return true;
            }
            if (k == key) {
                hashColors[slot] = color;
                return false;
            }
            slot = (slot + 1) & hashMask;
        }
    }

    private boolean hasVoxel(long key) {
        int slot = mixSlot(key, hashMask);
        while (true) {
            long k = hashKeys[slot];
            if (k == EMPTY_KEY) {
                return false;
            }
            if (k == key) {
                return true;
            }
            slot = (slot + 1) & hashMask;
        }
    }

    private int getVoxel(long key) {
        int slot = mixSlot(key, hashMask);
        while (true) {
            long k = hashKeys[slot];
            if (k == EMPTY_KEY) {
                return 0;
            }
            if (k == key) {
                return hashColors[slot];
            }
            slot = (slot + 1) & hashMask;
        }
    }

    private void rasterizeInternal(VoxelField field, double[] points, int pointCount,
                                   int[] colorPattern, int patternRepeatVoxels,
                                   boolean resetField) {
        if (field == null) {
            return;
        }
        pathCount = 0;
        lastRasterizedVoxels = 0;
        if (points == null || pointCount < 2 || points.length < pointCount * 3) {
            if (resetField) {
                field.reset(0, 0, 0);
            }
            return;
        }
        for (int s = 0; s < pointCount - 1; s++) {
            int a = s * 3;
            int b = a + 3;
            double x0 = points[a], y0 = points[a + 1], z0 = points[a + 2];
            double x1 = points[b], y1 = points[b + 1], z1 = points[b + 2];
            if (!Double.isFinite(x0) || !Double.isFinite(y0) || !Double.isFinite(z0)
                    || !Double.isFinite(x1) || !Double.isFinite(y1) || !Double.isFinite(z1)) {
                continue;
            }
            traceSegment(x0 * 16.0, y0 * 16.0, z0 * 16.0, x1 * 16.0, y1 * 16.0, z1 * 16.0);
        }
        if (pathCount == 0) {
            if (resetField) {
                field.reset(0, 0, 0);
            }
            return;
        }

        if (resetField) {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            int maxZ = Integer.MIN_VALUE;
            for (int i = 0; i < pathCount; i++) {
                int x = pathX[i];
                int y = pathY[i];
                int z = pathZ[i];
                if (x < minX) minX = x;
                if (y < minY) minY = y;
                if (z < minZ) minZ = z;
                if (x > maxX) maxX = x;
                if (y > maxY) maxY = y;
                if (z > maxZ) maxZ = z;
            }
            int spanX = maxX - minX + 1;
            int spanY = maxY - minY + 1;
            int spanZ = maxZ - minZ + 1;
            int padX = spanX < SIZE ? (SIZE - spanX) / 2 : 0;
            int padY = spanY < SIZE ? (SIZE - spanY) / 2 : 0;
            int padZ = spanZ < SIZE ? (SIZE - spanZ) / 2 : 0;
            field.reset(minX - padX, minY - padY, minZ - padZ);
        }

        int repeat = Math.max(1, patternRepeatVoxels);
        int patternLen = (colorPattern == null || colorPattern.length == 0) ? 1 : colorPattern.length;
        for (int i = 0; i < pathCount; i++) {
            int rgb;
            if (colorPattern == null || colorPattern.length == 0) {
                rgb = 0xFFFFFF;
            } else {
                rgb = colorPattern[(i / repeat) % patternLen] & 0xFFFFFF;
            }
            field.setWorldVoxel(pathX[i], pathY[i], pathZ[i], VoxelColor.packRgb(rgb, false));
            lastRasterizedVoxels++;
        }
    }

    private void traceSegment(double sx, double sy, double sz, double ex, double ey, double ez) {
        if (!Double.isFinite(sx) || !Double.isFinite(sy) || !Double.isFinite(sz)
                || !Double.isFinite(ex) || !Double.isFinite(ey) || !Double.isFinite(ez)) {
            return;
        }
        // Guard against pathological segments (> 4096 voxels = 256 blocks) that could exhaust memory.
        double segLen = Math.abs(ex - sx) + Math.abs(ey - sy) + Math.abs(ez - sz);
        if (segLen > 4096.0) {
            return;
        }
        int cx = fastFloor(sx);
        int cy = fastFloor(sy);
        int cz = fastFloor(sz);
        append(cx, cy, cz);

        double dx = ex - sx;
        double dy = ey - sy;
        double dz = ez - sz;

        int stepX = dx > 0.0 ? 1 : (dx < 0.0 ? -1 : 0);
        int stepY = dy > 0.0 ? 1 : (dy < 0.0 ? -1 : 0);
        int stepZ = dz > 0.0 ? 1 : (dz < 0.0 ? -1 : 0);

        double tDeltaX = stepX != 0 ? Math.abs(1.0 / dx) : Double.POSITIVE_INFINITY;
        double tDeltaY = stepY != 0 ? Math.abs(1.0 / dy) : Double.POSITIVE_INFINITY;
        double tDeltaZ = stepZ != 0 ? Math.abs(1.0 / dz) : Double.POSITIVE_INFINITY;
        double tMaxX = stepX > 0 ? (cx + 1 - sx) / dx : (stepX < 0 ? (cx - sx) / dx : Double.POSITIVE_INFINITY);
        double tMaxY = stepY > 0 ? (cy + 1 - sy) / dy : (stepY < 0 ? (cy - sy) / dy : Double.POSITIVE_INFINITY);
        double tMaxZ = stepZ > 0 ? (cz + 1 - sz) / dz : (stepZ < 0 ? (cz - sz) / dz : Double.POSITIVE_INFINITY);

        final double eps = 1e-9;
        int maxSteps = (int) Math.ceil(segLen) + 16;
        int steps = 0;
        while (steps++ < maxSteps) {
            double tMin = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
            if (!(tMin < 1.0 - eps)) {
                break;
            }
            boolean hitX = tMaxX <= tMin + eps;
            boolean hitY = tMaxY <= tMin + eps;
            boolean hitZ = tMaxZ <= tMin + eps;
            if (hitX) {
                cx += stepX;
                append(cx, cy, cz);
                tMaxX += tDeltaX;
            }
            if (hitY) {
                cy += stepY;
                append(cx, cy, cz);
                tMaxY += tDeltaY;
            }
            if (hitZ) {
                cz += stepZ;
                append(cx, cy, cz);
                tMaxZ += tDeltaZ;
            }
        }

        // Guarantee the exact endpoint cell is included through 6-connected steps.
        int tx = fastFloor(ex);
        int ty = fastFloor(ey);
        int tz = fastFloor(ez);
        connectTo(tx, ty, tz);
    }

    private void connectTo(int tx, int ty, int tz) {
        int x = pathX[pathCount - 1];
        int y = pathY[pathCount - 1];
        int z = pathZ[pathCount - 1];
        while (x != tx || y != ty || z != tz) {
            if (x != tx) {
                x += tx > x ? 1 : -1;
            } else if (y != ty) {
                y += ty > y ? 1 : -1;
            } else {
                z += tz > z ? 1 : -1;
            }
            append(x, y, z);
        }
    }

    private void append(int x, int y, int z) {
        if (pathCount > 0
                && pathX[pathCount - 1] == x
                && pathY[pathCount - 1] == y
                && pathZ[pathCount - 1] == z) {
            return;
        }
        if (pathCount >= pathX.length) {
            int next = pathX.length * 2;
            pathX = Arrays.copyOf(pathX, next);
            pathY = Arrays.copyOf(pathY, next);
            pathZ = Arrays.copyOf(pathZ, next);
        }
        int i = pathCount++;
        pathX[i] = x;
        pathY[i] = y;
        pathZ[i] = z;
    }

    private static int fastFloor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
