package com.kuronami.revox.api;

/**
 * Read-only view of a baked voxel mesh.
 *
 * <p>Layout: each quad has 4 vertices, each vertex is 3 floats (x, y, z) in {@link #positions()}
 * (12 floats per quad), one packed color in {@link #colors()} (bit 24 = emissive, low 24 bits =
 * 0xRRGGBB, bit 31 = occupied marker) and one face direction in {@link #faceDirs()}
 * (0:+X, 1:-X, 2:+Y, 3:-Y, 4:+Z, 5:-Z).</p>
 */
public interface VoxelMeshView {
    int quadCount();

    float[] positions();

    int[] colors();

    byte[] faceDirs();

    float minX();

    float minY();

    float minZ();

    float maxX();

    float maxY();

    float maxZ();
}
