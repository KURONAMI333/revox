package com.kuronami.revox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.kuronami.revox.api.ReVoxQuality;
import com.kuronami.revox.core.budget.BudgetManager;
import com.kuronami.revox.core.budget.BudgetManager.LodTier;
import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.raster.QuadVoxelizer;
import com.kuronami.revox.core.sim.ClothSolver;
import com.kuronami.revox.core.sim.SimInput;
import org.junit.jupiter.api.Test;

/**
 * Gentle breeze (wind 0.6) for 200 steps: the ratio of consecutive occupancy triples
 * A->B->A (cells back to their earlier state) must stay below 1.0%.
 */
public class HysteresisCadenceTest {
    private static final double DT = 0.05;
    private static final int STEPS = 200;
    private static final int PATTERN_W = 8;
    private static final int PATTERN_H = 14;

    @Test
    void gentleBreezeAFlipRatioIsBelowOnePercent() {
        ClothSolver cloth = new ClothSolver();
        SimInput in = new SimInput();
        in.rotDeg = 0.0f;
        in.isWall = false;
        in.dt = DT;
        in.setWind(0.0f, 0.0f, 0.6f);
        QuadVoxelizer raster = new QuadVoxelizer();
        List<Set<Long>> snapshots = new ArrayList<>();
        for (int step = 1; step <= STEPS; step++) {
            in.timeSec = step * DT;
            cloth.step(in);
            int[] pattern = pattern();
            VoxelField field = new VoxelField();
            raster.rasterize(cloth, pattern, PATTERN_W, PATTERN_H, field, false, 0.0f);
            assertEquals(0, field.droppedCount(), "raster must not drop cells");
            snapshots.add(occupiedKeys(field));
        }
        Set<Long> union = new HashSet<>();
        for (Set<Long> snap : snapshots) {
            union.addAll(snap);
        }
        assertTrue(union.size() > 0, "cloth raster is empty; test would be vacuous");
        long observations = (long) union.size() * (STEPS - 2);
        long aba = 0;
        for (Long key : union) {
            boolean[] occ = new boolean[STEPS];
            for (int step = 0; step < STEPS; step++) {
                occ[step] = snapshots.get(step).contains(key);
            }
            for (int i = 2; i < STEPS; i++) {
                if (occ[i - 2] == occ[i] && occ[i - 2] != occ[i - 1]) {
                    aba++;
                }
            }
        }
        double ratio = observations == 0 ? 0.0 : (double) aba / observations;
        System.out.println("HysteresisCadenceTest cells=" + union.size() + " aba=" + aba
                + " observations=" + observations + " ratio=" + ratio);
        assertTrue(ratio < 0.01, "A->B->A ratio " + ratio + " must be below 1.0%");
    }

