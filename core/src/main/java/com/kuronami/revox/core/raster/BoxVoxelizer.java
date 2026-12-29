package com.kuronami.revox.core.raster;

import com.kuronami.revox.core.grid.VoxelColor;
import com.kuronami.revox.core.grid.VoxelField;
import java.util.Arrays;

/**
 * Rotated 1/16-block rigid box voxelizer for objects such as hanging lanterns.
 *
 * <p>World voxel centers are transformed into the box local frame and kept when their voxel
 * cube intersects the box (conservative local-axis interval overlap, so no internal holes appear).
 * Angles {@code tiltXRad}, {@code tiltZRad}, {@code yawRad} are all in radians. Colors come from
 * the nearest 16x16 texture sample: +/-Y faces use the top texture, +/-X/+/-Z faces use the side
 * texture. With {@code detectEmissiveCore} enabled, lantern core pixels
 * ({@link #isEmissiveLanternPixel}) receive {@link VoxelColor#FLAG_EMISSIVE}.</p>
 */
public final class BoxVoxelizer {
    public static final double VOXEL = 1.0 / 16.0;

    private int[] cellX = new int[512];
    private int[] cellY = new int[512];
    private int[] cellZ = new int[512];
    private int[] cellPacked = new int[512];
    private int cellCount;

    private final double[] rotScratch = new double[9];
    private final double[] localScratch = new double[3];

    public static boolean isEmissiveLanternPixel(int argb) {
        if ((argb >>> 24) == 0) {
            return false;
        }
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int sat = max - min;
        if (max < 170 || sat < 55) {
            return false;
        }
        // Warm lantern core (yellow/orange/red).
        if (r == max && (r - b) >= 55) {
            return true;
        }
        // Soul lantern core (bright cyan/turquoise).
        if (b >= 150 && g >= 120 && (Math.min(b, g) - r) >= 45) {
            return true;
        }
        return false;
    }

    /**
     * Resets {@code field} centered around the rotated box and paints it into the field.
     *
     * @param tiltXRad tilt around X axis in radians
     * @param tiltZRad tilt around Z axis in radians
     * @param yawRad   rotation around Y axis in radians
     */
    public void rasterizeBox(VoxelField field, double centerX, double centerY, double centerZ,
                             double tiltXRad, double tiltZRad, double yawRad,
                             int sizeVx, int sizeVy, int sizeVz,
                             int[] sideTex16x16, int[] topTex16x16, boolean detectEmissiveCore) {
        rasterizeInternal(field, centerX, centerY, centerZ, tiltXRad, tiltZRad, yawRad,
                sizeVx, sizeVy, sizeVz, sideTex16x16, topTex16x16, detectEmissiveCore, true);
    }

    public void rasterizeBox(VoxelField field, double centerX, double centerY, double centerZ,
                             double tiltXRad, double tiltZRad, double yawRad,
                             int sizeVx, int sizeVy, int sizeVz,
                             int[] tex16x16, boolean detectEmissiveCore) {
        rasterizeInternal(field, centerX, centerY, centerZ, tiltXRad, tiltZRad, yawRad,
                sizeVx, sizeVy, sizeVz, tex16x16, tex16x16, detectEmissiveCore, true);
    }

    /**
     * Paints a rotated box into an already-reset {@code field} without clearing existing voxels
     * (useful for combining a hanging chain, lantern body, and lantern cap in one field).
     */
    public void paintBox(VoxelField field, double centerX, double centerY, double centerZ,
                         double tiltXRad, double tiltZRad, double yawRad,
                         int sizeVx, int sizeVy, int sizeVz,
                         int[] sideTex16x16, int[] topTex16x16, boolean detectEmissiveCore) {
        rasterizeInternal(field, centerX, centerY, centerZ, tiltXRad, tiltZRad, yawRad,
                sizeVx, sizeVy, sizeVz, sideTex16x16, topTex16x16, detectEmissiveCore, false);
    }

