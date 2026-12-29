package com.kuronami.revox;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.raster.QuadVoxelizer;
import com.kuronami.revox.core.sim.ClothSolver;
import com.kuronami.revox.core.sim.PendulumSolver;
import com.kuronami.revox.core.sim.SimInput;
import org.junit.jupiter.api.Test;

/**
 * Dynamic-origin field safety and collision constraints across extreme wind vectors from 0 to 180
 * degrees: zero dropped cells, no occupied voxel inside the standing-banner pole cylinder, no
 * wall-banner voxel behind localZ = -0.375, player/capsule push-out, cape back-plane collision
 * prevention, and pendulum max-angle clamping with damping.
 */
public class DynamicOriginAndCollisionTest {
    private static final double DT = 0.05;
    private static final int PATTERN_W = 8;
    private static final int PATTERN_H = 14;
    private static final double POLE_TEST_RADIUS = 0.08;
    private static final double WALL_TEST_MIN_Z = -0.375;

    @Test
    void standingBannerAcrossAllAnglesHasNoDropsAndNoPoleCells() {
        float[] angles = {0.0f, 22.5f, 45.0f, 67.5f, 90.0f, 112.5f, 135.0f, 157.5f, 180.0f};
        for (float rot : angles) {
            VoxelField field = runBanner(rot, false, 8.0f);
            assertEquals(0, field.droppedCount(), "out-of-bounds drops at rot=" + rot);
            assertTrue(occupiedCount(field) > 100, "empty raster at rot=" + rot);
            forEachOccupied(field, (cx, cy, cz) -> {
                if (cy >= 0.0 && cy <= 1.75) {
                    double d = Math.hypot(cx - 0.5, cz - 0.5);
                    assertTrue(d >= POLE_TEST_RADIUS - 1e-9,
                            "pole-cylinder voxel at rot=" + rot + ": d=" + d
                                    + " center=(" + cx + "," + cy + "," + cz + ")");
                }
            });
        }
    }

    @Test
    void wallBannerAcrossAllAnglesHasNoDropsAndStaysInFrontOfWallPlane() {
        float[] angles = {0.0f, 22.5f, 45.0f, 67.5f, 90.0f, 112.5f, 135.0f, 157.5f, 180.0f};
        for (float rot : angles) {
            VoxelField field = runBanner(rot, true, 8.0f);
            assertEquals(0, field.droppedCount(), "out-of-bounds drops at wall rot=" + rot);
            assertTrue(occupiedCount(field) > 100, "empty wall raster at rot=" + rot);
            double a = Math.toRadians(-rot);
            double sin = Math.sin(a);
            double cos = Math.cos(a);
            forEachOccupied(field, (cx, cy, cz) -> {
                double lz = (cx - 0.5) * sin + (cz - 0.5) * cos;
                assertTrue(lz >= WALL_TEST_MIN_Z - 1e-9,
                        "wall voxel behind localZ=-0.375 at rot=" + rot + ": lz=" + lz);
            });
        }
    }

    @Test
    void playerSpherePushesClothOut() {
        ClothSolver cloth = new ClothSolver();
        SimInput in = new SimInput();
        in.rotDeg = 0.0f;
        in.isWall = false;
        in.dt = DT;
        in.setWind(0.0f, 0.0f, 0.4f);
        // Player standing right in front of the hanging cloth.
        in.setPlayer(0.5, 1.0, 0.35, true);
        for (int step = 1; step <= 60; step++) {
            in.timeSec = step * DT;
            cloth.step(in);
        }
        double[] pos = cloth.positions();
        boolean anyTouching = false;
        for (int i = 0; i < ClothSolver.COUNT; i++) {
            double dx = pos[i * 3] - in.playerX;
            double dy = pos[i * 3 + 1] - in.playerY;
            double dz = pos[i * 3 + 2] - in.playerZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            assertTrue(dist >= ClothSolver.PLAYER_RADIUS - 1e-6,
                    "cloth particle inside player sphere: dist=" + dist);
            if (dist < ClothSolver.PLAYER_RADIUS + 0.05) {
                anyTouching = true;
            }
        }
        assertTrue(anyTouching, "player sphere did not contact the cloth");
    }

