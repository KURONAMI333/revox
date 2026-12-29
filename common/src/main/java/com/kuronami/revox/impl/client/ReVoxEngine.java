package com.kuronami.revox.impl.client;

import com.kuronami.revox.api.ReVoxQuality;
import com.kuronami.revox.api.WindFieldAccess;
import com.kuronami.revox.core.grid.VoxelFieldPool;
import com.kuronami.revox.core.sim.WindField;

/**
 * Shared client-side engine singletons and configuration accessors.
 */
public final class ReVoxEngine {

    private static final int POOL_CAPACITY = 16;
    private static final WindField SHARED_WIND = new WindField();
    private static final VoxelFieldPool VOXEL_FIELD_POOL = new VoxelFieldPool(POOL_CAPACITY);

    private ReVoxEngine() {
    }

    /**
     * Returns the shared wind field view for simulation consumers.
     */
    public static WindFieldAccess windField() {
        return SHARED_WIND;
    }

    /**
     * Returns the concrete shared wind field instance.
     */
    public static WindField sharedWind() {
        return SHARED_WIND;
    }

    /**
     * Returns the shared voxel field pool (capacity 16).
     */
    public static VoxelFieldPool voxelFieldPool() {
        return VOXEL_FIELD_POOL;
    }

    public static ReVoxQuality qualityPreset() {
        return ReVoxConfigState.qualityPreset();
    }

    public static int simHz() {
        return ReVoxConfigState.simHz();
    }

    public static float windStrength() {
        return ReVoxConfigState.windStrength();
    }

    public static boolean playerPush() {
        return ReVoxConfigState.playerPush();
    }

    public static int vanillaShadeMode() {
        return ReVoxConfigState.vanillaShadeMode();
    }
}
