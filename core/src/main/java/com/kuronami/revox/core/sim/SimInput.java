package com.kuronami.revox.core.sim;

/**
 * Reusable per-step simulation input POD. All fields are primitives so extraction on the main
 * thread does not allocate.
 */
public final class SimInput {
    /** Maximum number of capsule colliders (neighbouring entities) applied to cloth. */
    public static final int MAX_COLLIDERS = 4;

    /** Block coordinates. */
    public int blockX;
    public int blockY;
    public int blockZ;

    /** Banner rotation in degrees (0..360, Y rotation). */
    public float rotDeg;
    /** True for wall banners, false for standing banners. */
    public boolean isWall;

    /** Wind velocity at the block (blocks per second). */
    public float windX;
    public float windY;
    public float windZ;

    /** Player torso position for cloth push-out (legacy sphere). */
    public double playerX;
    public double playerY;
    public double playerZ;
    public boolean playerActive;

    /** Vertical capsule colliders (x, y0, y1, z, radius). */
    public int colliderCount;
    public final double[] colliderX = new double[MAX_COLLIDERS];
    public final double[] colliderY0 = new double[MAX_COLLIDERS];
    public final double[] colliderY1 = new double[MAX_COLLIDERS];
    public final double[] colliderZ = new double[MAX_COLLIDERS];
    public final double[] colliderRadius = new double[MAX_COLLIDERS];

    /** Simulation time in seconds. */
    public double timeSec;
    /** Step length in seconds. */
    public double dt;

    /** Dimension kind: 0 overworld, 1 nether, 2 end. */
    public int dimensionKind;

    /** Sky light normalized to 0..1. */
    public float skyLight01 = 1.0f;
    public float rain;
    public float thunder;

    public void setWind(float x, float y, float z) {
        this.windX = x;
        this.windY = y;
        this.windZ = z;
    }

    public void setPlayer(double x, double y, double z, boolean active) {
        this.playerX = x;
        this.playerY = y;
        this.playerZ = z;
        this.playerActive = active;
    }

    public void clearPlayer() {
        this.playerActive = false;
    }

    public void addCapsuleCollider(double x, double y0, double y1, double z, double radius) {
        if (colliderCount >= MAX_COLLIDERS || radius <= 0.0) {
            return;
        }
        int i = colliderCount++;
        colliderX[i] = x;
        colliderY0[i] = Math.min(y0, y1);
        colliderY1[i] = Math.max(y0, y1);
        colliderZ[i] = z;
        colliderRadius[i] = radius;
    }

    public void clearColliders() {
        colliderCount = 0;
    }

    public double windMagnitude() {
        return Math.sqrt((double) windX * windX + (double) windY * windY + (double) windZ * windZ);
    }
}
