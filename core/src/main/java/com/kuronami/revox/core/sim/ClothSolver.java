package com.kuronami.revox.core.sim;

/**
 * Generic W x H point-grid cloth with Verlet integration and PBD (structural, shear, bend
 * constraints + top-down inextensibility tether).
 *
 * <p>Banner mode (default, 8x14, width 20/24, height 40/24): the top row is pinned; standing
 * banners are kept outside the pole cylinder (center (0.5, y, 0.5), y in [0.0, 1.75], r = 0.08),
 * wall banners are kept at localZ >= -0.375, and the player sphere (r = 0.55) plus up to
 * {@link SimInput#MAX_COLLIDERS} vertical capsules push the cloth.</p>
 *
 * <p>Cape mode (6x10, width 0.625, height 1.0): the shoulder pin row follows the player and every
 * cloth particle is kept behind the back plane at {@link #CAPE_BACK_OFFSET}.</p>
 *
 * <p>Stable (rasterized) positions only advance when a particle moved more than
 * {@link #hysteresisVoxels} voxels from the previous stable position.</p>
 */
public final class ClothSolver {
    public static final int COLS = 8;
    public static final int ROWS = 14;
    public static final int COUNT = COLS * ROWS;

    public static final double VOXEL = 1.0 / 16.0;
    public static final float DEFAULT_HYSTERESIS_VOXELS = 0.62f;

    public static final double CAPE_BACK_OFFSET = 0.0625;

    public static final double POLE_RADIUS = 0.08;
    public static final double POLE_RADIUS_SAFE = 0.095;
    public static final double POLE_TOP_Y = 1.75;
    public static final double WALL_MIN_LOCAL_Z = -0.375 + 0.04;

    public static final double PLAYER_RADIUS = 0.55;
    public static final double GRAVITY = 9.8;

    private static final int MODE_GENERIC = 0;
    private static final int MODE_BANNER = 1;
    private static final int MODE_CAPE = 2;

    private static final double BANNER_WIDTH = 20.0 / 24.0;
    private static final double BANNER_HEIGHT = 40.0 / 24.0;
    private static final double CAPE_WIDTH = 10.0 / 16.0;
    private static final double CAPE_HEIGHT = 16.0 / 16.0;
    private static final int CAPE_COLS = 6;
    private static final int CAPE_ROWS = 10;

    private static final double FLOOR_TOP_Y = 1.8125;
    private static final double FLOOR_TOP_Z = 1.5 / 24.0 + 1.0 / 32.0;
    private static final double WALL_TOP_Y = 0.8333;
    private static final double WALL_TOP_Z = -0.375 + 1.0 / 32.0;

    private static final int PBD_ITERATIONS = 3;
    private static final double MAX_DISP_PER_STEP = 0.25;

    public double dragNormal = 3.8;
    public double dragTangential = 2.6;
    public double velocityDamping = 0.92;

    public float hysteresisVoxels = DEFAULT_HYSTERESIS_VOXELS;

    private final int cols;
    private final int rows;
    private final int count;
    private final double width;
    private final double height;
    private final double restX;
    private final double restY;
    private final double restX2;
    private final double restY2;
    private final double restDiag2;
    private final double rest2X2;
    private final double rest2Y2;

    private int mode;

    private final double[] pos;
    private final double[] prev;
    private final double[] stable;
    private final double[] normalScratch = new double[3];
    private float curRotDeg = Float.NaN;
    private boolean curWall = false;
    private boolean initialized = false;
    private boolean stableChanged = true;

    public ClothSolver() {
        this(COLS, ROWS, BANNER_WIDTH, BANNER_HEIGHT, MODE_BANNER);
    }

    public ClothSolver(int cols, int rows, double width, double height) {
        this(cols, rows, width, height, MODE_GENERIC);
    }

