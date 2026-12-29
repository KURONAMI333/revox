package com.kuronami.revox.core.mesh;

import com.kuronami.revox.api.VoxelMeshView;

import java.util.Arrays;

/**
 * Reusable primitive-buffer mesh: 12 floats per quad, one packed color and one face direction per
 * quad. {@link #clear()} keeps the backing arrays so steady-state simulation does not allocate.
 */
public final class BakedVoxelMesh implements VoxelMeshView {
    private float[] quadPos;
    private int[] quadRgb;
    private byte[] quadDir;
    private int quadCount;

    private float minX;
    private float minY;
    private float minZ;
    private float maxX;
    private float maxY;
    private float maxZ;

    public BakedVoxelMesh() {
        this(256);
    }

    public BakedVoxelMesh(int initialQuads) {
        int cap = Math.max(1, initialQuads);
        this.quadPos = new float[cap * 12];
        this.quadRgb = new int[cap];
        this.quadDir = new byte[cap];
        resetBounds();
    }

    private void resetBounds() {
        minX = Float.POSITIVE_INFINITY;
        minY = Float.POSITIVE_INFINITY;
        minZ = Float.POSITIVE_INFINITY;
        maxX = Float.NEGATIVE_INFINITY;
        maxY = Float.NEGATIVE_INFINITY;
        maxZ = Float.NEGATIVE_INFINITY;
    }

    public void clear() {
        quadCount = 0;
        resetBounds();
    }

    public void ensureCapacity(int quads) {
        if (quads <= quadRgb.length) {
            return;
        }
        int newCap = Math.max(quads, quadRgb.length * 2);
        quadPos = Arrays.copyOf(quadPos, newCap * 12);
        quadRgb = Arrays.copyOf(quadRgb, newCap);
        quadDir = Arrays.copyOf(quadDir, newCap);
    }

    public void setBounds(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    /** Fast quad append when caller sets overall bounds once via {@link #setBounds}. */
    public void addQuadFast(float x0, float y0, float z0,
                            float x1, float y1, float z1,
                            float x2, float y2, float z2,
                            float x3, float y3, float z3,
                            int color, byte dir) {
        if (quadCount >= quadRgb.length) {
            ensureCapacity(quadCount + 1);
        }
        int p = quadCount * 12;
        float[] q = quadPos;
        q[p] = x0;
        q[p + 1] = y0;
        q[p + 2] = z0;
        q[p + 3] = x1;
        q[p + 4] = y1;
        q[p + 5] = z1;
        q[p + 6] = x2;
        q[p + 7] = y2;
        q[p + 8] = z2;
        q[p + 9] = x3;
        q[p + 10] = y3;
        q[p + 11] = z3;
        quadRgb[quadCount] = color;
        quadDir[quadCount] = dir;
        quadCount++;
    }

    public void addQuad(float x0, float y0, float z0,
                        float x1, float y1, float z1,
                        float x2, float y2, float z2,
                        float x3, float y3, float z3,
                        int color, byte dir) {
        if (quadCount >= quadRgb.length) {
            ensureCapacity(quadCount + 1);
        }
        int p = quadCount * 12;
        float[] q = quadPos;
        q[p] = x0;
        q[p + 1] = y0;
        q[p + 2] = z0;
        q[p + 3] = x1;
        q[p + 4] = y1;
        q[p + 5] = z1;
        q[p + 6] = x2;
        q[p + 7] = y2;
        q[p + 8] = z2;
        q[p + 9] = x3;
        q[p + 10] = y3;
        q[p + 11] = z3;
        quadRgb[quadCount] = color;
        quadDir[quadCount] = dir;
        if (quadCount == 0) {
            minX = maxX = x0;
            minY = maxY = y0;
            minZ = maxZ = z0;
        }
        if (x0 < minX) minX = x0;
        if (x0 > maxX) maxX = x0;
        if (x1 < minX) minX = x1;
        if (x1 > maxX) maxX = x1;
        if (x2 < minX) minX = x2;
        if (x2 > maxX) maxX = x2;
        if (x3 < minX) minX = x3;
        if (x3 > maxX) maxX = x3;
        if (y0 < minY) minY = y0;
        if (y0 > maxY) maxY = y0;
        if (y1 < minY) minY = y1;
        if (y1 > maxY) maxY = y1;
        if (y2 < minY) minY = y2;
        if (y2 > maxY) maxY = y2;
        if (y3 < minY) minY = y3;
        if (y3 > maxY) maxY = y3;
        if (z0 < minZ) minZ = z0;
        if (z0 > maxZ) maxZ = z0;
        if (z1 < minZ) minZ = z1;
        if (z1 > maxZ) maxZ = z1;
        if (z2 < minZ) minZ = z2;
        if (z2 > maxZ) maxZ = z2;
        if (z3 < minZ) minZ = z3;
        if (z3 > maxZ) maxZ = z3;
        quadCount++;
    }

    @Override
    public int quadCount() {
        return quadCount;
    }

    @Override
    public float[] positions() {
        return quadPos;
    }

    @Override
    public int[] colors() {
        return quadRgb;
    }

    @Override
    public byte[] faceDirs() {
        return quadDir;
    }

    @Override
    public float minX() {
        return quadCount == 0 ? 0.0f : minX;
    }

    @Override
    public float minY() {
        return quadCount == 0 ? 0.0f : minY;
    }

    @Override
    public float minZ() {
        return quadCount == 0 ? 0.0f : minZ;
    }

    @Override
    public float maxX() {
        return quadCount == 0 ? 0.0f : maxX;
    }

    @Override
    public float maxY() {
        return quadCount == 0 ? 0.0f : maxY;
    }

    @Override
    public float maxZ() {
        return quadCount == 0 ? 0.0f : maxZ;
    }
}
