package com.kuronami.revox.impl.fabric;

import com.kuronami.revox.api.ReVoxQuality;
import com.kuronami.revox.impl.client.ReVoxConfigState;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Fabric (FCAP v2) client configuration specification for ReVox (MC 1.20.1).
 */
public final class ReVoxFabricConfig {

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.EnumValue<ReVoxQuality> QUALITY_PRESET;
    public static final ForgeConfigSpec.IntValue SIM_HZ;
    public static final ForgeConfigSpec.DoubleValue WIND_STRENGTH;
    public static final ForgeConfigSpec.BooleanValue PLAYER_PUSH;
    public static final ForgeConfigSpec.IntValue VANILLA_SHADE_MODE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        QUALITY_PRESET = builder
            .comment("Voxel physics quality preset (OFF, LOW, STANDARD, HIGH).")
            .translation("revox.configuration.qualityPreset")
            .defineEnum("qualityPreset", ReVoxQuality.STANDARD);

        SIM_HZ = builder
            .comment("Simulation tick rate in Hz (12-60).")
            .translation("revox.configuration.simHz")
            .defineInRange("simHz", 20, 12, 60);

        WIND_STRENGTH = builder
            .comment("Global wind force multiplier (0.0-2.5).")
            .translation("revox.configuration.windStrength")
            .defineInRange("windStrength", 1.0, 0.0, 2.5);

        PLAYER_PUSH = builder
            .comment("Enable player movement pushing nearby voxel strands.")
            .translation("revox.configuration.playerPush")
            .define("playerPush", true);

        VANILLA_SHADE_MODE = builder
            .comment("Vanilla directional face shading when shaders are inactive (0 = off, 1 = on).")
            .translation("revox.configuration.vanillaShadeMode")
            .defineInRange("vanillaShadeMode", 1, 0, 1);

        SPEC = builder.build();
    }

    private ReVoxFabricConfig() {
    }

    /**
     * Pushes current config values into {@link ReVoxConfigState}.
     */
    public static void syncToState() {
        if (!SPEC.isLoaded()) {
            return;
        }
        ReVoxConfigState.setQualityPreset(QUALITY_PRESET.get());
        ReVoxConfigState.setSimHz(SIM_HZ.get());
        ReVoxConfigState.setWindStrength(WIND_STRENGTH.get().floatValue());
        ReVoxConfigState.setPlayerPush(PLAYER_PUSH.get());
        ReVoxConfigState.setVanillaShadeMode(VANILLA_SHADE_MODE.get());
    }
}
