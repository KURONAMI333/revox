package com.kuronami.revox.core.mesh;

import java.util.Arrays;

import com.kuronami.revox.core.grid.VoxelColor;
import com.kuronami.revox.core.grid.VoxelField;

/**
 * Sparse occupied-voxel 6-neighbour culling + O(k) 2D greedy mesher.
 *
 * <p>Visits only {@code field.occupiedIndices[0..occupiedCount-1]} in a single pass to cull
 * hidden internal faces and scatter exposed faces into per-(direction, slice) linked buckets,
 * then runs O(k) greedy merging directly on a power-of-2-strided 2D mask ({@code (v << 6) | u})
 * with zero per-call allocations and zero integer divisions. Every quad is emitted with strict
 * CCW outward winding (0:+X, 1:-X, 2:+Y, 3:-Y, 4:+Z, 5:-Z).</p>
 */
public final class VoxelMesher {
    private static final float VOXEL = 1.0f / 16.0f;
    private static final int SIZE = VoxelField.SIZE;
    private static final int STRIDE_Z = SIZE;
    private static final int STRIDE_Y = SIZE * SIZE;
    private static final int BUCKET_STRIDE = 64;
    private static final int BUCKET_COUNT = 6 * BUCKET_STRIDE; // 384
    private static final int MASK_STRIDE = 64;

    private final int[] bucketHead = new int[BUCKET_COUNT];
    private final int[] bucketCount = new int[BUCKET_COUNT];
    private final int[] activeBuckets = new int[BUCKET_COUNT];
    private int activeBucketCount;

    private int[] faceNext = new int[4096];
    private int[] faceUV = new int[4096];    // (v << 6) | u
    private int[] faceColor = new int[4096];
    private int faceCount;

    // Power-of-2 strided 2D mask (36 rows * 64 cols = 2304 ints = 9KB, stays hot in L1).
    private final int[] mask = new int[SIZE * MASK_STRIDE];
    private long lastScannedCells;

    public VoxelMesher() {
        Arrays.fill(bucketHead, -1);
    }

    public long lastScannedCells() {
        return lastScannedCells;
    }

    private static final int SHADOW_COLOR = VoxelColor.FLAG_OCCUPIED | VoxelColor.RGB_MASK;

    public void mesh(VoxelField field, BakedVoxelMesh out) {
        meshInternal(field, out, null, false);
    }

    /**
     * Single-silhouette mesh: every exposed face is emitted with one constant color so greedy
     * merging combines adjacent faces regardless of their pattern / emissive values. Strict CCW
     * outward winding is preserved and bounds are updated just like {@link #mesh}.
     */
    public void meshShadowSilhouette(VoxelField field, BakedVoxelMesh out) {
        meshInternal(field, null, out, true);
    }

    /**
     * Fused single-pass mesher: performs 6-neighbour culling once and emits both the full-color
     * mesh and the single-silhouette shadow mesh in one pass.
     */
    public void meshWithShadow(VoxelField field, BakedVoxelMesh colorOut, BakedVoxelMesh shadowOut) {
        meshInternal(field, colorOut, shadowOut, false);
    }

