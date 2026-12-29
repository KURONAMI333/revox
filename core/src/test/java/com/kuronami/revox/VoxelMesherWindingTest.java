package com.kuronami.revox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kuronami.revox.core.grid.VoxelColor;
import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.mesh.BakedVoxelMesh;
import com.kuronami.revox.core.mesh.VoxelMesher;
import com.kuronami.revox.core.raster.QuadVoxelizer;
import com.kuronami.revox.core.sim.ClothSolver;
import com.kuronami.revox.core.sim.SimInput;
import org.junit.jupiter.api.Test;

/**
 * Strict CCW outward winding for all six face directions, internal-face culling and shadow
 * silhouette greedy merging (>= 65% quad reduction on a patterned banner).
 */
public class VoxelMesherWindingTest {
    private static final int COLOR = VoxelColor.pack(200, 120, 90, false);
    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};
    private static final float VOXEL = 1.0f / 16.0f;
    private static final int SHADOW_COLOR = VoxelColor.FLAG_OCCUPIED | 0x00FFFFFF;

    @Test
    void singleVoxelEmitsSixOutwardQuads() {
        VoxelField field = fieldWith(0, 0, 0);
        field.set(4, 5, 6, COLOR);
        BakedVoxelMesh mesh = new BakedVoxelMesh();
        new VoxelMesher().mesh(field, mesh);

        assertEquals(6, mesh.quadCount(), "single voxel must emit exactly 6 quads");
        assertStrictCcwWinding(mesh);
        assertFacesMatchSolidSurface(field, mesh);
        int[] perDir = countPerDirection(mesh);
        for (int d = 0; d < 6; d++) {
            assertEquals(1, perDir[d], "direction " + d + " should have 1 quad");
        }

        BakedVoxelMesh shadow = new BakedVoxelMesh();
        new VoxelMesher().meshShadowSilhouette(field, shadow);
        assertEquals(6, shadow.quadCount(), "single voxel shadow must emit exactly 6 quads");
        assertStrictCcwWinding(shadow);
        int[] colors = shadow.colors();
        for (int q = 0; q < shadow.quadCount(); q++) {
            assertEquals(SHADOW_COLOR, colors[q], "shadow quads must use the single silhouette color");
        }
    }

    @Test
    void twoByTwoByTwoMergesIntoSixOuterQuads() {
        VoxelField field = fieldWith(0, 0, 0);
        for (int x = 2; x < 4; x++) {
            for (int y = 2; y < 4; y++) {
                for (int z = 2; z < 4; z++) {
                    field.set(x, y, z, COLOR);
                }
            }
        }
        BakedVoxelMesh mesh = new BakedVoxelMesh();
        new VoxelMesher().mesh(field, mesh);

        assertEquals(6, mesh.quadCount(), "2x2x2 block must greedily merge into 6 quads");
        assertStrictCcwWinding(mesh);
        assertFacesMatchSolidSurface(field, mesh);
        int[] perDir = countPerDirection(mesh);
        for (int d = 0; d < 6; d++) {
            assertEquals(1, perDir[d], "direction " + d + " should merge into 1 quad");
        }
    }

    @Test
    void staircaseSurfacesHaveStrictOutwardWindingAndNoInternalFaces() {
        VoxelField field = fieldWith(1, 1, 1);
        for (int i = 0; i < 4; i++) {
            for (int y = 0; y <= i; y++) {
                field.set(2 + i, 2 + y, 2 + i, COLOR);
            }
        }
        BakedVoxelMesh mesh = new BakedVoxelMesh();
        new VoxelMesher().mesh(field, mesh);

        assertTrue(mesh.quadCount() >= 6, "staircase must produce quads");
        assertStrictCcwWinding(mesh);
        assertFacesMatchSolidSurface(field, mesh);
        assertTrue(mesh.quadCount() < 4 * 3 * 6, "internal faces must be culled and merged");
    }

    @Test
    void shadowSilhouetteOnCheckerboardBlockHasStrictWindingAndMergesFaces() {
        VoxelField field = fieldWith(0, 0, 0);
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                for (int z = 0; z < 3; z++) {
                    int color = ((x + y + z) & 1) == 0
                            ? VoxelColor.pack(200, 60, 50, false)
                            : VoxelColor.pack(240, 230, 200, false);
                    field.set(x, y, z, color);
                }
            }
        }
        BakedVoxelMesh normal = new BakedVoxelMesh();
        BakedVoxelMesh shadow = new BakedVoxelMesh();
        VoxelMesher mesher = new VoxelMesher();
        mesher.mesh(field, normal);
        mesher.meshShadowSilhouette(field, shadow);
        assertStrictCcwWinding(shadow);
        assertFacesMatchSolidSurface(field, shadow);

        int[] shadowPerDir = countPerDirection(shadow);
        for (int d = 0; d < 6; d++) {
            assertEquals(1, shadowPerDir[d], "checkerboard box side " + d + " must merge into 1 quad");
        }
        assertEquals(6, shadow.quadCount(), "8x8x3 box shadow should be 6 quads");
        assertTrue(shadow.quadCount() < normal.quadCount(),
                "shadow mesh must merge more than the patterned mesh");
    }

    @Test
    void patternedBannerShadowSilhouetteReducesQuadsByAtLeastSixtyFivePercent() {
        ClothSolver cloth = new ClothSolver();
        SimInput in = new SimInput();
        in.rotDeg = 0.0f;
        in.isWall = false;
        in.dt = 0.05;
        // Typical clear-weather breeze blowing away from the standing pole (+Z) across a 14x27 patterned banner.
        in.setWind(0.0f, 0.0f, 1.1f);
        for (int step = 1; step <= 30; step++) {
            in.timeSec = step * 0.05;
            cloth.step(in);
        }
        int pw = 14;
        int ph = 27;
        int[] pattern = new int[pw * ph];
        for (int y = 0; y < ph; y++) {
            for (int x = 0; x < pw; x++) {
                boolean border = x == 0 || x == pw - 1 || y == 0 || y == ph - 1;
                boolean emblem = Math.abs(x - pw / 2) <= 2 && Math.abs(y - ph / 2) <= 3;
                if (border) {
                    pattern[y * pw + x] = 0xFFE5C158;
                } else if (emblem) {
                    pattern[y * pw + x] = 0xFFF2EFE6;
                } else {
                    pattern[y * pw + x] = ((x + y) & 1) == 0 ? 0xFFB02E26 : 0xFF3C44AA;
                }
            }
        }
        VoxelField field = new VoxelField();
        new QuadVoxelizer().rasterize(cloth, pattern, pw, ph, field, false, 0.0f);

        VoxelMesher mesher = new VoxelMesher();
        BakedVoxelMesh normal = new BakedVoxelMesh(1024);
        BakedVoxelMesh shadow = new BakedVoxelMesh(1024);
        mesher.meshWithShadow(field, normal, shadow);

        assertTrue(normal.quadCount() > 50, "patterned banner must produce a meaningful mesh");
        assertStrictCcwWinding(normal);
        assertStrictCcwWinding(shadow);
        assertFacesMatchSolidSurface(field, shadow);
        double reduction = 1.0 - (shadow.quadCount() / (double) normal.quadCount());
        System.out.println("VoxelMesherWindingTest banner normalQuads=" + normal.quadCount()
                + " shadowQuads=" + shadow.quadCount()
                + " reduction=" + String.format("%.3f", reduction));
        assertTrue(reduction >= 0.65, "shadow quad reduction " + reduction + " must be >= 65%");
    }

    private static VoxelField fieldWith(int ox, int oy, int oz) {
        VoxelField field = new VoxelField();
        field.reset(ox, oy, oz);
        return field;
    }

    private static int[] countPerDirection(BakedVoxelMesh mesh) {
        int[] counts = new int[6];
        byte[] dirs = mesh.faceDirs();
        for (int q = 0; q < mesh.quadCount(); q++) {
            counts[dirs[q] & 0xFF]++;
        }
        return counts;
    }

    /** Both triangles of every quad must have a strictly positive outward normal component. */
    private static void assertStrictCcwWinding(BakedVoxelMesh mesh) {
        float[] p = mesh.positions();
        byte[] dirs = mesh.faceDirs();
        for (int q = 0; q < mesh.quadCount(); q++) {
            int d = dirs[q] & 0xFF;
            float ox = DX[d];
            float oy = DY[d];
            float oz = DZ[d];
            int b = q * 12;
            double dot0 = triDot(p, b, b + 3, b + 6, ox, oy, oz);
            double dot1 = triDot(p, b, b + 6, b + 9, ox, oy, oz);
            assertTrue(dot0 > 1e-9, "quad " + q + " dir " + d + " triangle 0 not CCW: " + dot0);
            assertTrue(dot1 > 1e-9, "quad " + q + " dir " + d + " triangle 1 not CCW: " + dot1);
        }
    }

    private static double triDot(float[] p, int i0, int i1, int i2,
                                 float ox, float oy, float oz) {
        float ax = p[i1] - p[i0];
        float ay = p[i1 + 1] - p[i0 + 1];
        float az = p[i1 + 2] - p[i0 + 2];
        float bx = p[i2] - p[i0];
        float by = p[i2 + 1] - p[i0 + 1];
        float bz = p[i2 + 2] - p[i0 + 2];
        float cx = ay * bz - az * by;
        float cy = az * bx - ax * bz;
        float cz = ax * by - ay * bx;
        return cx * ox + cy * oy + cz * oz;
    }

    /**
     * Every emitted quad must sit on a boundary between a solid cell and an empty cell: the point
     * just inside the face is solid and the point just outside is empty (proves internal culling).
     */
    private static void assertFacesMatchSolidSurface(VoxelField field, BakedVoxelMesh mesh) {
        float[] p = mesh.positions();
        byte[] dirs = mesh.faceDirs();
        for (int q = 0; q < mesh.quadCount(); q++) {
            int d = dirs[q] & 0xFF;
            int b = q * 12;
            float cx = (p[b] + p[b + 3] + p[b + 6] + p[b + 9]) * 0.25f;
            float cy = (p[b + 1] + p[b + 4] + p[b + 7] + p[b + 10]) * 0.25f;
            float cz = (p[b + 2] + p[b + 5] + p[b + 8] + p[b + 11]) * 0.25f;
            float eps = 0.25f * VOXEL;
            int inX = (int) Math.floor((cx - DX[d] * eps) * 16.0f) - field.originVx;
            int inY = (int) Math.floor((cy - DY[d] * eps) * 16.0f) - field.originVy;
            int inZ = (int) Math.floor((cz - DZ[d] * eps) * 16.0f) - field.originVz;
            int outX = (int) Math.floor((cx + DX[d] * eps) * 16.0f) - field.originVx;
            int outY = (int) Math.floor((cy + DY[d] * eps) * 16.0f) - field.originVy;
            int outZ = (int) Math.floor((cz + DZ[d] * eps) * 16.0f) - field.originVz;
            assertNotEquals(0, field.get(inX, inY, inZ),
                    "quad " + q + " dir " + d + " inside neighbour must be solid");
            assertEquals(0, field.get(outX, outY, outZ),
                    "quad " + q + " dir " + d + " outside neighbour must be empty");
        }
    }
}