    @Test
    void capsuleColliderPushesClothOut() {
        ClothSolver cloth = new ClothSolver();
        SimInput in = new SimInput();
        in.rotDeg = 0.0f;
        in.isWall = false;
        in.dt = DT;
        in.setWind(0.0f, 0.0f, 0.4f);
        in.clearPlayer();
        in.clearColliders();
        assertEquals(0, in.colliderCount);
        in.addCapsuleCollider(0.5, 0.2, 1.5, 0.8, 0.35);
        assertEquals(1, in.colliderCount);
        for (int step = 1; step <= 60; step++) {
            in.timeSec = step * DT;
            cloth.step(in);
        }
        double[] pos = cloth.positions();
        boolean anyTouching = false;
        for (int r = 1; r < cloth.rows(); r++) {
            for (int c = 0; c < cloth.cols(); c++) {
                int i = (r * cloth.cols() + c) * 3;
                double py = pos[i + 1];
                double clampedY = py < 0.2 ? 0.2 : (py > 1.5 ? 1.5 : py);
                double dx = pos[i] - 0.5;
                double dy = py - clampedY;
                double dz = pos[i + 2] - 0.8;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                assertTrue(dist >= 0.35 - 1e-6,
                        "cloth particle inside capsule collider: dist=" + dist);
                if (dist < 0.35 + 0.05) {
                    anyTouching = true;
                }
            }
        }
        assertTrue(anyTouching, "capsule collider did not contact the cloth");
        // The capsule helper clamps at MAX_COLLIDERS.
        in.clearColliders();
        for (int k = 0; k < 10; k++) {
            in.addCapsuleCollider(k, 0, 2, 0, 0.3);
        }
        assertEquals(SimInput.MAX_COLLIDERS, in.colliderCount);
    }

    @Test
    void capeStaysBehindBackPlaneAndFollowsShoulderPins() {
        ClothSolver cape = ClothSolver.forCape();
        assertEquals(6, cape.cols());
        assertEquals(10, cape.rows());
        assertEquals(60, cape.particleCount());
        assertEquals(0.625, cape.width(), 1e-12);
        assertEquals(1.0, cape.height(), 1e-12);
        assertTrue(cape.isCape());
        assertFalse(cape.isBanner());
        assertFalse(cape.isInitialized());

        SimInput in = new SimInput();
        in.dt = DT;
        // Entity-relative coordinates & Minecraft yaw convention: yaw=90 faces -X, back=+X.
        double px = 0.0;
        double py = 1.4;
        double pz = 0.0;
        float yawDeg = 90.0f;
        double yawRad = Math.toRadians(yawDeg);
        double backX = Math.sin(yawRad);
        double backZ = -Math.cos(yawRad);
        double rightX = -Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);
        double forwardX = -Math.sin(yawRad);
        double forwardZ = Math.cos(yawRad);

        for (int step = 1; step <= 80; step++) {
            in.timeSec = step * DT;
            in.setWind((float) (0.8 * Math.sin(step * 0.2)), 0.0f, 0.5f);
            // Running forward (-X at yaw=90) pushes cloth behind the back (+X).
            cape.stepCape(in, px, py, pz, yawDeg, 0.0f,
                    forwardX * 2.0, 0.0, forwardZ * 2.0);
        }
        assertTrue(cape.isInitialized());
        // At yaw=90 (facing -X), back is +X, so every cape particle must have x >= +CAPE_BACK_OFFSET.
        assertTrue(cape.particleX(2, 5) >= ClothSolver.CAPE_BACK_OFFSET - 1e-6,
                "at MC yaw=90 (facing -X), cape must be behind back (+X), got x=" + cape.particleX(2, 5));

        double[] pos = cape.positions();
        double minPlane = Double.POSITIVE_INFINITY;
        for (int i = 0; i < cape.particleCount(); i++) {
            double dx = pos[i * 3] - px;
            double dy = pos[i * 3 + 1] - py;
            double dz = pos[i * 3 + 2] - pz;
            double d = dx * backX + dy * 0.0 + dz * backZ;
            if (d < minPlane) {
                minPlane = d;
            }
            assertTrue(d >= ClothSolver.CAPE_BACK_OFFSET - 1e-6,
                    "cape particle " + i + " penetrated back plane: d=" + d);
        }
        assertTrue(minPlane >= ClothSolver.CAPE_BACK_OFFSET - 1e-6);

