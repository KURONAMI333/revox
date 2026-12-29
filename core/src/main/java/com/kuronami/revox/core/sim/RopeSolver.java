package com.kuronami.revox.core.sim;

/**
 * Position-based dynamics rope solver for 12..20 point masses (default 16).
 *
 * <p>Both endpoints are pinned exactly; the rest length is derived from the endpoint distance
 * times {@code max(1, slackFactor)}, so slack ropes sag and taut ropes stretch smoothly. When the
 * rope is uninitialized or an endpoint jumps far, all nodes are immediately re-placed on a
 * catenary-like curve (zero synchronous latency). Wind sway, gravity, hysteresis and NaN/Inf
 * recovery are handled internally.</p>
 */
public final class RopeSolver {
    public static final double VOXEL = 1.0 / 16.0;

    private final int nodeCount;
    private final double[] pos;
    private final double[] prev;
    private final double[] stable;

    private double hysteresisVoxels = 0.62;
    private boolean initialized;
    private boolean stableChanged = true;

    private double lastX0;
    private double lastY0;
    private double lastZ0;
    private double lastX1;
    private double lastY1;
    private double lastZ1;

    private static final double GRAVITY = 9.8;
    private static final double MAX_DISP_PER_STEP = 0.25;
    private static final int PBD_ITERATIONS = 4;

    public RopeSolver() {
        this(16);
    }

    public RopeSolver(int nodeCount) {
        if (nodeCount < 12) {
            nodeCount = 12;
        }
        if (nodeCount > 20) {
            nodeCount = 20;
        }
        this.nodeCount = nodeCount;
        this.pos = new double[nodeCount * 3];
        this.prev = new double[nodeCount * 3];
        this.stable = new double[nodeCount * 3];
    }

    public int nodeCount() {
        return nodeCount;
    }

    public void setHysteresis(double voxels) {
        this.hysteresisVoxels = voxels;
    }

    public double[] positions() {
        return pos;
    }

    public double[] stablePositions() {
        return stable;
    }

    public boolean wasStableChanged() {
        return stableChanged;
    }

    public void step(double x0, double y0, double z0, double x1, double y1, double z1,
                     float windX, float windY, float windZ, double timeSec, double dt,
                     double slackFactor) {
        double stepDt = dt > 0 ? dt : 0.05;
        if (stepDt > 0.1) {
            stepDt = 0.1;
        }
        double dxE = x1 - x0;
        double dyE = y1 - y0;
        double dzE = z1 - z0;
        double chord = Math.sqrt(dxE * dxE + dyE * dyE + dzE * dzE);
        double slack = slackFactor < 1.0 ? 1.0 : slackFactor;
        double totalLen = chord * slack;
        double seg = totalLen / (nodeCount - 1);
        if (seg < 1e-6) {
            seg = 1e-6;
        }

        double jumpLimit = Math.max(0.8, 24.0 * stepDt);
        boolean endpointJump = !initialized
                || Math.abs(x0 - lastX0) + Math.abs(y0 - lastY0) + Math.abs(z0 - lastZ0) > jumpLimit
                || Math.abs(x1 - lastX1) + Math.abs(y1 - lastY1) + Math.abs(z1 - lastZ1) > jumpLimit
                || !allFinite(pos);
        if (endpointJump) {
            placeCatenary(x0, y0, z0, x1, y1, z1, totalLen, chord);
            lastX0 = x0;
            lastY0 = y0;
            lastZ0 = z0;
            lastX1 = x1;
            lastY1 = y1;
            lastZ1 = z1;
            stableChanged = true;
            return;
        }

        // Integrate interior nodes (Verlet).
        double dt2 = stepDt * stepDt;
        double invDt = 1.0 / stepDt;
        double gustBase = 1.0 + 0.28 * Math.sin(timeSec * 2.3);
        for (int i = 1; i < nodeCount - 1; i++) {
            int k = i * 3;
            double vx = (pos[k] - prev[k]) * invDt;
            double vy = (pos[k + 1] - prev[k + 1]) * invDt;
            double vz = (pos[k + 2] - prev[k + 2]) * invDt;
            double t = i / (double) (nodeCount - 1);
            double sway = 0.6 + 0.4 * t;
            double gust = gustBase * (1.0 + 0.15 * Math.sin(timeSec * 3.7 + i * 0.6));
            double ax = (windX * gust * 1.4 - vx * 0.9) * sway;
            double ay = -GRAVITY + (windY * gust * 0.5 - vy * 0.5) * sway;
            double az = (windZ * gust * 1.4 - vz * 0.9) * sway;

            double ddx = vx * stepDt + ax * dt2;
            double ddy = vy * stepDt + ay * dt2;
            double ddz = vz * stepDt + az * dt2;
            double dLen2 = ddx * ddx + ddy * ddy + ddz * ddz;
            if (dLen2 > MAX_DISP_PER_STEP * MAX_DISP_PER_STEP) {
                double scale = MAX_DISP_PER_STEP / Math.sqrt(dLen2);
                ddx *= scale;
                ddy *= scale;
                ddz *= scale;
            }
            double oldX = pos[k];
            double oldY = pos[k + 1];
            double oldZ = pos[k + 2];
            pos[k] = oldX + ddx;
            pos[k + 1] = oldY + ddy;
            pos[k + 2] = oldZ + ddz;
            prev[k] = oldX;
            prev[k + 1] = oldY;
            prev[k + 2] = oldZ;
        }

        for (int it = 0; it < PBD_ITERATIONS; it++) {
            pinEndpoints(x0, y0, z0, x1, y1, z1);
            for (int i = 0; i < nodeCount - 1; i++) {
                distanceConstraint(i * 3, (i + 1) * 3, seg, 1.0);
            }
            // Mild bend stiffness keeps the rope from folding sharply.
            for (int i = 0; i < nodeCount - 2; i++) {
                distanceConstraint(i * 3, (i + 2) * 3, seg * 2.0, 0.12);
            }
        }
        pinEndpoints(x0, y0, z0, x1, y1, z1);
        lastX0 = x0;
        lastY0 = y0;
        lastZ0 = z0;
        lastX1 = x1;
        lastY1 = y1;
        lastZ1 = z1;

        if (!allFinite(pos)) {
            placeCatenary(x0, y0, z0, x1, y1, z1, totalLen, chord);
            stableChanged = true;
            return;
        }
        stableChanged = updateStable();
    }

