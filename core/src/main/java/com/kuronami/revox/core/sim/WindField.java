package com.kuronami.revox.core.sim;

import com.kuronami.revox.api.WindFieldAccess;

/**
 * Shared wind field.
 *
 * <p>Overworld: a travelling 3D Simplex gust wave moving along the main wind direction at
 * 4..8 blocks/sec, scaled by weather (clear 1.0 / rain 2.2 / thunder 3.6), indoor shelter
 * (smoothstep over sky light 4..13 mapped to 0.05..1.0) and {@link #windScale}.</p>
 *
 * <p>Nether: upward thermal convection (always positive +Y, gentle horizontal vortex),
 * independent of weather / sky light, scaled by {@link #windScale}.</p>
 *
 * <p>End: low-frequency slow undulation in all axes, independent of weather / sky light,
 * scaled by {@link #windScale}.</p>
 */
public final class WindField implements WindFieldAccess {
    public static final float WEATHER_CLEAR = 1.0f;
    public static final float WEATHER_RAIN = 2.2f;
    public static final float WEATHER_THUNDER = 3.6f;

    /** Minimum gust wave speed in blocks/sec. */
    public static final double MIN_WAVE_SPEED = 4.0;
    /** Maximum gust wave speed in blocks/sec. */
    public static final double MAX_WAVE_SPEED = 8.0;

    private final SimplexNoise noise;

    /** Global multiplier applied to the final sampled wind vector. */
    public float windScale = 1.0f;
    /** Main horizontal wind direction (normalized). */
    public double dirX = 1.0;
    public double dirZ = 0.0;
    /** Base wind speed (blocks/sec) at clear weather and neutral gust. */
    public double baseSpeed = 2.2;
    /** Gust wave propagation speed along the main direction (blocks/sec, clamped to 4..8). */
    public double waveSpeed = 5.6;

    public WindField() {
        this(0xC0FFEE01L);
    }

    public WindField(long seed) {
        this.noise = new SimplexNoise(seed);
    }

