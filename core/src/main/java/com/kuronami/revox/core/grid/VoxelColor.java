package com.kuronami.revox.core.grid;

/**
 * Packed voxel color helpers.
 *
 * <p>Layout of a packed occupied voxel (int):
 * bit 31 = occupied marker, bit 24 = emissive flag, bits 16..23 = R, bits 8..15 = G, bits 0..7 = B.
 * An empty cell is 0.</p>
 */
public final class VoxelColor {
    public static final int FLAG_OCCUPIED = 0x80000000;
    public static final int FLAG_EMISSIVE = 0x01000000;
    public static final int SHADE_GROUP_SHIFT = 25;
    public static final int SHADE_GROUP_MASK = 0x3;
    public static final int MATERIAL_SHIFT = 27;
    public static final int MATERIAL_MASK = 0x7;
    public static final int RGB_MASK = 0x00FFFFFF;
    public static final int EMPTY = 0;

    private VoxelColor() {
    }

    public static int pack(int r, int g, int b, boolean emissive) {
        return pack(r, g, b, emissive, 0, 0);
    }

    public static int pack(int r, int g, int b, boolean emissive, int shadeGroup, int material) {
        return FLAG_OCCUPIED
                | (emissive ? FLAG_EMISSIVE : 0)
                | ((shadeGroup & SHADE_GROUP_MASK) << SHADE_GROUP_SHIFT)
                | ((material & MATERIAL_MASK) << MATERIAL_SHIFT)
                | ((r & 0xFF) << 16)
                | ((g & 0xFF) << 8)
                | (b & 0xFF);
    }

    public static int packRgb(int rgb, boolean emissive) {
        return FLAG_OCCUPIED | (emissive ? FLAG_EMISSIVE : 0) | (rgb & RGB_MASK);
    }

    public static int shadeGroup(int packed) {
        return (packed >>> SHADE_GROUP_SHIFT) & SHADE_GROUP_MASK;
    }

    public static int material(int packed) {
        return (packed >>> MATERIAL_SHIFT) & MATERIAL_MASK;
    }

    public static int r(int packed) {
        return (packed >>> 16) & 0xFF;
    }

    public static int g(int packed) {
        return (packed >>> 8) & 0xFF;
    }

    public static int b(int packed) {
        return packed & 0xFF;
    }

    public static int rgb(int packed) {
        return packed & RGB_MASK;
    }

    public static boolean isEmissive(int packed) {
        return (packed & FLAG_EMISSIVE) != 0;
    }

    public static boolean isOccupied(int packed) {
        return (packed & FLAG_OCCUPIED) != 0;
    }

    /**
     * Porter-Duff SRC_OVER composite of a texture color (srcArgb) multiplied by a dye color
     * (tintRgb) over an existing destination (dstArgb). All values are non-premultiplied ARGB.
     */
    public static int alphaBlendSrcOver(int dstArgb, int srcArgb, int tintRgb) {
        int sa = (srcArgb >>> 24) & 0xFF;
        int dr = (dstArgb >>> 16) & 0xFF;
        int dg = (dstArgb >>> 8) & 0xFF;
        int db = dstArgb & 0xFF;
        int da = (dstArgb >>> 24) & 0xFF;
        if (sa == 0) {
            return dstArgb;
        }
        // Multiply texture color by dye color.
        int sr = (((srcArgb >>> 16) & 0xFF) * ((tintRgb >>> 16) & 0xFF)) / 255;
        int sg = (((srcArgb >>> 8) & 0xFF) * ((tintRgb >>> 8) & 0xFF)) / 255;
        int sb = ((srcArgb & 0xFF) * (tintRgb & 0xFF)) / 255;

        int denom = 255 - sa;
        int dstWeight = (da * denom) / 255;
        int outA = sa + dstWeight;
        if (outA <= 0) {
            return 0;
        }
        int outR = (sr * sa + dr * dstWeight) / outA;
        int outG = (sg * sa + dg * dstWeight) / outA;
        int outB = (sb * sa + db * dstWeight) / outA;
        return (clamp255(outA) << 24) | (clamp255(outR) << 16) | (clamp255(outG) << 8) | clamp255(outB);
    }

    private static int clamp255(int v) {
        if (v < 0) {
            return 0;
        }
        if (v > 255) {
            return 255;
        }
        return v;
    }

    /**
     * Salience-preserving box downsampling. For each target pixel, scans the source box and keeps
     * the pixel with the largest Manhattan color distance from {@code baseRgb}; this preserves thin
     * 1px outlines and icon eyes when shrinking a 20x40 banner pattern (e.g. to 14x27).
     * {@code pixels} and {@code out} are non-premultiplied ARGB, row-major.
     */
    public static void sampleSaliencePreserving(int[] pixels, int width, int height, int baseRgb,
                                                int targetW, int targetH, int[] out) {
        int baseR = (baseRgb >>> 16) & 0xFF;
        int baseG = (baseRgb >>> 8) & 0xFF;
        int baseB = baseRgb & 0xFF;
        for (int ty = 0; ty < targetH; ty++) {
            int sy0 = (ty * height) / targetH;
            int sy1 = ((ty + 1) * height) / targetH;
            if (sy1 <= sy0) {
                sy1 = sy0 + 1;
            }
            if (sy1 > height) {
                sy1 = height;
            }
            int outRow = ty * targetW;
            for (int tx = 0; tx < targetW; tx++) {
                int sx0 = (tx * width) / targetW;
                int sx1 = ((tx + 1) * width) / targetW;
                if (sx1 <= sx0) {
                    sx1 = sx0 + 1;
                }
                if (sx1 > width) {
                    sx1 = width;
                }
                int best = 0;
                int bestScore = -1;
                for (int sy = sy0; sy < sy1; sy++) {
                    int row = sy * width;
                    for (int sx = sx0; sx < sx1; sx++) {
                        int p = pixels[row + sx];
                        int pr = (p >>> 16) & 0xFF;
                        int pg = (p >>> 8) & 0xFF;
                        int pb = p & 0xFF;
                        int score = Math.abs(pr - baseR) + Math.abs(pg - baseG) + Math.abs(pb - baseB);
                        if (score > bestScore) {
                            bestScore = score;
                            best = p;
                        }
                    }
                }
                out[outRow + tx] = best;
            }
        }
    }

    /** Simple nearest-neighbour resampling (comparison baseline). ARGB, row-major. */
    public static void sampleNearest(int[] pixels, int width, int height,
                                     int targetW, int targetH, int[] out) {
        for (int ty = 0; ty < targetH; ty++) {
            int sy = (int) (((ty + 0.5) * height) / targetH);
            if (sy >= height) {
                sy = height - 1;
            }
            int outRow = ty * targetW;
            int srcRow = sy * width;
            for (int tx = 0; tx < targetW; tx++) {
                int sx = (int) (((tx + 0.5) * width) / targetW);
                if (sx >= width) {
                    sx = width - 1;
                }
                out[outRow + tx] = pixels[srcRow + sx];
            }
        }
    }
}