    private void meshInternal(VoxelField field, BakedVoxelMesh colorOut, BakedVoxelMesh shadowOut,
                              boolean shadowOnly) {
        if (colorOut != null) {
            colorOut.clear();
        }
        if (shadowOut != null) {
            shadowOut.clear();
        }
        lastScannedCells = 0;
        if (field == null || field.isEmpty()) {
            return;
        }
        int occCount = field.occupiedCount;
        int[] occ = field.occupiedIndices;
        int[] coords = field.occupiedCoords;
        int[] cells = field.cells;
        int[] stamp = field.stamp;
        int gen = field.gen;

        faceCount = 0;
        activeBucketCount = 0;
        lastScannedCells = occCount;

        boolean strictlyInterior = field.activeMinX > 0 && field.activeMaxX < SIZE - 1
                && field.activeMinY > 0 && field.activeMaxY < SIZE - 1
                && field.activeMinZ > 0 && field.activeMaxZ < SIZE - 1;

        if (strictlyInterior) {
            for (int i = 0; i < occCount; i++) {
                int idx = occ[i];
                int c = cells[idx];
                if (c == 0) continue;
                int color = shadowOnly ? SHADOW_COLOR : c;
                int packed = coords[i];
                int x = packed & 63;
                int z = (packed >>> 6) & 63;
                int y = packed >>> 12;

                if (stamp[idx + 1] != gen || cells[idx + 1] == 0) addFace(0, x, z, y, color);
                if (stamp[idx - 1] != gen || cells[idx - 1] == 0) addFace(1, x, z, y, color);
                if (stamp[idx + STRIDE_Y] != gen || cells[idx + STRIDE_Y] == 0) addFace(2, y, x, z, color);
                if (stamp[idx - STRIDE_Y] != gen || cells[idx - STRIDE_Y] == 0) addFace(3, y, x, z, color);
                if (stamp[idx + STRIDE_Z] != gen || cells[idx + STRIDE_Z] == 0) addFace(4, z, x, y, color);
                if (stamp[idx - STRIDE_Z] != gen || cells[idx - STRIDE_Z] == 0) addFace(5, z, x, y, color);
            }
        } else {
            for (int i = 0; i < occCount; i++) {
                int idx = occ[i];
                int c = cells[idx];
                if (c == 0) continue;
                int color = shadowOnly ? SHADOW_COLOR : c;
                int packed = coords[i];
                int x = packed & 63;
                int z = (packed >>> 6) & 63;
                int y = packed >>> 12;

                if (x == SIZE - 1 || stamp[idx + 1] != gen || cells[idx + 1] == 0) addFace(0, x, z, y, color);
                if (x == 0 || stamp[idx - 1] != gen || cells[idx - 1] == 0) addFace(1, x, z, y, color);
                if (y == SIZE - 1 || stamp[idx + STRIDE_Y] != gen || cells[idx + STRIDE_Y] == 0) addFace(2, y, x, z, color);
                if (y == 0 || stamp[idx - STRIDE_Y] != gen || cells[idx - STRIDE_Y] == 0) addFace(3, y, x, z, color);
                if (z == SIZE - 1 || stamp[idx + STRIDE_Z] != gen || cells[idx + STRIDE_Z] == 0) addFace(4, z, x, y, color);
                if (z == 0 || stamp[idx - STRIDE_Z] != gen || cells[idx - STRIDE_Z] == 0) addFace(5, z, x, y, color);
            }
        }

        // O(k) greedy merge per active (dir, slice) bucket directly on mask[uv].
        for (int bIdx = 0; bIdx < activeBucketCount; bIdx++) {
            int bucket = activeBuckets[bIdx];
            int d = bucket >>> 6;
            int slice = bucket & 63;
            int head = bucketHead[bucket];
            int count = bucketCount[bucket];
            bucketHead[bucket] = -1;
            bucketCount[bucket] = 0;

            if (count == 1) {
                int uv = faceUV[head];
                int u0 = uv & 63;
                int v0 = uv >>> 6;
                if (colorOut != null) {
                    emitDir(colorOut, field, d, slice, u0, u0 + 1, v0, v0 + 1, faceColor[head]);
                }
                if (shadowOut != null) {
                    emitDir(shadowOut, field, d, slice, u0, u0 + 1, v0, v0 + 1, SHADOW_COLOR);
                }
                continue;
            }

            if (colorOut != null) {
                greedyBucket(colorOut, field, d, slice, head, false);
            }
            if (shadowOut != null) {
                greedyBucket(shadowOut, field, d, slice, head, true);
            }
        }

        float bMinX = (field.originVx + field.activeMinX) * VOXEL;
        float bMinY = (field.originVy + field.activeMinY) * VOXEL;
        float bMinZ = (field.originVz + field.activeMinZ) * VOXEL;
        float bMaxX = (field.originVx + field.activeMaxX + 1) * VOXEL;
        float bMaxY = (field.originVy + field.activeMaxY + 1) * VOXEL;
        float bMaxZ = (field.originVz + field.activeMaxZ + 1) * VOXEL;
        if (colorOut != null && colorOut.quadCount() > 0) {
            colorOut.setBounds(bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ);
        }
        if (shadowOut != null && shadowOut.quadCount() > 0) {
            shadowOut.setBounds(bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ);
        }
    }