    private void pinEndpoints(double x0, double y0, double z0, double x1, double y1, double z1) {
        pos[0] = x0;
        pos[1] = y0;
        pos[2] = z0;
        int e = (nodeCount - 1) * 3;
        pos[e] = x1;
        pos[e + 1] = y1;
        pos[e + 2] = z1;
    }

    private void placeCatenary(double x0, double y0, double z0, double x1, double y1, double z1,
                               double totalLen, double chord) {
        double sagSq = totalLen * totalLen - chord * chord;
        double sag = sagSq > 0.0 ? 0.35 * Math.sqrt(sagSq) : 0.0;
        for (int i = 0; i < nodeCount; i++) {
            double t = i / (double) (nodeCount - 1);
            int k = i * 3;
            double x = x0 + (x1 - x0) * t;
            double y = y0 + (y1 - y0) * t - sag * 4.0 * t * (1.0 - t);
            double z = z0 + (z1 - z0) * t;
            pos[k] = x;
            pos[k + 1] = y;
            pos[k + 2] = z;
            prev[k] = x;
            prev[k + 1] = y;
            prev[k + 2] = z;
            stable[k] = x;
            stable[k + 1] = y;
            stable[k + 2] = z;
        }
        initialized = true;
    }

    private void distanceConstraint(int i, int j, double rest, double stiffness) {
        int last = (nodeCount - 1) * 3;
        boolean pinI = i == 0 || i == last;
        boolean pinJ = j == 0 || j == last;
        if (pinI && pinJ) {
            return;
        }
        double dx = pos[j] - pos[i];
        double dy = pos[j + 1] - pos[i + 1];
        double dz = pos[j + 2] - pos[i + 2];
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1e-9) {
            return;
        }
        double diff = (dist - rest) / dist * stiffness;
        if (!pinI && !pinJ) {
            double half = diff * 0.5;
            pos[i] += dx * half;
            pos[i + 1] += dy * half;
            pos[i + 2] += dz * half;
            pos[j] -= dx * half;
            pos[j + 1] -= dy * half;
            pos[j + 2] -= dz * half;
        } else if (pinI) {
            pos[j] -= dx * diff;
            pos[j + 1] -= dy * diff;
            pos[j + 2] -= dz * diff;
        } else {
            pos[i] += dx * diff;
            pos[i + 1] += dy * diff;
            pos[i + 2] += dz * diff;
        }
    }

    private boolean allFinite(double[] arr) {
        for (int i = 0; i < arr.length; i++) {
            if (!Double.isFinite(arr[i])) {
                return false;
            }
        }
        return true;
    }

    private boolean updateStable() {
        double thresh2 = (hysteresisVoxels * VOXEL) * (hysteresisVoxels * VOXEL);
        boolean any = false;
        for (int i = 0; i < nodeCount; i++) {
            int k = i * 3;
            double dx = pos[k] - stable[k];
            double dy = pos[k + 1] - stable[k + 1];
            double dz = pos[k + 2] - stable[k + 2];
            if (dx * dx + dy * dy + dz * dz > thresh2) {
                stable[k] = pos[k];
                stable[k + 1] = pos[k + 1];
                stable[k + 2] = pos[k + 2];
                any = true;
            }
        }
        return any;
    }
}
