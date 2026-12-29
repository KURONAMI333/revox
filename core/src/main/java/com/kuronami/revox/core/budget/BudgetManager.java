package com.kuronami.revox.core.budget;

import com.kuronami.revox.api.ReVoxQuality;

/**
 * Per-distance LOD classification and simulation cadence scheduling.
 */
public final class BudgetManager {
    public enum LodTier {
        HIGH_DETAIL,
        LOW_DETAIL,
        STATIC_HOLD,
        VANILLA_FALLBACK
    }

    private BudgetManager() {
    }

    public static LodTier classifyLod(double distSq, ReVoxQuality quality, boolean supportsStaticHold) {
        if (quality == null || quality == ReVoxQuality.OFF) {
            return LodTier.VANILLA_FALLBACK;
        }
        double hd = quality.highDetailDist();
        double ld = quality.lowDetailDist();
        double cull = quality.cullDist();
        double hold = quality.staticHoldDist();
        if (distSq <= hd * hd) {
            return LodTier.HIGH_DETAIL;
        }
        if (distSq <= ld * ld) {
            return LodTier.LOW_DETAIL;
        }
        if (supportsStaticHold) {
            return distSq <= hold * hold ? LodTier.STATIC_HOLD : LodTier.VANILLA_FALLBACK;
        }
        return LodTier.VANILLA_FALLBACK;
    }

    public static boolean shouldSimulateThisTick(long simTick, int instanceHash, LodTier tier) {
        if (tier == LodTier.HIGH_DETAIL) {
            return ((simTick + instanceHash) & 1L) == 0L;
        }
        if (tier == LodTier.LOW_DETAIL) {
            return ((simTick + instanceHash) & 3L) == 0L;
        }
        return false;
    }
}
