package com.kuronami.revox.core.raster;

import com.kuronami.revox.core.grid.VoxelColor;
import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.sim.ClothSolver;

/**
 * Conservative 6-connected bilinear cloth rasterizer for any cloth grid (cols x rows).
 *
 * <p>Evaluates the cloth on a unified grid (2 subdivisions per cloth cell, avoiding duplicate
 * shared-edge work) with per-sample UV lookup into the banner pattern, and bridges consecutive
 * samples horizontally and vertically with 6-connected steps so no front-to-back 6-connected
 * hole can exist at any flutter angle or curl.</p>
 */
public final class QuadVoxelizer {
    private static final double POLE_RADIUS_SQ = 0.08 * 0.08;
    private static final double INV_16 = 1.0 / 16.0;
    private static final int SUB_U = 2;
    private static final int SUB_V = 2;
    private static final int MAX_TOTAL_U = 64;
    private static final double WALL_MIN_LOCAL_Z = -0.375 + 0.04;

    private int[] prevRowX = new int[64];
    private int[] prevRowY = new int[64];
    private int[] prevRowZ = new int[64];

    public boolean bannerGuard = true;

    private boolean wallGuard;
    private boolean poleGuard;
    private double guardSin;
    private double guardCos;
    private int wallPushX;
    private int wallPushZ;
    private int totalU;
    private int totalV;
    private int cols;
    private int rows;
    private int rowStride;

    public void rasterize(ClothSolver cloth, int[] pattern, int patternW, int patternH,
                          VoxelField field, boolean isWall, float rotDeg) {
        rasterize(cloth, pattern, patternW, patternH, field, isWall, rotDeg, this.bannerGuard);
    }

    public void rasterize(ClothSolver cloth, int[] pattern, int patternW, int patternH,
                          VoxelField field, boolean isWall, float rotDeg, boolean bannerGuard) {
        this.bannerGuard = bannerGuard;
        double[] p = cloth.stablePositions();
        int count = cloth.particleCount();
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            int k = i * 3;
            double x = p[k];
            double y = p[k + 1];
            double z = p[k + 2];
            if (x < minX) minX = x;
            if (y < minY) minY = y;
            if (z < minZ) minZ = z;
        }
        if (!Double.isFinite(minX)) {
            field.reset(0, 0, 0);
            return;
        }
        int ox = fastFloor(minX * 16.0) - 2;
        int oy = fastFloor(minY * 16.0) - 2;
        int oz = fastFloor(minZ * 16.0) - 2;
        field.reset(ox, oy, oz);

        this.cols = cloth.cols();
        this.rows = cloth.rows();
        this.rowStride = this.cols * 3;
        this.totalU = (this.cols - 1) * SUB_U + 1;
        this.totalV = (this.rows - 1) * SUB_V + 1;
        if (this.totalU > prevRowX.length) {
            prevRowX = new int[this.totalU];
            prevRowY = new int[this.totalU];
            prevRowZ = new int[this.totalU];
        }

        // Guards apply only for banner mode and only when the bannerGuard flag is enabled.
        boolean guardEnabled = bannerGuard && cloth.isBanner();
        this.wallGuard = guardEnabled && isWall;
        this.poleGuard = guardEnabled && !isWall;
        if (this.wallGuard) {
            double a = Math.toRadians(-rotDeg);
            this.guardSin = Math.sin(a);
            this.guardCos = Math.cos(a);
            if (Math.abs(this.guardSin) >= Math.abs(this.guardCos)) {
                this.wallPushX = (this.guardSin >= 0.0) ? 1 : -1;
                this.wallPushZ = 0;
            } else {
                this.wallPushX = 0;
                this.wallPushZ = (this.guardCos >= 0.0) ? 1 : -1;
            }
        }

        final double invTotalU = 1.0 / (this.totalU - 1);
        final double invTotalV = 1.0 / (this.totalV - 1);

