package com.kuronami.revox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kuronami.revox.core.grid.VoxelColor;
import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.raster.BoxVoxelizer;
import com.kuronami.revox.core.raster.LineVoxelizer;
import com.kuronami.revox.core.sim.RopeSolver;
import java.util.ArrayDeque;
import org.junit.jupiter.api.Test;

/**
 * Verifies 6-connected continuity of {@link LineVoxelizer} (for leashes and fishing lines),
 * endpoint/sag/jump behavior of {@link RopeSolver}, and hole-free emissive-core rasterization of
 * rotated lanterns via {@link BoxVoxelizer}.
 */
public class LineAndBoxVoxelizerTest {
    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    @Test
    void ropeSolverPinsEndpointsSagsAndSnapsOnJump() {
        RopeSolver rope = new RopeSolver(16);
        for (int step = 1; step <= 40; step++) {
            rope.step(0.0, 1.0, 0.0, 1.5, 1.0, 0.8, 3.0f, 0.0f, 1.0f, step * 0.05, 0.05, 1.15);
        }
        double[] pos = rope.positions();
        int last = (rope.nodeCount() - 1) * 3;
        assertEquals(0.0, pos[0], 1e-9);
        assertEquals(1.0, pos[1], 1e-9);
        assertEquals(0.0, pos[2], 1e-9);
        assertEquals(1.5, pos[last], 1e-9);
        assertEquals(1.0, pos[last + 1], 1e-9);
        assertEquals(0.8, pos[last + 2], 1e-9);
        // Interior sag under gravity.
        int mid = (rope.nodeCount() / 2) * 3;
        assertTrue(pos[mid + 1] < 0.98, "mid rope should sag below endpoints: y=" + pos[mid + 1]);

        // Large endpoint jump snaps immediately without lag.
        rope.step(10.0, 5.0, -4.0, 11.2, 5.0, -3.5, 0.0f, 0.0f, 0.0f, 2.05, 0.05, 1.1);
        double[] snapped = rope.stablePositions();
        assertEquals(10.0, snapped[0], 1e-9);
        assertEquals(11.2, snapped[last], 1e-9);
        assertTrue(Math.abs(snapped[mid] - 10.6) < 0.25, "mid node must snap immediately on jump");
    }

    @Test
    void lineVoxelizerIsStrictlySixConnectedFromStartToEnd() {
        RopeSolver rope = new RopeSolver(16);
        for (int step = 1; step <= 30; step++) {
            rope.step(0.1, 1.2, 0.1, 1.4, 0.6, 1.1, 2.5f, 0.0f, -1.5f, step * 0.05, 0.05, 1.15);
        }
        int[] leashColors = {0x80664D, 0x594736};
        VoxelField field = new VoxelField();
        LineVoxelizer line = new LineVoxelizer();
        line.rasterizePolyline(field, rope.stablePositions(), rope.nodeCount(), leashColors, 2);

        assertEquals(0, field.droppedCount(), "line raster must not drop cells");
        assertTrue(field.occupiedCount >= 20, "expected continuous voxel line, got " + field.occupiedCount);

        double[] pts = rope.stablePositions();
        int sx = (int) Math.floor(pts[0] * 16.0);
        int sy = (int) Math.floor(pts[1] * 16.0);
        int sz = (int) Math.floor(pts[2] * 16.0);
        int last = (rope.nodeCount() - 1) * 3;
        int ex = (int) Math.floor(pts[last] * 16.0);
        int ey = (int) Math.floor(pts[last + 1] * 16.0);
        int ez = (int) Math.floor(pts[last + 2] * 16.0);

        assertTrue(field.getWorldVoxel(sx, sy, sz) != 0, "start voxel must be occupied");
        assertTrue(field.getWorldVoxel(ex, ey, ez) != 0, "end voxel must be occupied");
        assertTrue(isReachableSixConnected(field, sx, sy, sz, ex, ey, ez),
                "start and end must be connected by 6-connected occupied path");
        assertTrue(isSingleSixConnectedComponent(field), "all occupied line voxels must form 1 component");
    }