    private ClothSolver(int cols, int rows, double width, double height, int mode) {
        this.cols = Math.max(2, cols);
        this.rows = Math.max(2, rows);
        this.count = this.cols * this.rows;
        this.width = width;
        this.height = height;
        this.restX = width / (this.cols - 1);
        this.restY = height / (this.rows - 1);
        this.restX2 = restX * restX;
        this.restY2 = restY * restY;
        this.restDiag2 = restX2 + restY2;
        this.rest2X2 = 4.0 * restX2;
        this.rest2Y2 = 4.0 * restY2;
        this.mode = mode;
        this.pos = new double[count * 3];
        this.prev = new double[count * 3];
        this.stable = new double[count * 3];
    }

    public static ClothSolver forBanner() {
        return new ClothSolver(COLS, ROWS, BANNER_WIDTH, BANNER_HEIGHT, MODE_BANNER);
    }

    public static ClothSolver forCape() {
        return new ClothSolver(CAPE_COLS, CAPE_ROWS, CAPE_WIDTH, CAPE_HEIGHT, MODE_CAPE);
    }

    /** Banner-grid static index helper (8-column layout). */
    public static int index(int col, int row) {
        return (row * COLS + col) * 3;
    }

    public static int particleIndex(int col, int row) {
        return (row * COLS + col) * 3;
    }

    private int idx(int col, int row) {
        return (row * cols + col) * 3;
    }

    public int cols() {
        return cols;
    }

    public int rows() {
        return rows;
    }

    public int particleCount() {
        return count;
    }

    public double width() {
        return width;
    }

    public double height() {
        return height;
    }

    public boolean isBanner() {
        return mode == MODE_BANNER;
    }

    public boolean isCape() {
        return mode == MODE_CAPE;
    }