        // Row 0 is the shoulder pin row: player + back * offset + right * lx, y = playerY.
        for (int c = 0; c < cape.cols(); c++) {
            int i = c * 3;
            double lx = -cape.width() * 0.5 + cape.width() * c / (cape.cols() - 1.0);
            double ex = px + backX * ClothSolver.CAPE_BACK_OFFSET + rightX * lx;
            double ey = py;
            double ez = pz + backZ * ClothSolver.CAPE_BACK_OFFSET + rightZ * lx;
            assertEquals(ex, pos[i], 1e-6, "shoulder pin X at col " + c);
            assertEquals(ey, pos[i + 1], 1e-6, "shoulder pin Y at col " + c);
            assertEquals(ez, pos[i + 2], 1e-6, "shoulder pin Z at col " + c);
        }

        // NaN recovery: a corrupted particle is reset to the shoulder-hung layout.
        pos[31 * 3 + 1] = Double.NaN;
        in.timeSec += DT;
        cape.stepCape(in, px, py, pz, yawDeg, 0.0f, 0.0, 0.0, 0.0);
        double[] recovered = cape.positions();
        for (int i = 0; i < recovered.length; i++) {
            assertTrue(Double.isFinite(recovered[i]), "NaN/Inf after recovery at " + i);
        }
        for (int i = 0; i < cape.particleCount(); i++) {
            double d = (recovered[i * 3] - px) * backX + (recovered[i * 3 + 2] - pz) * backZ;
            assertTrue(d >= ClothSolver.CAPE_BACK_OFFSET - 1e-6,
                    "recovered cape particle " + i + " violated back plane: d=" + d);
        }
    }

    @Test
    void pendulumClampsTiltAndDecaysWithoutWind() {
        PendulumSolver pendulum = new PendulumSolver(4, true);
        assertEquals(4, pendulum.chainBlocks());
        assertTrue(pendulum.hasLantern());
        assertEquals(4.5, pendulum.totalLengthBlocks(), 1e-12);

        double[] out = new double[3];
        pendulum.chainSegmentPoint(0, out);
        assertArrayEquals(new double[]{0.0, 0.0, 0.0}, out, 1e-12);
        pendulum.chainSegmentPoint(4, out);
        assertEquals(0.0, out[0], 1e-12);
        assertEquals(-4.0, out[1], 1e-12);
        assertEquals(0.0, out[2], 1e-12);
        pendulum.lanternCenter(out);
        assertEquals(0.0, out[0], 1e-12);
        assertEquals(-4.5, out[1], 1e-12);
        assertEquals(0.0, out[2], 1e-12);

        // Strong wind clamps the combined tilt to MAX_ANGLE_RAD.
        for (int step = 1; step <= 120; step++) {
            pendulum.step(18.0f, 0.0f, 6.0f, step * DT, DT);
        }
        double mag = Math.hypot(pendulum.tiltX(), pendulum.tiltZ());
        assertTrue(mag <= PendulumSolver.MAX_ANGLE_RAD + 1e-9,
                "combined tilt " + mag + " exceeds MAX_ANGLE_RAD");
        assertTrue(mag > PendulumSolver.MAX_ANGLE_RAD - 1e-2,
                "strong wind should saturate the clamp, got " + mag);
        assertTrue(Math.abs(pendulum.tiltX()) <= PendulumSolver.MAX_ANGLE_RAD + 1e-9);
        assertTrue(Math.abs(pendulum.tiltZ()) <= PendulumSolver.MAX_ANGLE_RAD + 1e-9);

        // Chain points keep their segment lengths and the lantern hangs below the chain end.
        pendulum.chainSegmentPoint(4, out);
        assertEquals(4.0, Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]), 1e-9);
        double chainEndY = out[1];
        double[] lantern = new double[3];
        pendulum.lanternCenter(lantern);
        assertEquals(4.5, Math.sqrt(lantern[0] * lantern[0] + lantern[1] * lantern[1]
                + lantern[2] * lantern[2]), 1e-9);
        assertTrue(lantern[1] < chainEndY, "lantern must hang below the chain lower end");

        // Impulse with no wind: underdamped pendulum swings smoothly and settles near rest.
        PendulumSolver damped = new PendulumSolver(3, false);
        assertEquals(3, damped.chainBlocks());
        assertFalse(damped.hasLantern());
        damped.applyImpulse(2.5, 0.0);
        double peakMag = 0.0;
        double finalMag = 0.0;
        for (int step = 0; step < 300; step++) {
            damped.step(0.0f, 0.0f, 0.0f, step * DT, DT);
            double m = Math.hypot(damped.tiltX(), damped.tiltZ());
            assertTrue(m <= PendulumSolver.MAX_ANGLE_RAD + 1e-9);
            if (m > peakMag) {
                peakMag = m;
            }
            finalMag = m;
        }
        assertTrue(peakMag > 0.1, "impulse should swing the pendulum");
        assertTrue(finalMag < 0.01, "pendulum should settle near rest, got " + finalMag);
    }

    @Test
    void voxelFieldZeroWriteThenColorWriteStillMeshes() {
        VoxelField field = new VoxelField();
        field.reset(0, 0, 0);
        field.set(5, 5, 5, 0);
        field.set(5, 5, 5, com.kuronami.revox.core.grid.VoxelColor.pack(220, 60, 40, false));
        com.kuronami.revox.core.mesh.BakedVoxelMesh mesh = new com.kuronami.revox.core.mesh.BakedVoxelMesh();
        new com.kuronami.revox.core.mesh.VoxelMesher().mesh(field, mesh);
        assertEquals(6, mesh.quadCount(), "cell written 0 then non-zero must still emit 6 quads");
    }

    private static VoxelField runBanner(float rotDeg, boolean isWall, float windMag) {
        ClothSolver cloth = new ClothSolver();
        SimInput in = new SimInput();
        in.rotDeg = rotDeg;
        in.isWall = isWall;
        in.dt = DT;
        double a = Math.toRadians(rotDeg);
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        // Strong local wind (perpendicular to the banner face, +Z local for wall, -Z for standing).
        double lz = isWall ? windMag : -windMag;
        double lx = 0.35 * windMag;
        double wx = lx * cos - lz * sin;
        double wz = lx * sin + lz * cos;
        in.setWind((float) wx, 0.0f, (float) wz);
        for (int step = 1; step <= 60; step++) {
            in.timeSec = step * DT;
            cloth.step(in);
        }
        int[] pattern = new int[PATTERN_W * PATTERN_H];
        for (int y = 0; y < PATTERN_H; y++) {
            for (int x = 0; x < PATTERN_W; x++) {
                pattern[y * PATTERN_W + x] = 0xFF2266AA;
            }
        }
        VoxelField field = new VoxelField();
        new QuadVoxelizer().rasterize(cloth, pattern, PATTERN_W, PATTERN_H, field, isWall, rotDeg);
        return field;
    }

    private interface CellVisitor {
        void visit(double cx, double cy, double cz);
    }

    private static int occupiedCount(VoxelField field) {
        int count = 0;
        for (int y = 0; y < VoxelField.SIZE; y++) {
            for (int z = 0; z < VoxelField.SIZE; z++) {
                for (int x = 0; x < VoxelField.SIZE; x++) {
                    if (field.get(x, y, z) != 0) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static void forEachOccupied(VoxelField field, CellVisitor visitor) {
        for (int y = 0; y < VoxelField.SIZE; y++) {
            for (int z = 0; z < VoxelField.SIZE; z++) {
                for (int x = 0; x < VoxelField.SIZE; x++) {
                    if (field.get(x, y, z) == 0) {
                        continue;
                    }
                    double cx = (field.originVx + x + 0.5) / 16.0;
                    double cy = (field.originVy + y + 0.5) / 16.0;
                    double cz = (field.originVz + z + 0.5) / 16.0;
                    visitor.visit(cx, cy, cz);
                }
            }
        }
    }
}