    @Test
    void unboundedMeshPolylineHandlesLongChainsAnd48BlockLeashesWithoutTruncation() {
        LineVoxelizer line = new LineVoxelizer();
        int[] leashColors = {0x80664D, 0x594736};

        // 8.5-block vertical hanging chain (137 voxels > 36^3 limit)
        double[] chain = {0.5, 8.5, 0.5, 0.5, 0.0, 0.5};
        com.kuronami.revox.core.mesh.BakedVoxelMesh chainMesh = new com.kuronami.revox.core.mesh.BakedVoxelMesh(512);
        com.kuronami.revox.core.mesh.BakedVoxelMesh chainShadow = new com.kuronami.revox.core.mesh.BakedVoxelMesh(512);
        line.meshPolyline(chain, 2, leashColors, 2, chainMesh, chainShadow);
        assertTrue(line.lastRasterizedVoxels() >= 136, "8.5B chain must rasterize >=136 voxels, got " + line.lastRasterizedVoxels());
        assertEquals(0.0f, chainMesh.minY(), 0.1f, "chain must reach y=0 without 36^3 truncation");
        assertTrue(chainMesh.maxY() >= 8.5f, "chain must reach y=8.5 without 36^3 truncation");
        assertEquals(chainMesh.quadCount(), chainShadow.quadCount(), "shadow mesh must match face count");

        // 48-block leash
        RopeSolver longRope = new RopeSolver(20);
        for (int step = 1; step <= 20; step++) {
            longRope.step(0.0, 10.0, 0.0, 48.0, 10.0, 0.0, 1.0f, 0.0f, 1.5f, step * 0.05, 0.05, 1.05);
        }
        com.kuronami.revox.core.mesh.BakedVoxelMesh leashMesh = new com.kuronami.revox.core.mesh.BakedVoxelMesh(2048);
        line.meshPolyline(longRope.stablePositions(), longRope.nodeCount(), leashColors, 2, leashMesh, null);
        assertTrue(line.lastRasterizedVoxels() >= 760, "48B leash must rasterize >=760 voxels, got " + line.lastRasterizedVoxels());
        assertTrue(leashMesh.maxX() >= 47.9f, "48B leash must span full 48 blocks: maxX=" + leashMesh.maxX());

        // Non-finite coordinates must not freeze or crash.
        double[] bad = {0.0, Double.NaN, 0.0, Double.POSITIVE_INFINITY, 1.0, 0.0};
        line.meshPolyline(bad, 2, leashColors, 1, leashMesh, null);
        assertEquals(0, leashMesh.quadCount(), "non-finite polyline must emit 0 quads safely");
    }

    @Test
    void rotatedLanternHasNoInternalPinholeAndPreservesEmissiveCore() {
        assertTrue(BoxVoxelizer.isEmissiveLanternPixel(0xFFFFC840), "warm lantern core must be emissive");
        assertTrue(BoxVoxelizer.isEmissiveLanternPixel(0xFF4CE8E0), "soul lantern core must be emissive");
        assertFalse(BoxVoxelizer.isEmissiveLanternPixel(0xFF3A3D42), "iron frame must not be emissive");
        assertFalse(BoxVoxelizer.isEmissiveLanternPixel(0x00FFC840), "transparent pixel must not be emissive");

        int[] sideTex = buildLanternSideTex(false);
        int[] soulSideTex = buildLanternSideTex(true);
        int[] topTex = new int[256];
        for (int i = 0; i < 256; i++) {
            topTex[i] = 0xFF3B3E44;
        }

        double[] anglesDeg = {0.0, 15.0, 28.0};
        BoxVoxelizer box = new BoxVoxelizer();
        for (double deg : anglesDeg) {
            double rad = Math.toRadians(deg);
            for (boolean soul : new boolean[]{false, true}) {
                VoxelField field = new VoxelField();
                box.rasterizeBox(field, 0.5, 0.5, 0.5, rad, rad * 0.5, 0.0,
                        6, 7, 6, soul ? soulSideTex : sideTex, topTex, true);
                assertEquals(0, field.droppedCount(), "lantern must fit in 36^3 at deg=" + deg);
                assertEquals(0, countEnclosedEmptyPockets(field),
                        "rotated lantern must have zero internal holes at deg=" + deg);
                assertTrue(isSingleSixConnectedComponent(field),
                        "rotated lantern must be one 6-connected solid at deg=" + deg);

                int emissiveCount = 0;
                int nonEmissiveCount = 0;
                for (int i = 0; i < field.occupiedCount; i++) {
                    int c = field.cells[field.occupiedIndices[i]];
                    if (c == 0) continue;
                    if (VoxelColor.isEmissive(c)) {
                        emissiveCount++;
                    } else {
                        nonEmissiveCount++;
                    }
                }
                assertTrue(emissiveCount > 0, "lantern must keep emissive core voxels at deg=" + deg);
                assertTrue(nonEmissiveCount > 0, "lantern must keep non-emissive iron frame at deg=" + deg);
            }
        }
    }