    private void greedyBucket(BakedVoxelMesh out, VoxelField field, int d, int slice, int head, boolean uniformShadow) {
        if (uniformShadow) {
            for (int f = head; f != -1; f = faceNext[f]) {
                mask[faceUV[f]] = SHADOW_COLOR;
            }
        } else {
            for (int f = head; f != -1; f = faceNext[f]) {
                mask[faceUV[f]] = faceColor[f];
            }
        }
        for (int f = head; f != -1; f = faceNext[f]) {
            int uv = faceUV[f];
            int val = mask[uv];
            if (val == 0) {
                continue;
            }
            int u = uv & 63;
            int v = uv >>> 6;
            int row = v << 6;

            int left = u;
            while (left > 0 && mask[row + left - 1] == val) {
                left--;
            }
            int right = u + 1;
            while (right < SIZE && mask[row + right] == val) {
                right++;
            }
            int uw = right - left;

            int top = v;
            topLoop:
            while (top > 0) {
                int r2 = ((top - 1) << 6) + left;
                for (int k = 0; k < uw; k++) {
                    if (mask[r2 + k] != val) break topLoop;
                }
                top--;
            }
            int bot = v + 1;
            botLoop:
            while (bot < SIZE) {
                int r2 = (bot << 6) + left;
                for (int k = 0; k < uw; k++) {
                    if (mask[r2 + k] != val) break botLoop;
                }
                bot++;
            }

            for (int rr = top; rr < bot; rr++) {
                int start = (rr << 6) + left;
                for (int k = 0; k < uw; k++) {
                    mask[start + k] = 0;
                }
            }
            emitDir(out, field, d, slice, left, right, top, bot, val);
        }
    }

    private void addFace(int dir, int slice, int u, int v, int color) {
        int id = faceCount++;
        if (id >= faceNext.length) {
            int nextCap = faceNext.length * 2;
            faceNext = Arrays.copyOf(faceNext, nextCap);
            faceUV = Arrays.copyOf(faceUV, nextCap);
            faceColor = Arrays.copyOf(faceColor, nextCap);
        }
        int bucket = (dir << 6) | slice;
        int prev = bucketHead[bucket];
        if (prev == -1) {
            activeBuckets[activeBucketCount++] = bucket;
        }
        faceNext[id] = prev;
        faceUV[id] = (v << 6) | u;
        faceColor[id] = color;
        bucketHead[bucket] = id;
        bucketCount[bucket]++;
    }

    private static void emitDir(BakedVoxelMesh out, VoxelField field, int d, int slice,
                                int u0, int u1, int v0, int v1, int val) {
        if (d == 0) {
            emitX(out, field, d, slice + 1, v0, v1, u0, u1, val);
        } else if (d == 1) {
            emitX(out, field, d, slice, v0, v1, u0, u1, val);
        } else if (d == 2) {
            emitY(out, field, d, slice + 1, u0, u1, v0, v1, val);
        } else if (d == 3) {
            emitY(out, field, d, slice, u0, u1, v0, v1, val);
        } else if (d == 4) {
            emitZ(out, field, d, slice + 1, u0, u1, v0, v1, val);
        } else {
            emitZ(out, field, d, slice, u0, u1, v0, v1, val);
        }
    }

    private static void emitX(BakedVoxelMesh out, VoxelField f, int d, int xp,
                              int y0, int y1, int z0, int z1, int color) {
        float x = (f.originVx + xp) * VOXEL;
        float ya = (f.originVy + y0) * VOXEL;
        float yb = (f.originVy + y1) * VOXEL;
        float za = (f.originVz + z0) * VOXEL;
        float zb = (f.originVz + z1) * VOXEL;
        if (d == 0) {
            out.addQuadFast(x, ya, zb, x, ya, za, x, yb, za, x, yb, zb, color, (byte) d);
        } else {
            out.addQuadFast(x, ya, za, x, ya, zb, x, yb, zb, x, yb, za, color, (byte) d);
        }
    }

    private static void emitY(BakedVoxelMesh out, VoxelField f, int d, int yp,
                              int x0, int x1, int z0, int z1, int color) {
        float xa = (f.originVx + x0) * VOXEL;
        float xb = (f.originVx + x1) * VOXEL;
        float y = (f.originVy + yp) * VOXEL;
        float za = (f.originVz + z0) * VOXEL;
        float zb = (f.originVz + z1) * VOXEL;
        if (d == 2) {
            out.addQuadFast(xa, y, za, xa, y, zb, xb, y, zb, xb, y, za, color, (byte) d);
        } else {
            out.addQuadFast(xa, y, za, xb, y, za, xb, y, zb, xa, y, zb, color, (byte) d);
        }
    }

    private static void emitZ(BakedVoxelMesh out, VoxelField f, int d, int zp,
                              int x0, int x1, int y0, int y1, int color) {
        float xa = (f.originVx + x0) * VOXEL;
        float xb = (f.originVx + x1) * VOXEL;
        float ya = (f.originVy + y0) * VOXEL;
        float yb = (f.originVy + y1) * VOXEL;
        float z = (f.originVz + zp) * VOXEL;
        if (d == 4) {
            out.addQuadFast(xa, ya, z, xb, ya, z, xb, yb, z, xa, yb, z, color, (byte) d);
        } else {
            out.addQuadFast(xb, ya, z, xa, ya, z, xa, yb, z, xb, yb, z, color, (byte) d);
        }
    }
}