    public void setHysteresis(double hysteresisVoxels) {
        this.hysteresisVoxels = (float) hysteresisVoxels;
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

    public double particleX(int col, int row) {
        return pos[idx(col, row)];
    }

    public double stableX(int col, int row) {
        return stable[idx(col, row)];
    }

    public double particleY(int col, int row) {
        return pos[idx(col, row) + 1];
    }

    public double stableY(int col, int row) {
        return stable[idx(col, row) + 1];
    }

    public double particleZ(int col, int row) {
        return pos[idx(col, row) + 2];
    }

    public double stableZ(int col, int row) {
        return stable[idx(col, row) + 2];
    }

    public boolean isInitialized() {
        return initialized;
    }

    // ---------- banner / generic step ----------

    public void step(SimInput in) {
        boolean reset = !initialized || in.isWall != curWall || Math.abs(in.rotDeg - curRotDeg) > 1e-4;
        if (reset) {
            init(in);
        }
        double dt = in.dt > 0 ? in.dt : 0.05;
        if (dt > 0.1) {
            dt = 0.1;
        }
        integrate(in, dt);
        for (int it = 0; it < PBD_ITERATIONS; it++) {
            solveConstraints(it == 0);
            applyCollisions(in);
        }
        // Final top-down inextensibility tether + collision pass guarantees cloth never overstretches.
        enforceTether();
        applyCollisions(in);
        if (!allFinite()) {
            init(in);
            stableChanged = true;
            return;
        }
        stableChanged = updateStable() || reset;
    }

    // ---------- cape step ----------

    /**
     * Step a cape-mode cloth attached to the player's shoulders using entity-relative coordinates
     * (origin at player feet or shoulder center so negative world coordinates retain full float
     * precision) and Minecraft's yaw convention ({@code forward = (-sin(yaw), 0, cos(yaw))},
     * {@code back = (sin(yaw), 0, -cos(yaw))}, {@code right = (-cos(yaw), 0, -sin(yaw))}).
     *
     * @param in          shared simulation input (wind, time, dt)
     * @param anchorX     entity-relative shoulder anchor X (blocks, typically 0.0)
     * @param anchorY     entity-relative shoulder anchor Y (blocks)
     * @param anchorZ     entity-relative shoulder anchor Z (blocks, typically 0.0)
     * @param yawDeg      Minecraft entity body yaw in degrees (0=+Z, 90=-X, 180=-Z, 270=+X)
     * @param leanRad     forward lean around the right axis (radians, e.g. crouching)
     * @param velX        player velocity X (blocks/sec)
     * @param velY        player velocity Y (blocks/sec)
     * @param velZ        player velocity Z (blocks/sec)
     */
    public void stepCape(SimInput in, double anchorX, double anchorY, double anchorZ,
                         float yawDeg, float leanRad, double velX, double velY, double velZ) {
        mode = MODE_CAPE;
        boolean reset = !initialized || !capeInitialized;
        if (reset) {
            initCape(anchorX, anchorY, anchorZ, yawDeg);
        }
        double dt = in.dt > 0 ? in.dt : 0.05;
        if (dt > 0.1) {
            dt = 0.1;
        }

        double yawRad = Math.toRadians(yawDeg);
        double sinYaw = Math.sin(yawRad);
        double cosYaw = Math.cos(yawRad);
        // Minecraft yaw: forward = (-sin, 0, cos), back = (sin, 0, -cos), right = (-cos, 0, -sin)
        double backX = sinYaw;
        double backZ = -cosYaw;
        double rightX = -cosYaw;
        double rightZ = -sinYaw;

        // Move shoulder pin row to the current shoulder line, keeping previous positions so the
        // pin motion transfers velocity into the cape through the PBD constraints.
        for (int c = 0; c < cols; c++) {
            int i = idx(c, 0);
            double lx = -width * 0.5 + width * c / (cols - 1.0);
            double px = anchorX + backX * CAPE_BACK_OFFSET + rightX * lx;
            double py = anchorY;
            double pz = anchorZ + backZ * CAPE_BACK_OFFSET + rightZ * lx;
            prev[i] = pos[i];
            prev[i + 1] = pos[i + 1];
            prev[i + 2] = pos[i + 2];
            pos[i] = px;
            pos[i + 1] = py;
            pos[i + 2] = pz;
        }

        integrateCape(in, dt, velX, velY, velZ);
        double nx = backX * Math.cos(leanRad);
        double ny = Math.sin(leanRad);
        double nz = backZ * Math.cos(leanRad);
        for (int it = 0; it < PBD_ITERATIONS; it++) {
            solveConstraints(it == 0);
            applyCapePlane(anchorX, anchorY, anchorZ, nx, ny, nz);
        }
        enforceTether();
        applyCapePlane(anchorX, anchorY, anchorZ, nx, ny, nz);
        if (!allFinite()) {
            initCape(anchorX, anchorY, anchorZ, yawDeg);
            stableChanged = true;
            return;
        }
        stableChanged = updateStable() || reset;
    }

    private boolean capeInitialized = false;

    private void initCape(double anchorX, double anchorY, double anchorZ, float yawDeg) {
        double yawRad = Math.toRadians(yawDeg);
        double sinYaw = Math.sin(yawRad);
        double cosYaw = Math.cos(yawRad);
        double backX = sinYaw;
        double backZ = -cosYaw;
        double rightX = -cosYaw;
        double rightZ = -sinYaw;
        for (int c = 0; c < cols; c++) {
            double lx = -width * 0.5 + width * c / (cols - 1.0);
            double px = anchorX + backX * CAPE_BACK_OFFSET + rightX * lx;
            double pz = anchorZ + backZ * CAPE_BACK_OFFSET + rightZ * lx;
            for (int r = 0; r < rows; r++) {
                int i = idx(c, r);
                double y = anchorY - restY * r;
                pos[i] = px;
                pos[i + 1] = y;
                pos[i + 2] = pz;
                prev[i] = px;
                prev[i + 1] = y;
                prev[i + 2] = pz;
            }
        }
        System.arraycopy(pos, 0, stable, 0, pos.length);
        initialized = true;
        capeInitialized = true;
        stableChanged = true;
    }

    // ---------- initialization ----------

    private void init(SimInput in) {
        double rad = Math.toRadians(-in.rotDeg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double topHalfWidth = width * 0.5;
        double topY = in.isWall ? WALL_TOP_Y : FLOOR_TOP_Y;
        double topZ = in.isWall ? WALL_TOP_Z : FLOOR_TOP_Z;
        for (int c = 0; c < cols; c++) {
            // c=0 maps to local +X (left edge when viewing front from +Z), matching BannerRenderer UVs.
            double lx = topHalfWidth - width * c / (cols - 1.0);
            double x = lx * cos + topZ * sin + 0.5;
            double z = -lx * sin + topZ * cos + 0.5;
            for (int r = 0; r < rows; r++) {
                int i = idx(c, r);
                double y = topY - restY * r;
                pos[i] = x;
                pos[i + 1] = y;
                pos[i + 2] = z;
                prev[i] = x;
                prev[i + 1] = y;
                prev[i + 2] = z;
            }
        }
        System.arraycopy(pos, 0, stable, 0, pos.length);
        initialized = true;
        curRotDeg = in.rotDeg;
        curWall = in.isWall;
        stableChanged = true;
    }

    // ---------- integration ----------

    private void integrate(SimInput in, double dt) {
        double t = in.timeSec;
        double invDt = 1.0 / dt;
        double dt2 = dt * dt;
        double windMag = in.windMagnitude();
        double windClamped = Math.min(windMag, 12.0);
        // Gentle breeze suppresses high-frequency flutter to avoid micro-shimmer.
        double flutterAmp = windMag > 1.2 ? Math.min((windMag - 1.0) * 1.1, 4.5) : 0.0;

        for (int r = 1; r < rows; r++) {
            double hem = r / (rows - 1.0);
            int rowBase = r * cols * 3;
            double rowX = pos[rowBase];
            double rowZ = pos[rowBase + 2];
            double rowGust = 1.0
                    + 0.18 * Math.sin(t * 2.4 - (rowX * 2.2 + rowZ * 1.6) - hem * 2.0)
                    + 0.08 * Math.sin(t * 4.7 - hem * 3.5);
            double flutterPhaseBase = t * 11.0 - r * 0.55;
            double flutterScale = flutterAmp * hem;
            double windLiftY = in.windY + (windClamped > 2.5 ? 0.12 * (windClamped - 2.5) * hem : 0.0);
            double wxBase = in.windX * rowGust;
            double wzBase = in.windZ * rowGust;

            for (int c = 0; c < cols; c++) {
                int i = rowBase + c * 3;
                double vx = (pos[i] - prev[i]) * velocityDamping * invDt;
                double vy = (pos[i + 1] - prev[i + 1]) * velocityDamping * invDt;
                double vz = (pos[i + 2] - prev[i + 2]) * velocityDamping * invDt;

                double flutter = flutterScale > 0.0
                        ? Math.sin(flutterPhaseBase + c * 0.85) * flutterScale
                        : 0.0;

                double wxRel = wxBase - vx;
                double wyRel = windLiftY - vy;
                double wzRel = wzBase - vz;

                double[] nrm = normalScratch;
                computeNormal(c, r, nrm);
                double nx = nrm[0];
                double ny = nrm[1];
                double nz = nrm[2];

                double normalComp = wxRel * nx + wyRel * ny + wzRel * nz;
                double tangX = wxRel - normalComp * nx;
                double tangY = wyRel - normalComp * ny;
                double tangZ = wzRel - normalComp * nz;

                // Hem curl + billowing lift when wind is strong.
                double ax = dragNormal * normalComp * nx + dragTangential * tangX + flutter * nx;
                double ay = dragNormal * normalComp * ny + dragTangential * tangY - GRAVITY + flutter * ny;
                double az = dragNormal * normalComp * nz + dragTangential * tangZ + flutter * nz;

                double dx = vx * dt + ax * dt2;
                double dy = vy * dt + ay * dt2;
                double dz = vz * dt + az * dt2;
                double dLen2 = dx * dx + dy * dy + dz * dz;
                if (dLen2 > MAX_DISP_PER_STEP * MAX_DISP_PER_STEP) {
                    double scale = MAX_DISP_PER_STEP / Math.sqrt(dLen2);
                    dx *= scale;
                    dy *= scale;
                    dz *= scale;
                }

                double oldX = pos[i];
                double oldY = pos[i + 1];
                double oldZ = pos[i + 2];
                pos[i] = oldX + dx;
                pos[i + 1] = oldY + dy;
                pos[i + 2] = oldZ + dz;
                prev[i] = oldX;
                prev[i + 1] = oldY;
                prev[i + 2] = oldZ;
            }
        }
    }

    private void integrateCape(SimInput in, double dt, double velX, double velY, double velZ) {
        double t = in.timeSec;
        double invDt = 1.0 / dt;
        double dt2 = dt * dt;
        // Relative air velocity: wind - player velocity.
        double relWindX = in.windX - velX;
        double relWindY = in.windY - velY;
        double relWindZ = in.windZ - velZ;
        double relMag = Math.sqrt(relWindX * relWindX + relWindY * relWindY + relWindZ * relWindZ);
        double flutterAmp = relMag > 1.2 ? Math.min((relMag - 1.0) * 0.9, 3.5) : 0.0;

        for (int r = 1; r < rows; r++) {
            double hem = r / (rows - 1.0);
            int rowBase = r * cols * 3;
            double flutterPhaseBase = t * 9.0 - r * 0.6;
            double flutterScale = flutterAmp * hem;
            double wxBase = relWindX * (1.0 + 0.12 * Math.sin(t * 2.2 - hem * 1.8));
            double wzBase = relWindZ * (1.0 + 0.12 * Math.sin(t * 2.2 - hem * 1.8));
            double wyBase = relWindY;

            for (int c = 0; c < cols; c++) {
                int i = rowBase + c * 3;
                double vx = (pos[i] - prev[i]) * velocityDamping * invDt;
                double vy = (pos[i + 1] - prev[i + 1]) * velocityDamping * invDt;
                double vz = (pos[i + 2] - prev[i + 2]) * velocityDamping * invDt;

                double flutter = flutterScale > 0.0
                        ? Math.sin(flutterPhaseBase + c * 0.9) * flutterScale
                        : 0.0;

                double wxRel = wxBase - vx;
                double wyRel = wyBase - vy;
                double wzRel = wzBase - vz;

                double[] nrm = normalScratch;
                computeNormal(c, r, nrm);
                double nx = nrm[0];
                double ny = nrm[1];
                double nz = nrm[2];

                double normalComp = wxRel * nx + wyRel * ny + wzRel * nz;
                double tangX = wxRel - normalComp * nx;
                double tangY = wyRel - normalComp * ny;
                double tangZ = wzRel - normalComp * nz;

                double ax = dragNormal * normalComp * nx + dragTangential * tangX + flutter * nx;
                double ay = dragNormal * normalComp * ny + dragTangential * tangY - GRAVITY + flutter * ny;
                double az = dragNormal * normalComp * nz + dragTangential * tangZ + flutter * nz;

                double dx = vx * dt + ax * dt2;
                double dy = vy * dt + ay * dt2;
                double dz = vz * dt + az * dt2;
                double dLen2 = dx * dx + dy * dy + dz * dz;
                if (dLen2 > MAX_DISP_PER_STEP * MAX_DISP_PER_STEP) {
                    double scale = MAX_DISP_PER_STEP / Math.sqrt(dLen2);
                    dx *= scale;
                    dy *= scale;
                    dz *= scale;
                }

                double oldX = pos[i];
                double oldY = pos[i + 1];
                double oldZ = pos[i + 2];
                pos[i] = oldX + dx;
                pos[i + 1] = oldY + dy;
                pos[i + 2] = oldZ + dz;
                prev[i] = oldX;
                prev[i + 1] = oldY;
                prev[i + 2] = oldZ;
            }
        }
    }

    /** Cloth surface normal from local neighbors. */
    private void computeNormal(int c, int r, double[] out) {
        int i0 = idx(c, r);
        double ax0 = pos[i0];
        double ay0 = pos[i0 + 1];
        double az0 = pos[i0 + 2];

        double rx;
        double ry;
        double rz;
        if (c + 1 < cols) {
            int ir = idx(c + 1, r);
            rx = pos[ir] - ax0;
            ry = pos[ir + 1] - ay0;
            rz = pos[ir + 2] - az0;
        } else {
            int il = idx(c - 1, r);
            rx = ax0 - pos[il];
            ry = ay0 - pos[il + 1];
            rz = az0 - pos[il + 2];
        }

        double dx;
        double dy;
        double dz;
        if (r + 1 < rows) {
            int id = idx(c, r + 1);
            dx = pos[id] - ax0;
            dy = pos[id + 1] - ay0;
            dz = pos[id + 2] - az0;
        } else {
            int iu = idx(c, r - 1);
            dx = ax0 - pos[iu];
            dy = ay0 - pos[iu + 1];
            dz = az0 - pos[iu + 2];
        }

        double nx = ry * dz - rz * dy;
        double ny = rz * dx - rx * dz;
        double nz = rx * dy - ry * dx;
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-9) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 1.0;
            return;
        }
        double inv = 1.0 / len;
        out[0] = nx * inv;
        out[1] = ny * inv;
        out[2] = nz * inv;
    }

