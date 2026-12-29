package com.kuronami.revox.core.grid;

/**
 * Reusable {@link VoxelField} pool. Steady-state simulation acquires and releases fields without
 * allocating new instances.
 */
public final class VoxelFieldPool {
    private final VoxelField[] free;
    private int size;

    public VoxelFieldPool(int maxPooled) {
        this.free = new VoxelField[Math.max(1, maxPooled)];
    }

    public VoxelField acquire() {
        if (size > 0) {
            VoxelField f = free[--size];
            free[size] = null;
            return f;
        }
        return new VoxelField();
    }

    public VoxelField acquire(int originVx, int originVy, int originVz) {
        VoxelField f = acquire();
        f.reset(originVx, originVy, originVz);
        return f;
    }

    public void release(VoxelField field) {
        if (field == null || size >= free.length) {
            return;
        }
        for (int i = 0; i < size; i++) {
            if (free[i] == field) {
                return;
            }
        }
        free[size++] = field;
    }

    public int pooledCount() {
        return size;
    }

    public void clear() {
        for (int i = 0; i < size; i++) {
            free[i] = null;
        }
        size = 0;
    }
}