    private static int[] buildLanternSideTex(boolean soul) {
        int[] tex = new int[256];
        int frame = 0xFF3B3E44;
        int core = soul ? 0xFF4BE8E5 : 0xFFFFC43A;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                boolean border = x < 3 || x >= 13 || y < 3 || y >= 13;
                tex[y * 16 + x] = border ? frame : core;
            }
        }
        return tex;
    }

    private static boolean isReachableSixConnected(VoxelField field,
                                                   int sx, int sy, int sz,
                                                   int ex, int ey, int ez) {
        int lx0 = sx - field.originVx;
        int ly0 = sy - field.originVy;
        int lz0 = sz - field.originVz;
        int lx1 = ex - field.originVx;
        int ly1 = ey - field.originVy;
        int lz1 = ez - field.originVz;
        if (!VoxelField.inBounds(lx0, ly0, lz0) || !VoxelField.inBounds(lx1, ly1, lz1)) {
            return false;
        }
        boolean[] seen = new boolean[VoxelField.VOLUME];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        int start = VoxelField.index(lx0, ly0, lz0);
        int goal = VoxelField.index(lx1, ly1, lz1);
        seen[start] = true;
        q.add(start);
        while (!q.isEmpty()) {
            int idx = q.removeFirst();
            if (idx == goal) {
                return true;
            }
            int x = idx % VoxelField.SIZE;
            int z = (idx / VoxelField.SIZE) % VoxelField.SIZE;
            int y = idx / (VoxelField.SIZE * VoxelField.SIZE);
            for (int d = 0; d < 6; d++) {
                int nx = x + DX[d];
                int ny = y + DY[d];
                int nz = z + DZ[d];
                if (!VoxelField.inBounds(nx, ny, nz) || field.get(nx, ny, nz) == 0) {
                    continue;
                }
                int nidx = VoxelField.index(nx, ny, nz);
                if (!seen[nidx]) {
                    seen[nidx] = true;
                    q.add(nidx);
                }
            }
        }
        return false;
    }

    private static boolean isSingleSixConnectedComponent(VoxelField field) {
        int total = 0;
        int seed = -1;
        for (int i = 0; i < field.occupiedCount; i++) {
            int idx = field.occupiedIndices[i];
            if (field.cells[idx] != 0) {
                total++;
                if (seed < 0) {
                    seed = idx;
                }
            }
        }
        if (total == 0) {
            return false;
        }
        boolean[] seen = new boolean[VoxelField.VOLUME];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        seen[seed] = true;
        q.add(seed);
        int visited = 0;
        while (!q.isEmpty()) {
            int idx = q.removeFirst();
            visited++;
            int x = idx % VoxelField.SIZE;
            int z = (idx / VoxelField.SIZE) % VoxelField.SIZE;
            int y = idx / (VoxelField.SIZE * VoxelField.SIZE);
            for (int d = 0; d < 6; d++) {
                int nx = x + DX[d];
                int ny = y + DY[d];
                int nz = z + DZ[d];
                if (!VoxelField.inBounds(nx, ny, nz) || field.get(nx, ny, nz) == 0) {
                    continue;
                }
                int nidx = VoxelField.index(nx, ny, nz);
                if (!seen[nidx]) {
                    seen[nidx] = true;
                    q.add(nidx);
                }
            }
        }
        return visited == total;
    }

    private static int countEnclosedEmptyPockets(VoxelField field) {
        final int n = VoxelField.SIZE;
        boolean[] visited = new boolean[VoxelField.VOLUME];
        int[] queue = new int[VoxelField.VOLUME];
        int head = 0;
        int tail = 0;
        for (int y = 0; y < n; y++) {
            for (int z = 0; z < n; z++) {
                for (int x = 0; x < n; x++) {
                    if (x != 0 && y != 0 && z != 0 && x != n - 1 && y != n - 1 && z != n - 1) {
                        continue;
                    }
                    if (field.get(x, y, z) != 0) {
                        continue;
                    }
                    int idx = VoxelField.index(x, y, z);
                    if (!visited[idx]) {
                        visited[idx] = true;
                        queue[tail++] = idx;
                    }
                }
            }
        }
        while (head < tail) {
            int idx = queue[head++];
            int x = idx % n;
            int z = (idx / n) % n;
            int y = idx / (n * n);
            for (int d = 0; d < 6; d++) {
                int nx = x + DX[d];
                int ny = y + DY[d];
                int nz = z + DZ[d];
                if (!VoxelField.inBounds(nx, ny, nz)) {
                    continue;
                }
                int nidx = VoxelField.index(nx, ny, nz);
                if (visited[nidx] || field.get(nx, ny, nz) != 0) {
                    continue;
                }
                visited[nidx] = true;
                queue[tail++] = nidx;
            }
        }
        int pockets = 0;
        for (int y = Math.max(0, field.activeMinY); y <= Math.min(n - 1, field.activeMaxY); y++) {
            for (int z = Math.max(0, field.activeMinZ); z <= Math.min(n - 1, field.activeMaxZ); z++) {
                for (int x = Math.max(0, field.activeMinX); x <= Math.min(n - 1, field.activeMaxX); x++) {
                    if (field.get(x, y, z) == 0 && !visited[VoxelField.index(x, y, z)]) {
                        pockets++;
                    }
                }
            }
        }
        return pockets;
    }
}
