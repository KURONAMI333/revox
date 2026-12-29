package com.kuronami.revox.api;

/**
 * Quality tiers for ReVox simulation budgets. Distances are in blocks (squared at comparison time).
 */
public enum ReVoxQuality {
    OFF(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0),
    LOW(24, 24, 16, 8, 16.0, 32.0, 48.0, 48.0),
    STANDARD(64, 64, 32, 16, 24.0, 48.0, 80.0, 128.0),
    HIGH(128, 128, 64, 32, 36.0, 64.0, 112.0, 160.0);

    private final int maxBanners;
    private final int maxPendulums;
    private final int maxRopes;
    private final int maxCapes;
    private final double highDetailDist;
    private final double lowDetailDist;
    private final double cullDist;
    private final double staticHoldDist;

    ReVoxQuality(int maxBanners, int maxPendulums, int maxRopes, int maxCapes,
                 double highDetailDist, double lowDetailDist, double cullDist, double staticHoldDist) {
        this.maxBanners = maxBanners;
        this.maxPendulums = maxPendulums;
        this.maxRopes = maxRopes;
        this.maxCapes = maxCapes;
        this.highDetailDist = highDetailDist;
        this.lowDetailDist = lowDetailDist;
        this.cullDist = cullDist;
        this.staticHoldDist = staticHoldDist;
    }

    public int maxBanners() {
        return maxBanners;
    }

    public int maxPendulums() {
        return maxPendulums;
    }

    public int maxRopes() {
        return maxRopes;
    }

    public int maxCapes() {
        return maxCapes;
    }

    public double highDetailDist() {
        return highDetailDist;
    }

    public double lowDetailDist() {
        return lowDetailDist;
    }

    public double cullDist() {
        return cullDist;
    }

    public double staticHoldDist() {
        return staticHoldDist;
    }
}
