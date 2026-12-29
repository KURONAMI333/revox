package com.kuronami.revox.impl.client;

import com.kuronami.revox.api.ReVoxQuality;

/**
 * Thread-safe volatile runtime configuration state for the ReVox client adapter.
 */
public final class ReVoxConfigState {

    private static volatile ReVoxQuality qualityPreset = ReVoxQuality.STANDARD;
    private static volatile int simHz = 20;
    private static volatile float windStrength = 1.0f;
    private static volatile boolean playerPush = true;
    private static volatile int vanillaShadeMode = 1;

    private ReVoxConfigState() {
    }

    public static ReVoxQuality qualityPreset() {
        return qualityPreset;
    }

    public static ReVoxQuality getQualityPreset() {
        return qualityPreset;
    }

    public static void setQualityPreset(ReVoxQuality value) {
        qualityPreset = value != null ? value : ReVoxQuality.STANDARD;
    }

    public static int simHz() {
        return simHz;
    }

    public static int getSimHz() {
        return simHz;
    }

    public static void setSimHz(int value) {
        simHz = Math.max(12, Math.min(60, value));
    }

    public static float windStrength() {
        return windStrength;
    }

    public static float getWindStrength() {
        return windStrength;
    }

    public static void setWindStrength(float value) {
        float clamped = Math.max(0.0f, Math.min(2.5f, value));
        windStrength = clamped;
        ReVoxEngine.sharedWind().windScale = clamped;
    }

    public static boolean playerPush() {
        return playerPush;
    }

    public static boolean isPlayerPush() {
        return playerPush;
    }

    public static void setPlayerPush(boolean value) {
        playerPush = value;
    }

    public static int vanillaShadeMode() {
        return vanillaShadeMode;
    }

    public static int getVanillaShadeMode() {
        return vanillaShadeMode;
    }

    public static void setVanillaShadeMode(int value) {
        vanillaShadeMode = Math.max(0, Math.min(1, value));
    }
}