    private void rasterizeInternal(VoxelField field, double centerX, double centerY, double centerZ,
                                   double tiltXRad, double tiltZRad, double yawRad,
                                   int sizeVx, int sizeVy, int sizeVz,
                                   int[] sideTex16x16, int[] topTex16x16,
                                   boolean detectEmissiveCore, boolean resetField) {
        if (field == null) {
            return;
        }
        if (sizeVx <= 0 || sizeVy <= 0 || sizeVz <= 0
                || !Double.isFinite(centerX) || !Double.isFinite(centerY) || !Double.isFinite(centerZ)
                || !Double.isFinite(tiltXRad) || !Double.isFinite(tiltZRad) || !Double.isFinite(yawRad)) {
            if (resetField) {
                field.reset(0, 0, 0);
            }
            return;
        }
        fillRotationMatrix(tiltXRad, tiltZRad, yawRad, rotScratch);
        double r00 = rotScratch[0], r01 = rotScratch[1], r02 = rotScratch[2];
        double r10 = rotScratch[3], r11 = rotScratch[4], r12 = rotScratch[5];
        double r20 = rotScratch[6], r21 = rotScratch[7], r22 = rotScratch[8];

        double hx = sizeVx * 0.5;
        double hy = sizeVy * 0.5;
        double hz = sizeVz * 0.5;

        double cxV = centerX * 16.0;
        double cyV = centerY * 16.0;
        double czV = centerZ * 16.0;

        double whX = Math.abs(r00) * hx + Math.abs(r01) * hy + Math.abs(r02) * hz;
        double whY = Math.abs(r10) * hx + Math.abs(r11) * hy + Math.abs(r12) * hz;
        double whZ = Math.abs(r20) * hx + Math.abs(r21) * hy + Math.abs(r22) * hz;

        double limX = hx + 0.5 * (Math.abs(r00) + Math.abs(r10) + Math.abs(r20)) - 1e-6;
        double limY = hy + 0.5 * (Math.abs(r01) + Math.abs(r11) + Math.abs(r21)) - 1e-6;
        double limZ = hz + 0.5 * (Math.abs(r02) + Math.abs(r12) + Math.abs(r22)) - 1e-6;

        int wMin = (int) Math.floor(cxV - whX) - 1;
        int wMax = (int) Math.ceil(cxV + whX) + 1;
        int yMin = (int) Math.floor(cyV - whY) - 1;
        int yMax = (int) Math.ceil(cyV + whY) + 1;
        int zMin = (int) Math.floor(czV - whZ) - 1;
        int zMax = (int) Math.ceil(czV + whZ) + 1;

        cellCount = 0;
        int minVx = Integer.MAX_VALUE;
        int maxVx = Integer.MIN_VALUE;
        int minVy = Integer.MAX_VALUE;
        int maxVy = Integer.MIN_VALUE;
        int minVz = Integer.MAX_VALUE;
        int maxVz = Integer.MIN_VALUE;

        for (int w = wMin; w <= wMax; w++) {
            double dxW = (w + 0.5) - cxV;
            for (int y = yMin; y <= yMax; y++) {
                double dyW = (y + 0.5) - cyV;
                for (int z = zMin; z <= zMax; z++) {
                    double dzW = (z + 0.5) - czV;
                    double lx = r00 * dxW + r10 * dyW + r20 * dzW;
                    double ly = r01 * dxW + r11 * dyW + r21 * dzW;
                    double lz = r02 * dxW + r12 * dyW + r22 * dzW;
                    if (Math.abs(lx) <= limX && Math.abs(ly) <= limY && Math.abs(lz) <= limZ) {
                        localScratch[0] = lx;
                        localScratch[1] = ly;
                        localScratch[2] = lz;
                        int argb = sampleTexture(localScratch, hx, hy, hz, sideTex16x16, topTex16x16);
                        boolean emissive = detectEmissiveCore && isEmissiveLanternPixel(argb);
                        int packed = VoxelColor.packRgb(argb & VoxelColor.RGB_MASK, emissive);
                        if (!resetField) {
                            field.setWorldVoxel(w, y, z, packed);
                        } else {
                            appendCell(w, y, z, packed);
                            if (w < minVx) minVx = w;
                            if (w > maxVx) maxVx = w;
                            if (y < minVy) minVy = y;
                            if (y > maxVy) maxVy = y;
                            if (z < minVz) minVz = z;
                            if (z > maxVz) maxVz = z;
                        }
                    }
                }
            }
        }
        if (!resetField || cellCount == 0) {
            return;
        }

        int spanX = maxVx - minVx + 1;
        int spanY = maxVy - minVy + 1;
        int spanZ = maxVz - minVz + 1;
        int padX = spanX < VoxelField.SIZE ? (VoxelField.SIZE - spanX) / 2 : 0;
        int padY = spanY < VoxelField.SIZE ? (VoxelField.SIZE - spanY) / 2 : 0;
        int padZ = spanZ < VoxelField.SIZE ? (VoxelField.SIZE - spanZ) / 2 : 0;
        field.reset(minVx - padX, minVy - padY, minVz - padZ);

        for (int i = 0; i < cellCount; i++) {
            field.setWorldVoxel(cellX[i], cellY[i], cellZ[i], cellPacked[i]);
        }
    }