    @Test
    void budgetClassifyLodMatchesQualityBandBoundaries() {
        assertEquals(LodTier.VANILLA_FALLBACK, BudgetManager.classifyLod(0.0, null, true));
        assertEquals(LodTier.VANILLA_FALLBACK, BudgetManager.classifyLod(0.0, ReVoxQuality.OFF, true));

        // HIGH: hd=36, ld=64, cull=112, staticHold=160.
        assertEquals(LodTier.HIGH_DETAIL,
                BudgetManager.classifyLod(36.0 * 36.0, ReVoxQuality.HIGH, false));
        assertEquals(LodTier.LOW_DETAIL,
                BudgetManager.classifyLod(36.0 * 36.0 + 1e-6, ReVoxQuality.HIGH, false));
        assertEquals(LodTier.LOW_DETAIL,
                BudgetManager.classifyLod(64.0 * 64.0, ReVoxQuality.HIGH, false));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(64.0 * 64.0 + 1e-6, ReVoxQuality.HIGH, true));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(112.0 * 112.0, ReVoxQuality.HIGH, true));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(160.0 * 160.0, ReVoxQuality.HIGH, true));
        assertEquals(LodTier.VANILLA_FALLBACK,
                BudgetManager.classifyLod(160.0 * 160.0 + 1e-6, ReVoxQuality.HIGH, true));
        assertEquals(LodTier.VANILLA_FALLBACK,
                BudgetManager.classifyLod(64.0 * 64.0 + 1e-6, ReVoxQuality.HIGH, false));

        // STANDARD: hd=24, ld=48, cull=80, staticHold=128 (zero gap in 48..128m for static-hold).
        assertEquals(LodTier.HIGH_DETAIL,
                BudgetManager.classifyLod(24.0 * 24.0, ReVoxQuality.STANDARD, false));
        assertEquals(LodTier.LOW_DETAIL,
                BudgetManager.classifyLod(24.0 * 24.0 + 1e-6, ReVoxQuality.STANDARD, false));
        assertEquals(LodTier.LOW_DETAIL,
                BudgetManager.classifyLod(48.0 * 48.0, ReVoxQuality.STANDARD, false));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(60.0 * 60.0, ReVoxQuality.STANDARD, true));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(80.0 * 80.0, ReVoxQuality.STANDARD, true));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(128.0 * 128.0, ReVoxQuality.STANDARD, true));
        assertEquals(LodTier.VANILLA_FALLBACK,
                BudgetManager.classifyLod(128.0 * 128.0 + 1e-6, ReVoxQuality.STANDARD, true));
        assertEquals(LodTier.VANILLA_FALLBACK,
                BudgetManager.classifyLod(60.0 * 60.0, ReVoxQuality.STANDARD, false));

        // LOW: hd=16, ld=32, cull=48, staticHold=48 (continuous static hold in 32..48m).
        assertEquals(LodTier.HIGH_DETAIL,
                BudgetManager.classifyLod(16.0 * 16.0, ReVoxQuality.LOW, false));
        assertEquals(LodTier.LOW_DETAIL,
                BudgetManager.classifyLod(16.0 * 16.0 + 1e-6, ReVoxQuality.LOW, false));
        assertEquals(LodTier.LOW_DETAIL,
                BudgetManager.classifyLod(32.0 * 32.0, ReVoxQuality.LOW, false));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(40.0 * 40.0, ReVoxQuality.LOW, true));
        assertEquals(LodTier.STATIC_HOLD,
                BudgetManager.classifyLod(48.0 * 48.0, ReVoxQuality.LOW, true));
        assertEquals(LodTier.VANILLA_FALLBACK,
                BudgetManager.classifyLod(48.0 * 48.0 + 1e-6, ReVoxQuality.LOW, true));

        // Quality tier capacities match the documented budgets.
        assertEquals(0, ReVoxQuality.OFF.maxBanners());
        assertEquals(24, ReVoxQuality.LOW.maxBanners());
        assertEquals(64, ReVoxQuality.STANDARD.maxPendulums());
        assertEquals(64, ReVoxQuality.HIGH.maxRopes());
        assertEquals(32, ReVoxQuality.HIGH.maxCapes());
    }

    @Test
    void budgetCadenceAlternatesTwoGroupsAcrossEvenAndOddTicks() {
        int groupATicks = 0;
        int groupBTicks = 0;
        for (long tick = 0; tick < 200; tick++) {
            boolean simA = BudgetManager.shouldSimulateThisTick(tick, 0, LodTier.HIGH_DETAIL);
            boolean simB = BudgetManager.shouldSimulateThisTick(tick, 1, LodTier.HIGH_DETAIL);
            // Two groups distribute evenly: exactly one group simulates on every tick.
            assertNotEquals(simA, simB, "groups must alternate at tick " + tick);
            if ((tick & 1L) == 0L) {
                assertTrue(simA, "even ticks simulate instanceHash 0");
            } else {
                assertTrue(simB, "odd ticks simulate instanceHash 1");
            }
            if (simA) {
                groupATicks++;
            }
            if (simB) {
                groupBTicks++;
            }
        }
        assertEquals(100, groupATicks, "group A must get half of the ticks");
        assertEquals(100, groupBTicks, "group B must get half of the ticks");

        // Four groups split each tick 50/50 between simulators and skipped instances.
        for (long tick = 0; tick < 16; tick++) {
            int simulators = 0;
            for (int hash = 0; hash < 4; hash++) {
                if (BudgetManager.shouldSimulateThisTick(tick, hash, LodTier.HIGH_DETAIL)) {
                    simulators++;
                }
            }
            assertEquals(2, simulators, "two of four HIGH groups simulate per tick");
        }

        // LOW_DETAIL cadence: every 4th tick per instance.
        int lowTicks = 0;
        for (long tick = 0; tick < 200; tick++) {
            boolean sim = BudgetManager.shouldSimulateThisTick(tick, 3, LodTier.LOW_DETAIL);
            if ((tick + 3) % 4 == 0) {
                assertTrue(sim, "LOW cadence at tick " + tick);
            } else {
                assertFalse(sim, "LOW cadence skips tick " + tick);
            }
            if (sim) {
                lowTicks++;
            }
        }
        assertEquals(50, lowTicks);

        for (long tick = 0; tick < 8; tick++) {
            assertFalse(BudgetManager.shouldSimulateThisTick(tick, 0, LodTier.STATIC_HOLD));
            assertFalse(BudgetManager.shouldSimulateThisTick(tick, 0, LodTier.VANILLA_FALLBACK));
        }
    }

    private static int[] pattern() {
        int[] pattern = new int[PATTERN_W * PATTERN_H];
        for (int y = 0; y < PATTERN_H; y++) {
            for (int x = 0; x < PATTERN_W; x++) {
                pattern[y * PATTERN_W + x] = (x + y) % 2 == 0 ? 0xFF112233 : 0xFF445566;
            }
        }
        return pattern;
    }

    private static Set<Long> occupiedKeys(VoxelField field) {
        Set<Long> keys = new HashSet<>();
        for (int y = 0; y < VoxelField.SIZE; y++) {
            for (int z = 0; z < VoxelField.SIZE; z++) {
                for (int x = 0; x < VoxelField.SIZE; x++) {
                    if (field.get(x, y, z) != 0) {
                        long wx = (field.originVx + x) + 1024L;
                        long wy = (field.originVy + y) + 1024L;
                        long wz = (field.originVz + z) + 1024L;
                        keys.add((wx << 24) | (wy << 12) | wz);
                    }
                }
            }
        }
        return keys;
    }
}
