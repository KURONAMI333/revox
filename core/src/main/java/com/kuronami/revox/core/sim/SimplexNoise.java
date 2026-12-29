package com.kuronami.revox.core.sim;

/**
 * Pure Java 3D Simplex noise (Gustavson-style), deterministic for a given seed.
 */
final class SimplexNoise {
    private static final int[][] GRAD3 = {
            {1, 1, 0}, {-1, 1, 0}, {1, -1, 0}, {-1, -1, 0},
            {1, 0, 1}, {-1, 0, 1}, {1, 0, -1}, {-1, 0, -1},
            {0, 1, 1}, {0, -1, 1}, {0, 1, -1}, {0, -1, -1}
    };
    private static final double F3 = 1.0 / 3.0;
    private static final double G3 = 1.0 / 6.0;

    private final int[] perm = new int[512];
    private final int[] permMod12 = new int[512];

    SimplexNoise(long seed) {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        long s = seed == 0L ? 0x9E3779B97F4A7C15L : seed;
        for (int i = 255; i > 0; i--) {
            s ^= (s << 13);
            s ^= (s >>> 7);
            s ^= (s << 17);
            int j = (int) ((s >>> 1) % (i + 1));
            int t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            perm[i] = p[i & 255];
            permMod12[i] = perm[i] % 12;
        }
    }

    private static int fastFloor(double x) {
        int xi = (int) x;
        return x < xi ? xi - 1 : xi;
    }

    private static double dot(int gi, double x, double y, double z) {
        int[] g = GRAD3[gi];
        return g[0] * x + g[1] * y + g[2] * z;
    }

    /** Returns noise in approximately [-1, 1]. */
    double noise(double xin, double yin, double zin) {
        double s = (xin + yin + zin) * F3;
        int i = fastFloor(xin + s);
        int j = fastFloor(yin + s);
        int k = fastFloor(zin + s);
        double t = (i + j + k) * G3;
        double x0 = xin - (i - t);
        double y0 = yin - (j - t);
        double z0 = zin - (k - t);

        int i1;
        int j1;
        int k1;
        int i2;
        int j2;
        int k2;
        if (x0 >= y0) {
            if (y0 >= z0) {
                i1 = 1; j1 = 0; k1 = 0; i2 = 1; j2 = 1; k2 = 0;
            } else if (x0 >= z0) {
                i1 = 1; j1 = 0; k1 = 0; i2 = 1; j2 = 0; k2 = 1;
            } else {
                i1 = 0; j1 = 0; k1 = 1; i2 = 1; j2 = 0; k2 = 1;
            }
        } else {
            if (y0 < z0) {
                i1 = 0; j1 = 0; k1 = 1; i2 = 0; j2 = 1; k2 = 1;
            } else if (x0 < z0) {
                i1 = 0; j1 = 1; k1 = 0; i2 = 0; j2 = 1; k2 = 1;
            } else {
                i1 = 0; j1 = 1; k1 = 0; i2 = 1; j2 = 1; k2 = 0;
            }
        }

        double x1 = x0 - i1 + G3;
        double y1 = y0 - j1 + G3;
        double z1 = z0 - k1 + G3;
        double x2 = x0 - i2 + 2.0 * G3;
        double y2 = y0 - j2 + 2.0 * G3;
        double z2 = z0 - k2 + 2.0 * G3;
        double x3 = x0 - 1.0 + 3.0 * G3;
        double y3 = y0 - 1.0 + 3.0 * G3;
        double z3 = z0 - 1.0 + 3.0 * G3;

        int ii = i & 255;
        int jj = j & 255;
        int kk = k & 255;

        double n0 = 0.0;
        double t0 = 0.6 - x0 * x0 - y0 * y0 - z0 * z0;
        if (t0 > 0) {
            int gi0 = permMod12[ii + perm[jj + perm[kk]]];
            t0 *= t0;
            n0 = t0 * t0 * dot(gi0, x0, y0, z0);
        }
        double n1 = 0.0;
        double t1 = 0.6 - x1 * x1 - y1 * y1 - z1 * z1;
        if (t1 > 0) {
            int gi1 = permMod12[ii + i1 + perm[jj + j1 + perm[kk + k1]]];
            t1 *= t1;
            n1 = t1 * t1 * dot(gi1, x1, y1, z1);
        }
        double n2 = 0.0;
        double t2 = 0.6 - x2 * x2 - y2 * y2 - z2 * z2;
        if (t2 > 0) {
            int gi2 = permMod12[ii + i2 + perm[jj + j2 + perm[kk + k2]]];
            t2 *= t2;
            n2 = t2 * t2 * dot(gi2, x2, y2, z2);
        }
        double n3 = 0.0;
        double t3 = 0.6 - x3 * x3 - y3 * y3 - z3 * z3;
        if (t3 > 0) {
            int gi3 = permMod12[ii + 1 + perm[jj + 1 + perm[kk + 1]]];
            t3 *= t3;
            n3 = t3 * t3 * dot(gi3, x3, y3, z3);
        }
        return 32.0 * (n0 + n1 + n2 + n3);
    }
}
