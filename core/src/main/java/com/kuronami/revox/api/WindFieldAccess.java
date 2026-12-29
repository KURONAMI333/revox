package com.kuronami.revox.api;

/**
 * Read-only wind field reference. Implementations fill {@code out3} with a wind velocity vector
 * (blocks per second) at the given world position, time and dimension kind.
 */
public interface WindFieldAccess {
    int DIM_OVERWORLD = 0;
    int DIM_NETHER = 1;
    int DIM_END = 2;

    /**
     * Sample the wind vector for the given dimension kind.
     *
     * @param x             world X (blocks)
     * @param y             world Y (blocks)
     * @param z             world Z (blocks)
     * @param timeSec       simulation time in seconds
     * @param skyLight01    sky light normalized to 0..1
     * @param rain          rain strength 0..1
     * @param thunder       thunder strength 0..1
     * @param dimensionKind {@link #DIM_OVERWORLD}, {@link #DIM_NETHER} or {@link #DIM_END}
     * @param out3          output array of length >= 3 (x, y, z in blocks/sec)
     */
    void sampleWind(double x, double y, double z, double timeSec,
                    float skyLight01, float rain, float thunder, int dimensionKind, float[] out3);

    /**
     * Backward-compatible sample that delegates to {@link #DIM_OVERWORLD}.
     */
    default void sampleWind(double x, double y, double z, double timeSec,
                            float skyLight01, float rain, float thunder, float[] out3) {
        sampleWind(x, y, z, timeSec, skyLight01, rain, thunder, DIM_OVERWORLD, out3);
    }
}
