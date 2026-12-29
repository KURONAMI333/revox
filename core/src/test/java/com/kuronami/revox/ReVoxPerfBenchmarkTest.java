package com.kuronami.revox;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kuronami.revox.core.budget.BudgetManager;
import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.grid.VoxelFieldPool;
import com.kuronami.revox.core.mesh.BakedVoxelMesh;
import com.kuronami.revox.core.mesh.VoxelMesher;
import com.kuronami.revox.core.raster.BoxVoxelizer;
import com.kuronami.revox.core.raster.LineVoxelizer;
import com.kuronami.revox.core.raster.QuadVoxelizer;
import com.kuronami.revox.core.sim.ClothSolver;
import com.kuronami.revox.core.sim.PendulumSolver;
import com.kuronami.revox.core.sim.RopeSolver;
import com.kuronami.revox.core.sim.SimInput;
import com.kuronami.revox.core.sim.WindField;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Pure-Java CPU benchmark: 30 banners (both color + shadow silhouette meshes) + 20 hanging
 * chain/lantern pendulums + 10 leashes + 4 player capes with 2-group staggered tick cadence.
 * Verifies post-warmup p95 < 1.5 ms per simulation tick.
 */
public class ReVoxPerfBenchmarkTest {
    private static final int BANNERS = 30;
    private static final int PENDULUMS = 20;
    private static final int ROPES = 10;
    private static final int CAPES = 4;
    private static final int WARMUP_TICKS = 160;
    private static final int MEASURED_TICKS = 240;
    private static final double DT = 0.05;