        int iy = 0;
        for (int r = 0; r < this.rows - 1; r++) {
            int ivStart = (r == 0) ? 0 : 1;
            int r0Base = r * this.rowStride;
            int r1Base = r0Base + this.rowStride;

            for (int iv = ivStart; iv <= SUB_V; iv++, iy++) {
                double tv = iv * 0.5;
                double omv = 1.0 - tv;
                int pyIdx = (int) (iy * invTotalV * patternH);
                if (pyIdx >= patternH) pyIdx = patternH - 1;
                int patRow = pyIdx * patternW;

                int ix = 0;
                int prevX = 0;
                int prevY = 0;
                int prevZ = 0;

                for (int c = 0; c < this.cols - 1; c++) {
                    int i00 = r0Base + c * 3;
                    int i10 = i00 + 3;
                    int i01 = r1Base + c * 3;
                    int i11 = i01 + 3;

                    double lx = (p[i00] * omv + p[i01] * tv) * 16.0;
                    double ly = (p[i00 + 1] * omv + p[i01 + 1] * tv) * 16.0;
                    double lz = (p[i00 + 2] * omv + p[i01 + 2] * tv) * 16.0;
                    double rx = (p[i10] * omv + p[i11] * tv) * 16.0;
                    double ry = (p[i10 + 1] * omv + p[i11 + 1] * tv) * 16.0;
                    double rz = (p[i10 + 2] * omv + p[i11 + 2] * tv) * 16.0;

                    int iuStart = (c == 0) ? 0 : 1;
                    for (int iu = iuStart; iu <= SUB_U; iu++, ix++) {
                        double tu = iu * 0.5;
                        int vx = fastFloor(lx + (rx - lx) * tu);
                        int vy = fastFloor(ly + (ry - ly) * tu);
                        int vz = fastFloor(lz + (rz - lz) * tu);

                        boolean sameAsPrev = ix > 0 && vx == prevX && vy == prevY && vz == prevZ;
                        if (!sameAsPrev) {
                            int pxIdx = (int) (ix * invTotalU * patternW);
                            if (pxIdx >= patternW) pxIdx = patternW - 1;
                            int packed = VoxelColor.FLAG_OCCUPIED | (pattern[patRow + pxIdx] & VoxelColor.RGB_MASK);
                            putSafe(field, vx, vy, vz, packed);

                            if (ix > 0) {
                                int manhattan = Math.abs(vx - prevX) + Math.abs(vy - prevY) + Math.abs(vz - prevZ);
                                if (manhattan > 1) {
                                    writeLine6(field, prevX, prevY, prevZ, vx, vy, vz, packed);
                                }
                            }
                            if (iy > 0) {
                                int ux = prevRowX[ix];
                                int uy = prevRowY[ix];
                                int uz = prevRowZ[ix];
                                int manhattan = Math.abs(vx - ux) + Math.abs(vy - uy) + Math.abs(vz - uz);
                                if (manhattan > 1) {
                                    writeLine6(field, ux, uy, uz, vx, vy, vz, packed);
                                }
                            }
                        }

                        prevX = vx;
                        prevY = vy;
                        prevZ = vz;
                        prevRowX[ix] = vx;
                        prevRowY[ix] = vy;
                        prevRowZ[ix] = vz;
                    }
                }
            }
        }
    }

    private void putSafe(VoxelField field, int wx, int wy, int wz, int packed) {
        if (this.wallGuard) {
            double cx = (wx + 0.5) * INV_16 - 0.5;
            double cz = (wz + 0.5) * INV_16 - 0.5;
            double lz = cx * guardSin + cz * guardCos;
            if (lz < WALL_MIN_LOCAL_Z) {
                for (int k = 0; k < 3 && lz < WALL_MIN_LOCAL_Z; k++) {
                    wx += wallPushX;
                    wz += wallPushZ;
                    cx = (wx + 0.5) * INV_16 - 0.5;
                    cz = (wz + 0.5) * INV_16 - 0.5;
                    lz = cx * guardSin + cz * guardCos;
                }
            }
        } else if (this.poleGuard) {
            // Pole exclusion in local block coordinates.
            if (wy >= 0 && wy < 28 && wx >= 6 && wx <= 9 && wz >= 6 && wz <= 9) {
                double ddx = (wx + 0.5) * INV_16 - 0.5;
                double ddz = (wz + 0.5) * INV_16 - 0.5;
                if (ddx * ddx + ddz * ddz < POLE_RADIUS_SQ) {
                    for (int k = 0; k < 3; k++) {
                        if (Math.abs(ddx) >= Math.abs(ddz)) {
                            wx += (ddx >= 0.0) ? 1 : -1;
                        } else {
                            wz += (ddz >= 0.0) ? 1 : -1;
                        }
                        ddx = (wx + 0.5) * INV_16 - 0.5;
                        ddz = (wz + 0.5) * INV_16 - 0.5;
                        if (ddx * ddx + ddz * ddz >= POLE_RADIUS_SQ) {
                            break;
                        }
                    }
                }
            }
        }
        field.setWorldVoxel(wx, wy, wz, packed);
    }

    private void writeLine6(VoxelField field, int x0, int y0, int z0,
                            int x1, int y1, int z1, int packed) {
        int x = x0;
        int y = y0;
        int z = z0;
        while (x != x1 || y != y1 || z != z1) {
            if (x != x1) {
                x += (x1 > x) ? 1 : -1;
            } else if (y != y1) {
                y += (y1 > y) ? 1 : -1;
            } else {
                z += (z1 > z) ? 1 : -1;
            }
            putSafe(field, x, y, z, packed);
        }
    }

    private static int fastFloor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