    private void appendCell(int x, int y, int z, int packed) {
        if (cellCount >= cellX.length) {
            int next = cellX.length * 2;
            cellX = Arrays.copyOf(cellX, next);
            cellY = Arrays.copyOf(cellY, next);
            cellZ = Arrays.copyOf(cellZ, next);
            cellPacked = Arrays.copyOf(cellPacked, next);
        }
        int i = cellCount++;
        cellX[i] = x;
        cellY[i] = y;
        cellZ[i] = z;
        cellPacked[i] = packed;
    }

    /** R = Rz(tiltZRad) * Rx(tiltXRad) * Ry(yawRad), all inputs in radians. */
    private static void fillRotationMatrix(double tiltXRad, double tiltZRad, double yawRad, double[] out9) {
        double cx = Math.cos(tiltXRad);
        double sx = Math.sin(tiltXRad);
        double cz = Math.cos(tiltZRad);
        double sz = Math.sin(tiltZRad);
        double cy = Math.cos(yawRad);
        double sy = Math.sin(yawRad);

        double a00 = cy;
        double a01 = 0.0;
        double a02 = sy;
        double a10 = sx * sy;
        double a11 = cx;
        double a12 = -sx * cy;
        double a20 = -cx * sy;
        double a21 = sx;
        double a22 = cx * cy;

        out9[0] = cz * a00 - sz * a10;
        out9[1] = cz * a01 - sz * a11;
        out9[2] = cz * a02 - sz * a12;
        out9[3] = sz * a00 + cz * a10;
        out9[4] = sz * a01 + cz * a11;
        out9[5] = sz * a02 + cz * a12;
        out9[6] = a20;
        out9[7] = a21;
        out9[8] = a22;
    }

    private static int sampleTexture(double[] d, double hx, double hy, double hz,
                                     int[] sideTex, int[] topTex) {
        double nx = Math.abs(d[0] / hx);
        double ny = Math.abs(d[1] / hy);
        double nz = Math.abs(d[2] / hz);
        int u;
        int v;
        if (ny >= nx && ny >= nz) {
            if (topTex == null || topTex.length < 256) {
                return 0xFF808080;
            }
            u = texCoord(d[0] / hx);
            v = texCoord(d[2] / hz);
            return topTex[v * 16 + u];
        }
        if (sideTex == null || sideTex.length < 256) {
            return 0xFF808080;
        }
        if (nx >= nz) {
            u = texCoord(d[2] / hz);
            v = texCoord(-d[1] / hy);
        } else {
            u = texCoord(d[0] / hx);
            v = texCoord(-d[1] / hy);
        }
        return sideTex[v * 16 + u];
    }

    private static int texCoord(double t) {
        double c = (t + 1.0) * 0.5;
        if (c < 0.0) c = 0.0;
        if (c > 1.0) c = 1.0;
        return (int) (c * 15.0);
    }
}