    @Test
    void fullSceneStaggeredTickStaysUnderBudget() {
        WindField wind = new WindField();
        VoxelFieldPool pool = new VoxelFieldPool(4);
        VoxelMesher mesher = new VoxelMesher();
        QuadVoxelizer quadVox = new QuadVoxelizer();
        LineVoxelizer lineVox = new LineVoxelizer();
        BoxVoxelizer boxVox = new BoxVoxelizer();
        SimInput in = new SimInput();
        float[] windOut = new float[3];

        ClothSolver[] banners = new ClothSolver[BANNERS];
        BakedVoxelMesh[] bannerMeshes = new BakedVoxelMesh[BANNERS];
        BakedVoxelMesh[] bannerShadows = new BakedVoxelMesh[BANNERS];
        for (int i = 0; i < BANNERS; i++) {
            banners[i] = ClothSolver.forBanner();
            bannerMeshes[i] = new BakedVoxelMesh(256);
            bannerShadows[i] = new BakedVoxelMesh(128);
        }

        PendulumSolver[] pendulums = new PendulumSolver[PENDULUMS];
        BakedVoxelMesh[] pendMeshes = new BakedVoxelMesh[PENDULUMS];
        for (int i = 0; i < PENDULUMS; i++) {
            pendulums[i] = new PendulumSolver(1 + (i % 4), true);
            pendMeshes[i] = new BakedVoxelMesh(128);
        }

        RopeSolver[] ropes = new RopeSolver[ROPES];
        BakedVoxelMesh[] ropeMeshes = new BakedVoxelMesh[ROPES];
        for (int i = 0; i < ROPES; i++) {
            ropes[i] = new RopeSolver(16);
            ropeMeshes[i] = new BakedVoxelMesh(128);
        }

        ClothSolver[] capes = new ClothSolver[CAPES];
        BakedVoxelMesh[] capeMeshes = new BakedVoxelMesh[CAPES];
        for (int i = 0; i < CAPES; i++) {
            capes[i] = ClothSolver.forCape();
            capeMeshes[i] = new BakedVoxelMesh(128);
        }

        int[] bannerPat = new int[14 * 27];
        for (int y = 0; y < 27; y++) {
            for (int x = 0; x < 14; x++) {
                boolean border = x == 0 || x == 13 || y == 0 || y == 26;
                bannerPat[y * 14 + x] = border ? 0xFF222222 : (((x + y) & 1) == 0 ? 0xFFCC3344 : 0xFFF2EFE6);
            }
        }
        int[] capePat = new int[10 * 16];
        Arrays.fill(capePat, 0xFF2A4B8D);
        int[] leashPat = {0x80664D, 0x594736};
        int[] chainPat = {0x383C44, 0x525760};
        int[] lanternSide = new int[256];
        int[] lanternTop = new int[256];
        Arrays.fill(lanternTop, 0xFF3B3E44);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                boolean border = x < 3 || x >= 13 || y < 3 || y >= 13;
                lanternSide[y * 16 + x] = border ? 0xFF3B3E44 : 0xFFFFC43A;
            }
        }

        double[] chainPts = new double[6];
        double[] tipPos = new double[3];
        long[] samplesNs = new long[MEASURED_TICKS];
        long totalQuads = 0;

        int totalTicks = WARMUP_TICKS + MEASURED_TICKS;
        for (int tick = 0; tick < totalTicks; tick++) {
            double timeSec = (tick + 1) * DT;
            long t0 = System.nanoTime();
            VoxelField field = pool.acquire();

            for (int i = 0; i < BANNERS; i++) {
                if (!BudgetManager.shouldSimulateThisTick(tick, i, BudgetManager.LodTier.HIGH_DETAIL)) {
                    continue;
                }
                wind.sampleWind(i * 2.0, 68.0, 0.0, timeSec, 1.0f, 0.8f, 0.4f, windOut);
                in.rotDeg = (i % 8) * 22.5f;
                in.isWall = (i % 5) == 0;
                in.dt = DT * 2.0;
                in.timeSec = timeSec;
                in.setWind(windOut[0], windOut[1], windOut[2]);
                banners[i].step(in);
                quadVox.rasterize(banners[i], bannerPat, 14, 27, field, in.isWall, in.rotDeg);
                mesher.meshWithShadow(field, bannerMeshes[i], bannerShadows[i]);
                totalQuads += bannerMeshes[i].quadCount() + bannerShadows[i].quadCount();
            }

            for (int i = 0; i < PENDULUMS; i++) {
                if (!BudgetManager.shouldSimulateThisTick(tick, i + 100, BudgetManager.LodTier.HIGH_DETAIL)) {
                    continue;
                }
                wind.sampleWind(i * 3.0, 70.0, 4.0, timeSec, 1.0f, 0.5f, 0.2f, windOut);
                pendulums[i].step(windOut[0], windOut[1], windOut[2], timeSec, DT * 2.0);
                pendulums[i].chainSegmentPoint(pendulums[i].chainBlocks(), tipPos);
                // Keep chain tip within 1.4 blocks for single-field lantern bench; long chains use per-segment pass.
                chainPts[0] = 0.5; chainPts[1] = 1.5; chainPts[2] = 0.5;
                chainPts[3] = 0.5 + tipPos[0] * 0.25;
                chainPts[4] = 1.5 + tipPos[1] * 0.25;
                chainPts[5] = 0.5 + tipPos[2] * 0.25;
                lineVox.rasterizePolyline(field, chainPts, 2, chainPat, 1);
                boxVox.paintBox(field, chainPts[3], chainPts[4] - 0.2, chainPts[5],
                        pendulums[i].stableTiltX(), pendulums[i].stableTiltZ(), 0.0,
                        6, 7, 6, lanternSide, lanternTop, true);
                mesher.mesh(field, pendMeshes[i]);
                totalQuads += pendMeshes[i].quadCount();
            }

            for (int i = 0; i < ROPES; i++) {
                if (!BudgetManager.shouldSimulateThisTick(tick, i + 200, BudgetManager.LodTier.HIGH_DETAIL)) {
                    continue;
                }
                wind.sampleWind(i * 2.5, 65.0, -3.0, timeSec, 1.0f, 0.4f, 0.0f, windOut);
                ropes[i].step(0.0, 1.1, 0.0, 1.3, 0.8, 0.6, windOut[0], windOut[1], windOut[2],
                        timeSec, DT * 2.0, 1.12);
                lineVox.rasterizePolyline(field, ropes[i].stablePositions(), ropes[i].nodeCount(), leashPat, 2);
                mesher.mesh(field, ropeMeshes[i]);
                totalQuads += ropeMeshes[i].quadCount();
            }

            for (int i = 0; i < CAPES; i++) {
                wind.sampleWind(i * 4.0, 66.0, 2.0, timeSec, 1.0f, 0.5f, 0.0f, windOut);
                in.dt = DT;
                in.timeSec = timeSec;
                in.setWind(windOut[0], windOut[1], windOut[2]);
                capes[i].stepCape(in, 0.5, 1.4, 0.5, (float) (i * 45.0), 0.1f, 0.0, 0.0, 4.0);
                quadVox.rasterize(capes[i], capePat, 10, 16, field, false, 0.0f);
                mesher.mesh(field, capeMeshes[i]);
                totalQuads += capeMeshes[i].quadCount();
            }

            pool.release(field);
            long elapsed = System.nanoTime() - t0;
            if (tick >= WARMUP_TICKS) {
                samplesNs[tick - WARMUP_TICKS] = elapsed;
            }
        }

        Arrays.sort(samplesNs);
        double p50Ms = samplesNs[MEASURED_TICKS / 2] / 1_000_000.0;
        double p75Ms = samplesNs[(int) (MEASURED_TICKS * 0.75)] / 1_000_000.0;
        double p95Ms = samplesNs[(int) (MEASURED_TICKS * 0.95)] / 1_000_000.0;
        double p99Ms = samplesNs[(int) (MEASURED_TICKS * 0.99)] / 1_000_000.0;
        System.out.printf("ReVoxPerfBenchmark: p50=%.3f ms, p75=%.3f ms, p95=%.3f ms, p99=%.3f ms, totalQuads=%d%n",
                p50Ms, p75Ms, p95Ms, p99Ms, totalQuads);
        assertTrue(totalQuads > 0, "benchmark must emit quads");
        assertTrue(p95Ms < 1.5, String.format("p95 %.3f ms exceeded 1.5 ms budget", p95Ms));
    }
}