    public void setDirection(double dx, double dz) {
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-9) {
            dirX = 1.0;
            dirZ = 0.0;
        } else {
            dirX = dx / len;
            dirZ = dz / len;
        }
    }

    public void setWaveSpeed(double speed) {
        if (speed < MIN_WAVE_SPEED) {
            speed = MIN_WAVE_SPEED;
        }
        if (speed > MAX_WAVE_SPEED) {
            speed = MAX_WAVE_SPEED;
        }
        this.waveSpeed = speed;
    }

    public static float clamp01(float v) {
        if (v < 0.0f) {
            return 0.0f;
        }
        if (v > 1.0f) {
            return 1.0f;
        }
        return v;
    }

    /** Clear 1.0, rain 2.2, thunder 3.6 with smooth transition for fractional strengths. */
    public static float weatherFactor(float rain, float thunder) {
        return 1.0f + 1.2f * clamp01(rain) + 1.4f * clamp01(thunder);
    }

    /**
     * Indoor shelter factor from sky light. Input is normalized 0..1 (0.0..1.0 = block light
     * 0..15): smoothstep over sky light 4..13 mapped into [0.05, 1.0].
     */
    public static float shelterFactor(float skyLight01) {
        float sky = clamp01(skyLight01) * 15.0f;
        float t = clamp01((sky - 4.0f) / 9.0f);
        float s = t * t * (3.0f - 2.0f * t);
        return 0.05f + 0.95f * s;
    }

    @Override
    public void sampleWind(double x, double y, double z, double timeSec,
                           float skyLight01, float rain, float thunder, int dimensionKind, float[] out3) {
        if (dimensionKind == DIM_NETHER) {
            sampleNether(x, y, z, timeSec, out3);
        } else if (dimensionKind == DIM_END) {
            sampleEnd(x, y, z, timeSec, out3);
        } else {
            sampleOverworld(x, y, z, timeSec, skyLight01, rain, thunder, out3);
        }
    }

    private void sampleOverworld(double x, double y, double z, double timeSec,
                                 float skyLight01, float rain, float thunder, float[] out3) {
        double along = x * dirX + z * dirZ;
        double across = -x * dirZ + z * dirX;
        double waveSpeedClamped = waveSpeed;
        if (waveSpeedClamped < MIN_WAVE_SPEED) {
            waveSpeedClamped = MIN_WAVE_SPEED;
        } else if (waveSpeedClamped > MAX_WAVE_SPEED) {
            waveSpeedClamped = MAX_WAVE_SPEED;
        }
        // Wave coordinate travels along +dir; phase = along - v * t.
        double phase = along - waveSpeedClamped * timeSec;
        double g1 = noise.noise(phase * 0.11, across * 0.045 + 11.3, y * 0.10 + 2.1);
        double g2 = noise.noise(phase * 0.27 + 17.0, across * 0.12 + 5.0, y * 0.23 - 3.0);
        double gust = 0.68 + 0.46 * g1 + 0.22 * g2;
        if (gust < 0.22) {
            gust = 0.22;
        } else if (gust > 1.65) {
            gust = 1.65;
        }
        float weather = weatherFactor(rain, thunder);
        float shelter = shelterFactor(skyLight01);
        double mag = baseSpeed * gust * weather * shelter * windScale;

        double lat = noise.noise(phase * 0.17 + 41.0, across * 0.21 - 7.0, y * 0.29 + 9.0)
                * 0.32 * mag;
        double up = 0.05 * mag + 0.09 * mag
                * noise.noise(phase * 0.21 + 3.0, across * 0.11, y * 0.31);
        out3[0] = (float) (dirX * mag - dirZ * lat);
        out3[1] = (float) up;
        out3[2] = (float) (dirZ * mag + dirX * lat);
    }

    /**
     * Nether: rising thermal updraft with a slow horizontal vortex. Weather and sky light are
     * ignored; {@link #windScale} still applies.
     */
    private void sampleNether(double x, double y, double z, double timeSec, float[] out3) {
        double t = timeSec;
        // Gust cycles between roughly 0.6 and 1.4 in blocks/sec.
        double g1 = noise.noise(x * 0.06 + 3.7, y * 0.05 - t * 0.18, z * 0.06 + 9.1);
        double g2 = noise.noise(x * 0.13 - t * 0.27, y * 0.11 + 4.4, z * 0.13 + 1.2);
        double gust = 0.9 + 0.35 * g1 + 0.2 * g2;
        if (gust < 0.45) {
            gust = 0.45;
        } else if (gust > 1.55) {
            gust = 1.55;
        }
        // Base updraft in [0.8, 2.0] blocks/sec, always strictly positive.
        double rise = 1.25 + 0.35 * Math.sin(t * 0.9 + x * 0.05 + z * 0.07);
        double up = rise * gust * windScale;

        // Slow horizontal vortex around the vertical axis plus noise eddies.
        double vortexX = -z * 0.09 + 0.5 * Math.cos(t * 0.4 + x * 0.15);
        double vortexZ = x * 0.09 + 0.5 * Math.sin(t * 0.4 + z * 0.15);
        double eddy = 0.35 * noise.noise(x * 0.08 + t * 0.12, y * 0.07, z * 0.08 - t * 0.1);
        double hx = (vortexX + eddy) * 0.45 * gust * windScale;
        double hz = (vortexZ + eddy) * 0.45 * gust * windScale;
        out3[0] = (float) hx;
        out3[1] = (float) up;
        out3[2] = (float) hz;
    }

    /**
     * End: low-frequency slow undulation in all three axes; weather and sky light are ignored;
     * {@link #windScale} applies.
     */
    private void sampleEnd(double x, double y, double z, double timeSec, float[] out3) {
        double t = timeSec;
        double n1 = noise.noise(x * 0.025 + t * 0.05, y * 0.03 + 1.7, z * 0.025 - t * 0.04);
        double n2 = noise.noise(x * 0.04 - t * 0.07, y * 0.02 + 8.3, z * 0.035 + 3.1);
        double n3 = noise.noise(x * 0.02 + 5.5, y * 0.04 - t * 0.03, z * 0.02 + 2.2);
        double speed = 0.75 + 0.35 * n3;
        if (speed < 0.2) {
            speed = 0.2;
        } else if (speed > 1.3) {
            speed = 1.3;
        }
        double scale = speed * windScale;
        out3[0] = (float) ((0.6 + 0.5 * n1) * scale);
        out3[1] = (float) (0.45 * n2 * scale);
        out3[2] = (float) ((0.4 + 0.5 * n2) * scale);
    }
}
