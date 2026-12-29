package com.kuronami.revox.core.grid;

import java.util.Arrays;

/**
 * Dynamic-origin 36x36x36 voxel field.
 *
 * <p>Clearing is O(1) through a generation stamp: {@link #reset(int, int, int)} bumps {@code gen}
 * and only an overflow clears the stamp array. Occupied bounds ({@code activeMin*} /
 * {@code activeMax*}) and a compact occupied-index list are tracked so the mesher only visits
 * occupied voxels instead of scanning empty 3D AABB volume.</p>
 */
public final class VoxelField {
    public static final int SIZE = 36;
    public static final int VOLUME = SIZE * SIZE * SIZE; // 46656

    public final int[] cells = new int[VOLUME];
    public final int[] stamp = new int[VOLUME];
    private final int[] listedStamp = new int[VOLUME];
    /** Compact list of active flat indices (may contain cleared=0 entries; mesher skips cells[idx]==0). */
    public final int[] occupiedIndices = new int[VOLUME];
    /** Parallel packed local coordinates (y << 12) | (z << 6) | x to avoid integer divides in mesher. */
    public final int[] occupiedCoords = new int[VOLUME];
    public int occupiedCount;
    public int gen = 1;

    /** Voxel coordinate of local index (0,0,0) in block-relative 1/16 voxel units. */
    public int originVx;
    public int originVy;
    public int originVz;

    public int activeMinX;
    public int activeMinY;
    public int activeMinZ;
    public int activeMaxX;
    public int activeMaxY;
    public int activeMaxZ;

    private int dropped;

    public VoxelField() {
        reset(0, 0, 0);
    }

    public static int index(int x, int y, int z) {
        return (y * SIZE + z) * SIZE + x;
    }

    /** O(1) clear except on generation counter overflow. */
    public void reset(int originVx, int originVy, int originVz) {
        if (gen == Integer.MAX_VALUE) {
            Arrays.fill(stamp, 0);
            Arrays.fill(listedStamp, 0);
            gen = 1;
        } else {
            gen++;
        }
        this.originVx = originVx;
        this.originVy = originVy;
        this.originVz = originVz;
        this.activeMinX = SIZE;
        this.activeMinY = SIZE;
        this.activeMinZ = SIZE;
        this.activeMaxX = -1;
        this.activeMaxY = -1;
        this.activeMaxZ = -1;
        this.occupiedCount = 0;
        this.dropped = 0;
    }

    public int droppedCount() {
        return dropped;
    }

    public boolean isEmpty() {
        return occupiedCount == 0 || activeMaxX < activeMinX;
    }

    public void clearDropped() {
        dropped = 0;
    }

    public static boolean inBounds(int x, int y, int z) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE && z >= 0 && z < SIZE;
    }

    /** Set a cell in local coordinates. Out-of-bounds writes are dropped and counted. */
    public void set(int x, int y, int z, int packedColor) {
        if ((x | y | z) < 0 || x >= SIZE || y >= SIZE || z >= SIZE) {
            dropped++;
            return;
        }
        int idx = (y * SIZE + z) * SIZE + x;
        stamp[idx] = gen;
        cells[idx] = packedColor;
        if (packedColor != 0) {
            if (listedStamp[idx] != gen) {
                listedStamp[idx] = gen;
                int cIdx = occupiedCount++;
                occupiedIndices[cIdx] = idx;
                occupiedCoords[cIdx] = (y << 12) | (z << 6) | x;
            }
            if (x < activeMinX) activeMinX = x;
            if (x > activeMaxX) activeMaxX = x;
            if (y < activeMinY) activeMinY = y;
            if (y > activeMaxY) activeMaxY = y;
            if (z < activeMinZ) activeMinZ = z;
            if (z > activeMaxZ) activeMaxZ = z;
        }
    }

    /** Get a cell in local coordinates (0 when empty or stale). */
    public int get(int x, int y, int z) {
        if ((x | y | z) < 0 || x >= SIZE || y >= SIZE || z >= SIZE) {
            return 0;
        }
        int idx = (y * SIZE + z) * SIZE + x;
        return stamp[idx] == gen ? cells[idx] : 0;
    }

    /** Set a cell using block-relative voxel coordinates (1/16 block units). */
    public void setWorldVoxel(int vx, int vy, int vz, int packedColor) {
        int lx = vx - originVx;
        int ly = vy - originVy;
        int lz = vz - originVz;
        if ((lx | ly | lz) < 0 || lx >= SIZE || ly >= SIZE || lz >= SIZE) {
            dropped++;
            return;
        }
        int idx = (ly * SIZE + lz) * SIZE + lx;
        stamp[idx] = gen;
        cells[idx] = packedColor;
        if (packedColor != 0) {
            if (listedStamp[idx] != gen) {
                listedStamp[idx] = gen;
                int cIdx = occupiedCount++;
                occupiedIndices[cIdx] = idx;
                occupiedCoords[cIdx] = (ly << 12) | (lz << 6) | lx;
            }
            if (lx < activeMinX) activeMinX = lx;
            if (lx > activeMaxX) activeMaxX = lx;
            if (ly < activeMinY) activeMinY = ly;
            if (ly > activeMaxY) activeMaxY = ly;
            if (lz < activeMinZ) activeMinZ = lz;
            if (lz > activeMaxZ) activeMaxZ = lz;
        }
    }

    public int getWorldVoxel(int vx, int vy, int vz) {
        int lx = vx - originVx;
        int ly = vy - originVy;
        int lz = vz - originVz;
        if ((lx | ly | lz) < 0 || lx >= SIZE || ly >= SIZE || lz >= SIZE) {
            return 0;
        }
        int idx = (ly * SIZE + lz) * SIZE + lx;
        return stamp[idx] == gen ? cells[idx] : 0;
    }
}
