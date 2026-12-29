package com.kuronami.revox.core.sim;

/**
 * Ceiling-hung chain pendulum with optional rigid lantern payload (multi-buffer coupling).
 *
 * <p>{@code tiltX} / {@code tiltZ} are the tilt angles (radians) away from straight down in the
 * X and Z directions. The combined tilt is always clamped to {@link #MAX_ANGLE_RAD}. With no wind
 * the motion damps to rest; hysteresis keeps the rasterized (stable) tilt from micro-shimmering.</p>
 */
public final class PendulumSolver {
    public static final double MAX_ANGLE_RAD = Math.toRadians(28.0);
    public static final double LANTERN_LENGTH_BLOCKS = 0.5;

    private static final double GRAVITY = 9.8;
    private static final double VOXEL = 1.0 / 16.0;

    private final int chainBlocks;
    private final boolean hasLantern;
    private final double totalLengthBlocks;

    private double tiltX;
    private double tiltZ;
    private double velX;
    private double velZ;
    private double stableTiltX;
    private double stableTiltZ;
    private double hysteresisVoxels = 0.62;
    private boolean stableChanged = true;
    private final double[] dirScratch = new double[3];

    public PendulumSolver() {
        this(4, false);
    }

    public PendulumSolver(int chainBlocks, boolean hasLantern) {
        if (chainBlocks < 1) {
            chainBlocks = 1;
        }
        if (chainBlocks > 8) {
            chainBlocks = 8;
        }
        this.chainBlocks = chainBlocks;
        this.hasLantern = hasLantern;
        this.totalLengthBlocks = chainBlocks + (hasLantern ? LANTERN_LENGTH_BLOCKS : 0.0);
    }

    public int chainBlocks() {
        return chainBlocks;
    }

    public boolean hasLantern() {
        return hasLantern;
    }

    public double totalLengthBlocks() {
        return totalLengthBlocks;
    }

    public void setHysteresis(double voxels) {
        this.hysteresisVoxels = voxels;
    }

    public double tiltX() {
        return tiltX;
    }

    public double tiltZ() {
        return tiltZ;
    }

    public double stableTiltX() {
        return stableTiltX;
    }

    public double stableTiltZ() {
        return stableTiltZ;
    }

    public boolean wasStableChanged() {
        return stableChanged;
    }

    public void applyImpulse(double ix, double iz) {
        if (!Double.isFinite(ix) || !Double.isFinite(iz)) {
            return;
        }
        velX += ix;
        velZ += iz;
    }

    public void step(float windX, float windY, float windZ, double timeSec, double dt) {
        double stepDt = dt > 0 ? dt : 0.05;
        if (stepDt > 0.1) {
            stepDt = 0.1;
        }
        if (!Double.isFinite(tiltX) || !Double.isFinite(tiltZ)
                || !Double.isFinite(velX) || !Double.isFinite(velZ)
                || !Float.isFinite(windX) || !Float.isFinite(windZ)) {
            tiltX = 0.0;
            tiltZ = 0.0;
            velX = 0.0;
            velZ = 0.0;
        }
        double length = totalLengthBlocks > 1e-6 ? totalLengthBlocks : 1.0;
        double omegaSq = GRAVITY / length;

        // Wind torque scales gently with length so long 8-block chains do not saturate in clear breeze.
        double gust = 1.0 + 0.22 * Math.sin(timeSec * 2.4);
        double windGain = 0.22 / Math.sqrt(length);
        double driveX = windX * windGain * gust;
        double driveZ = windZ * windGain * gust;

        double ax = -omegaSq * Math.sin(tiltX) + driveX;
        double az = -omegaSq * Math.sin(tiltZ) + driveZ;

        // Underdamped natural pendulum sway (zeta ~ 0.4) so gusts and player brushes swing smoothly.
        double damping = 0.80 * Math.sqrt(omegaSq);
        double dampFactor = Math.exp(-damping * stepDt);

        velX = (velX + ax * stepDt) * dampFactor;
        velZ = (velZ + az * stepDt) * dampFactor;
        tiltX += velX * stepDt;
        tiltZ += velZ * stepDt;

        // Clamp combined tilt magnitude to MAX_ANGLE_RAD and remove outward radial velocity.
        double mag = Math.sqrt(tiltX * tiltX + tiltZ * tiltZ);
        if (mag > MAX_ANGLE_RAD) {
            double scale = MAX_ANGLE_RAD / mag;
            tiltX *= scale;
            tiltZ *= scale;
            double ux = tiltX / MAX_ANGLE_RAD;
            double uz = tiltZ / MAX_ANGLE_RAD;
            double radial = velX * ux + velZ * uz;
            if (radial > 0.0) {
                velX -= radial * ux;
                velZ -= radial * uz;
            }
        }
        if (!Double.isFinite(tiltX) || !Double.isFinite(tiltZ)
                || !Double.isFinite(velX) || !Double.isFinite(velZ)) {
            tiltX = 0.0;
            tiltZ = 0.0;
            velX = 0.0;
            velZ = 0.0;
        }

        double thresholdRad = (hysteresisVoxels * VOXEL) / length;
        double dx = tiltX - stableTiltX;
        double dz = tiltZ - stableTiltZ;
        if (dx * dx + dz * dz > thresholdRad * thresholdRad) {
            stableTiltX = tiltX;
            stableTiltZ = tiltZ;
            stableChanged = true;
        } else {
            stableChanged = false;
        }
    }

    /** Unit direction vector of the hanging chain (from anchor toward the tip). */
    private void direction(double[] out3) {
        double mag = Math.sqrt(tiltX * tiltX + tiltZ * tiltZ);
        if (mag < 1e-12) {
            out3[0] = 0.0;
            out3[1] = -1.0;
            out3[2] = 0.0;
            return;
        }
        double sinM = Math.sin(mag);
        out3[0] = sinM * (tiltX / mag);
        out3[1] = -Math.cos(mag);
        out3[2] = sinM * (tiltZ / mag);
    }

    /**
     * Local point along the chain, relative to the ceiling anchor. {@code idx = 0} is the anchor
     * (0,0,0) and {@code idx = chainBlocks} is the chain lower end. Y is negative downwards.
     */
    public void chainSegmentPoint(int idx, double[] out3) {
        int clamped = idx < 0 ? 0 : (idx > chainBlocks ? chainBlocks : idx);
        direction(dirScratch);
        out3[0] = dirScratch[0] * clamped;
        out3[1] = dirScratch[1] * clamped;
        out3[2] = dirScratch[2] * clamped;
    }

    /** Local center of the hanging lantern (or chain lower end when no lantern is attached). */
    public void lanternCenter(double[] out3) {
        direction(dirScratch);
        out3[0] = dirScratch[0] * totalLengthBlocks;
        out3[1] = dirScratch[1] * totalLengthBlocks;
        out3[2] = dirScratch[2] * totalLengthBlocks;
    }
}