    // ---------- PBD constraints ----------

    private void solveConstraints(boolean includeBend) {
        // Structural constraints (sqrt-free Pade PBD projection)
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols - 1; c++) {
                distanceConstraintSq(idx(c, r), idx(c + 1, r), restX2, 0.95);
            }
            if (r < rows - 1) {
                for (int c = 0; c < cols; c++) {
                    distanceConstraintSq(idx(c, r), idx(c, r + 1), restY2, 1.0);
                }
            }
        }
        // Shear constraints
        for (int r = 0; r < rows - 1; r++) {
            for (int c = 0; c < cols - 1; c++) {
                distanceConstraintSq(idx(c, r), idx(c + 1, r + 1), restDiag2, 0.65);
                distanceConstraintSq(idx(c + 1, r), idx(c, r + 1), restDiag2, 0.65);
            }
        }
        // Bend constraints on first iteration (allow graceful curl while resisting fold collapse)
        if (includeBend) {
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols - 2; c++) {
                    distanceConstraintSq(idx(c, r), idx(c + 2, r), rest2X2, 0.35);
                }
                if (r < rows - 2) {
                    for (int c = 0; c < cols; c++) {
                        distanceConstraintSq(idx(c, r), idx(c, r + 2), rest2Y2, 0.25);
                    }
                }
            }
        }
    }

    private void distanceConstraintSq(int i, int j, double rest2, double stiffness) {
        int pinnedLimit = cols * 3;
        boolean pinI = i < pinnedLimit;
        boolean pinJ = j < pinnedLimit;
        if (pinI && pinJ) {
            return;
        }
        double dx = pos[j] - pos[i];
        double dy = pos[j + 1] - pos[i + 1];
        double dz = pos[j + 2] - pos[i + 2];
        double dist2 = dx * dx + dy * dy + dz * dz;
        if (dist2 < 1e-18) {
            return;
        }
        // Sqrt-free Pade approximation of (dist - rest) / dist, accurate around dist ~= rest and bounded in (-1, 1).
        double factor = ((dist2 - rest2) / (dist2 + rest2)) * stiffness;
        if (!pinI && !pinJ) {
            double half = factor * 0.5;
            pos[i] += dx * half;
            pos[i + 1] += dy * half;
            pos[i + 2] += dz * half;
            pos[j] -= dx * half;
            pos[j + 1] -= dy * half;
            pos[j + 2] -= dz * half;
        } else if (pinI) {
            pos[j] -= dx * factor;
            pos[j + 1] -= dy * factor;
            pos[j + 2] -= dz * factor;
        } else {
            pos[i] += dx * factor;
            pos[i + 1] += dy * factor;
            pos[i + 2] += dz * factor;
        }
    }

    /**
     * Hard inextensibility tether from each pinned top vertex and along vertical chains so
     * extreme winds cannot over-stretch the cloth past its rest length (and thus never exceed
     * the 36^3 dynamic-origin voxel field).
     */
    private void enforceTether() {
        double maxSegY = restY * 1.04;
        for (int c = 0; c < cols; c++) {
            int topIdx = idx(c, 0);
            double tx = pos[topIdx];
            double ty = pos[topIdx + 1];
            double tz = pos[topIdx + 2];
            for (int r = 1; r < rows; r++) {
                int pi = idx(c, r - 1);
                int ci = idx(c, r);
                // Clamp segment length from parent row
                double dx = pos[ci] - pos[pi];
                double dy = pos[ci + 1] - pos[pi + 1];
                double dz = pos[ci + 2] - pos[pi + 2];
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d > maxSegY && d > 1e-9) {
                    double s = maxSegY / d;
                    pos[ci] = pos[pi] + dx * s;
                    pos[ci + 1] = pos[pi + 1] + dy * s;
                    pos[ci + 2] = pos[pi + 2] + dz * s;
                }
                // Also clamp total distance from top pin
                double tdx = pos[ci] - tx;
                double tdy = pos[ci + 1] - ty;
                double tdz = pos[ci + 2] - tz;
                double td = Math.sqrt(tdx * tdx + tdy * tdy + tdz * tdz);
                double maxTop = restY * r * 1.03;
                if (td > maxTop && td > 1e-9) {
                    double s = maxTop / td;
                    pos[ci] = tx + tdx * s;
                    pos[ci + 1] = ty + tdy * s;
                    pos[ci + 2] = tz + tdz * s;
                }
            }
        }
    }

    // ---------- collisions ----------

    private void applyCapePlane(double playerX, double playerY, double playerZ,
                                double nx, double ny, double nz) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = idx(c, r);
                double dx = pos[i] - playerX;
                double dy = pos[i + 1] - playerY;
                double dz = pos[i + 2] - playerZ;
                double d = dx * nx + dy * ny + dz * nz;
                if (d < CAPE_BACK_OFFSET) {
                    double push = CAPE_BACK_OFFSET - d;
                    pos[i] += nx * push;
                    pos[i + 1] += ny * push;
                    pos[i + 2] += nz * push;
                }
            }
        }
    }

    private void applyCollisions(SimInput in) {
        if (mode == MODE_BANNER) {
            double rad = Math.toRadians(-in.rotDeg);
            double cos = Math.cos(rad);
            double sin = Math.sin(rad);
            for (int r = 1; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int i = idx(c, r);
                    double x = pos[i];
                    double y = pos[i + 1];
                    double z = pos[i + 2];
                    if (in.isWall) {
                        // Wall constraint in pre-rotation local coordinates: localZ >= WALL_MIN_LOCAL_Z.
                        double lz = (x - 0.5) * sin + (z - 0.5) * cos;
                        if (lz < WALL_MIN_LOCAL_Z) {
                            double shift = WALL_MIN_LOCAL_Z - lz;
                            x += shift * sin;
                            z += shift * cos;
                            pos[i] = x;
                            pos[i + 2] = z;
                        }
                    } else {
                        double cx = x - 0.5;
                        double cz = z - 0.5;
                        if (y >= 0.0 && y <= POLE_TOP_Y) {
                            double d = Math.hypot(cx, cz);
                            if (d < POLE_RADIUS_SAFE && d > 1e-6) {
                                double inv = POLE_RADIUS_SAFE / d;
                                pos[i] = 0.5 + cx * inv;
                                pos[i + 2] = 0.5 + cz * inv;
                            } else if (d <= 1e-6) {
                                pos[i] = 0.5 + POLE_RADIUS_SAFE * sin;
                                pos[i + 2] = 0.5 + POLE_RADIUS_SAFE * cos;
                            }
                        }
                    }
                }
            }
        }
        if (in.playerActive) {
            double px = in.playerX;
            double py = in.playerY;
            double pz = in.playerZ;
            double pr2 = PLAYER_RADIUS * PLAYER_RADIUS;
            for (int r = 1; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int i = idx(c, r);
                    double dx = pos[i] - px;
                    double dy = pos[i + 1] - py;
                    double dz = pos[i + 2] - pz;
                    double d2 = dx * dx + dy * dy + dz * dz;
                    if (d2 < pr2 && d2 > 1e-12) {
                        double targetD = PLAYER_RADIUS / Math.sqrt(d2);
                        pos[i] = px + dx * targetD;
                        pos[i + 1] = py + dy * targetD;
                        pos[i + 2] = pz + dz * targetD;
                    }
                }
            }
        }
        for (int k = 0; k < in.colliderCount; k++) {
            double cx = in.colliderX[k];
            double y0 = in.colliderY0[k];
            double y1 = in.colliderY1[k];
            double cz = in.colliderZ[k];
            double radius = in.colliderRadius[k];
            double r2 = radius * radius;
            for (int r = 1; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int i = idx(c, r);
                    double py = pos[i + 1];
                    double clampedY = py < y0 ? y0 : (py > y1 ? y1 : py);
                    double dx = pos[i] - cx;
                    double dy = py - clampedY;
                    double dz = pos[i + 2] - cz;
                    double d2 = dx * dx + dy * dy + dz * dz;
                    if (d2 >= r2) {
                        continue;
                    }
                    if (d2 > 1e-12) {
                        double scale = radius / Math.sqrt(d2);
                        pos[i] = cx + dx * scale;
                        pos[i + 1] = clampedY + dy * scale;
                        pos[i + 2] = cz + dz * scale;
                    } else {
                        double rdx = pos[i] - cx;
                        double rdz = pos[i + 2] - cz;
                        double len = Math.hypot(rdx, rdz);
                        if (len > 1e-9) {
                            pos[i] = cx + rdx / len * radius;
                            pos[i + 2] = cz + rdz / len * radius;
                        } else {
                            pos[i] = cx + radius;
                        }
                    }
                }
            }
        }
    }

    private boolean allFinite() {
        for (int i = 0; i < pos.length; i++) {
            if (!Double.isFinite(pos[i])) {
                return false;
            }
        }
        return true;
    }

    // ---------- stable positions / hysteresis ----------

    private boolean updateStable() {
        double thresh2 = (hysteresisVoxels * VOXEL) * (hysteresisVoxels * VOXEL);
        boolean anyChanged = false;
        for (int i = 0; i < count; i++) {
            int k = i * 3;
            double dx = pos[k] - stable[k];
            double dy = pos[k + 1] - stable[k + 1];
            double dz = pos[k + 2] - stable[k + 2];
            if (dx * dx + dy * dy + dz * dz > thresh2) {
                stable[k] = pos[k];
                stable[k + 1] = pos[k + 1];
                stable[k + 2] = pos[k + 2];
                anyChanged = true;
            }
        }
        return anyChanged;
    }
}
