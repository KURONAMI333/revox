package com.kuronami.revox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kuronami.revox.core.grid.VoxelField;
import com.kuronami.revox.core.raster.QuadVoxelizer;
import com.kuronami.revox.core.sim.ClothSolver;
import com.kuronami.revox.core.sim.SimInput;
import java.util.ArrayDeque;
import org.junit.jupiter.api.Test;

/**
 * Topology check for the conservatively rasterized banner cloth: strong wind blow (near horizontal
 * flutter) plus a hem curl at 0, 22.5, 45 and 85 degrees.
 *
 * <p>Rim-sealed pinhole test: every dense sample point on the cloth interior (outer rim of cloth
 * cells excluded) must have an occupied voxel within its immediate 2x2x2 voxel neighborhood, the
 * occupied set must be a single 6-connected component, and a strict 6-connected BFS from the
 * field boundary must not find any enclosed empty pocket inside the occupied bounding box.</p>
 */
public class BannerHoleTopologyTest {
    private static final double DT = 0.05;
    private static final int PATTERN_W = 8;
    private static final int PATTERN_H = 14;
    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    @Test
    void strongWindBlowLeavesNoSixConnectedEmptyPocketAtAnyTestedAngle() {
        float[] rotations = {0.0f, 22.5f, 45.0f, 85.0f};
        for (float rot : rotations) {
            RasterResult result = rasterize(rot, 7.5, 1.5);
            VoxelField field = result.field;
            int occupied = countOccupied(field);
            assertTrue(occupied > 150, "cloth raster too sparse at rot=" + rot + ": " + occupied);
            assertEquals(0, field.droppedCount(), "raster must not drop cells at rot=" + rot);
            int pockets = countEnclosedEmptyPockets(field);
            assertEquals(0, pockets, "through-hole pockets at rot=" + rot + " (" + occupied + " cells)");
            assertTrue(isSingleSixConnectedComponent(field),
                    "rasterized cloth must be one 6-connected component at rot=" + rot);
            int pinholes = countInteriorCoverageGaps(result.cloth, field);
            assertEquals(0, pinholes, "rim-sealed interior pinhole samples at rot=" + rot);
            int leaks = countFrontToBackSlabLeaks(result.cloth, field);
            assertEquals(0, leaks, "rim-sealed front-to-back BFS pinhole leaks at rot=" + rot);
        }
    }

    @Test
    void rimSealedBfsDetectsInjectedSingleVoxelPinhole() {
        RasterResult result = rasterize(0.0f, 3.0, 0.0);
        VoxelField field = result.field;
        assertEquals(0, countFrontToBackSlabLeaks(result.cloth, field),
                "intact cloth must have zero front-to-back leaks");

        // Punch a 1-voxel hole through the center of the cloth along its local normal.
        ClothSolver cloth = result.cloth;
        int midC = cloth.cols() / 2;
        int midR = cloth.rows() / 2;
        int vx = (int) Math.floor(cloth.stableX(midC, midR) * 16.0);
        int vy = (int) Math.floor(cloth.stableY(midC, midR) * 16.0);
        int vz = (int) Math.floor(cloth.stableZ(midC, midR) * 16.0);
        for (int dz = -1; dz <= 1; dz++) {
            field.setWorldVoxel(vx, vy, vz + dz, 0);
        }
        int leaksAfterPunch = countFrontToBackSlabLeaks(cloth, field);
        assertTrue(leaksAfterPunch > 0, "rim-sealed BFS must detect an injected pinhole");
    }

    /**
     * Strict rim-sealed front-to-back BFS over every interior cloth patch: around each interior
     * cloth vertex (c, r), constructs a local 6-connected voxel chamber whose tangent perimeter
     * walls (rim) are sealed solid while leaving the cloth interior untouched, and verifies that
     * a 6-connected BFS from the front air slab (+N) cannot reach the back air slab (-N).
     * Works accurately even when strong wind bends the full banner into an 85-degree S-curve.
     */
    private static int countFrontToBackSlabLeaks(ClothSolver cloth, VoxelField field) {
        final int n = VoxelField.SIZE;
        int cols = cloth.cols();
        int rows = cloth.rows();
        int leaks = 0;
        boolean[] visited = new boolean[VoxelField.VOLUME];
        int[] queue = new int[VoxelField.VOLUME];

        for (int r = 2; r < rows - 2; r++) {
            for (int c = 2; c < cols - 2; c++) {
                double cx = cloth.stableX(c, r) * 16.0 - field.originVx;
                double cy = cloth.stableY(c, r) * 16.0 - field.originVy;
                double cz = cloth.stableZ(c, r) * 16.0 - field.originVz;

                double ux = (cloth.stableX(c + 1, r) - cloth.stableX(c - 1, r)) * 16.0;
                double uy = (cloth.stableY(c + 1, r) - cloth.stableY(c - 1, r)) * 16.0;
                double uz = (cloth.stableZ(c + 1, r) - cloth.stableZ(c - 1, r)) * 16.0;
                double vx = (cloth.stableX(c, r + 1) - cloth.stableX(c, r - 1)) * 16.0;
                double vy = (cloth.stableY(c, r + 1) - cloth.stableY(c, r - 1)) * 16.0;
                double vz = (cloth.stableZ(c, r + 1) - cloth.stableZ(c, r - 1)) * 16.0;

                double nx = uy * vz - uz * vy;
                double ny = uz * vx - ux * vz;
                double nz = ux * vy - uy * vx;
                double nLen = Math.sqrt(nx * nx + ny * ny + nz * nz);
                double uLen = Math.sqrt(ux * ux + uy * uy + uz * uz);
                double vLen = Math.sqrt(vx * vx + vy * vy + vz * vz);
                if (nLen < 1e-6 || uLen < 1e-6 || vLen < 1e-6) {
                    continue;
                }
                nx /= nLen; ny /= nLen; nz /= nLen;
                ux /= uLen; uy /= uLen; uz /= uLen;
                // Orthogonalize v against n and u.
                vx = ny * uz - nz * uy;
                vy = nz * ux - nx * uz;
                vz = nx * uy - ny * ux;

                int fx = (int) Math.floor(cx + nx * 2.5);
                int fy = (int) Math.floor(cy + ny * 2.5);
                int fz = (int) Math.floor(cz + nz * 2.5);
                int bx = (int) Math.floor(cx - nx * 2.5);
                int by = (int) Math.floor(cy - ny * 2.5);
                int bz = (int) Math.floor(cz - nz * 2.5);
                if (!VoxelField.inBounds(fx, fy, fz) || !VoxelField.inBounds(bx, by, bz)) {
                    continue;
                }
                if (field.get(fx, fy, fz) != 0 || field.get(bx, by, bz) != 0) {
                    continue;
                }

                // Restrict 6-connected BFS to the rim-sealed cylinder: |du| <= 2.2, |dv| <= 2.2, |dn| <= 3.2.
                java.util.Arrays.fill(visited, false);
                int start = VoxelField.index(fx, fy, fz);
                int goal = VoxelField.index(bx, by, bz);
                int head = 0, tail = 0;
                visited[start] = true;
                queue[tail++] = start;
                boolean reachedBack = false;

                while (head < tail) {
                    int idx = queue[head++];
                    if (idx == goal) {
                        reachedBack = true;
                        break;
                    }
                    int x = idx % n;
                    int z = (idx / n) % n;
                    int y = idx / (n * n);
                    for (int d = 0; d < 6; d++) {
                        int nxI = x + DX[d];
                        int nyI = y + DY[d];
                        int nzI = z + DZ[d];
                        if (!VoxelField.inBounds(nxI, nyI, nzI)) continue;
                        int nidx = VoxelField.index(nxI, nyI, nzI);
                        if (visited[nidx] || field.get(nxI, nyI, nzI) != 0) continue;
                        double rx = (nxI + 0.5) - cx;
                        double ry = (nyI + 0.5) - cy;
                        double rz = (nzI + 0.5) - cz;
                        double du = rx * ux + ry * uy + rz * uz;
                        double dv = rx * vx + ry * vy + rz * vz;
                        double dn = rx * nx + ry * ny + rz * nz;
                        // Rim seal: stay strictly inside the local patch aperture.
                        if (Math.abs(du) > 2.2 || Math.abs(dv) > 2.2 || Math.abs(dn) > 3.2) {
                            continue;
                        }
                        visited[nidx] = true;
                        queue[tail++] = nidx;
                    }
                }
                if (reachedBack) {
                    leaks++;
                }
            }
        }
        return leaks;
    }

    private static final class RasterResult {
        VoxelField field;
        ClothSolver cloth;
    }

    private static RasterResult rasterize(float rotDeg, double windNormal, double windLateral) {
        ClothSolver cloth = new ClothSolver();
        SimInput in = new SimInput();
        in.rotDeg = rotDeg;
        in.isWall = false;
        in.dt = DT;
        double a = Math.toRadians(rotDeg);
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        // Local wind: lateral curl along +X and a strong blow perpendicular to the banner face.
        double wx = windLateral * cos - windNormal * sin;
        double wz = windLateral * sin + windNormal * cos;
        in.setWind((float) wx, 0.0f, (float) wz);
        for (int step = 1; step <= 80; step++) {
            in.timeSec = step * DT;
            cloth.step(in);
        }
        int[] pattern = new int[PATTERN_W * PATTERN_H];
        for (int y = 0; y < PATTERN_H; y++) {
            for (int x = 0; x < PATTERN_W; x++) {
                pattern[y * PATTERN_W + x] = ((x + y) & 1) == 0 ? 0xFFCC3344 : 0xFFF2EFE6;
            }
        }
        VoxelField field = new VoxelField();
        new QuadVoxelizer().rasterize(cloth, pattern, PATTERN_W, PATTERN_H, field, false, rotDeg);
        assertEquals(0, field.droppedCount(), "raster must not drop cells at rot=" + rotDeg);
        RasterResult result = new RasterResult();
        result.field = field;
        result.cloth = cloth;
        return result;
    }

    /**
     * Sample the cloth interior (excluding the outer rim of cloth cells) and require that the
     * containing 2x2x2 voxel neighborhood holds at least one occupied voxel. Any interior point
     * without nearby solid voxels is a front-to-back pinhole.
     */
    private static int countInteriorCoverageGaps(ClothSolver cloth, VoxelField field) {
        double[] p = cloth.stablePositions();
        int cols = cloth.cols();
        int rows = cloth.rows();
        int gaps = 0;
        int samples = 0;
        // Rim seal: only quads strictly inside the cloth border are probed.
        for (int r = 1; r < rows - 2; r++) {
            for (int c = 1; c < cols - 2; c++) {
                int i00 = (r * cols + c) * 3;
                int i10 = i00 + 3;
                int i01 = ((r + 1) * cols + c) * 3;
                int i11 = i01 + 3;
                for (int sv = 0; sv < 3; sv++) {
                    double tv = (sv + 1) / 4.0;
                    for (int su = 0; su < 3; su++) {
                        double tu = (su + 1) / 4.0;
                        double w00 = (1 - tu) * (1 - tv);
                        double w10 = tu * (1 - tv);
                        double w01 = (1 - tu) * tv;
                        double w11 = tu * tv;
                        double x = p[i00] * w00 + p[i10] * w10 + p[i01] * w01 + p[i11] * w11;
                        double y = p[i00 + 1] * w00 + p[i10 + 1] * w10 + p[i01 + 1] * w01 + p[i11 + 1] * w11;
                        double z = p[i00 + 2] * w00 + p[i10 + 2] * w10 + p[i01 + 2] * w01 + p[i11 + 2] * w11;
                        samples++;
                        int bx = (int) Math.floor(x * 16.0 - 0.5);
                        int by = (int) Math.floor(y * 16.0 - 0.5);
                        int bz = (int) Math.floor(z * 16.0 - 0.5);
                        boolean covered = false;
                        for (int ox = 0; ox < 2 && !covered; ox++) {
                            for (int oy = 0; oy < 2 && !covered; oy++) {
                                for (int oz = 0; oz < 2 && !covered; oz++) {
                                    if (field.getWorldVoxel(bx + ox, by + oy, bz + oz) != 0) {
                                        covered = true;
                                    }
                                }
                            }
                        }
                        if (!covered) {
                            gaps++;
                        }
                    }
                }
            }
        }
        assertTrue(samples > 100, "interior sample set is too small: " + samples);
        return gaps;
    }

    private static boolean isSingleSixConnectedComponent(VoxelField field) {
        int total = 0;
        int seedX = -1;
        int seedY = -1;
        int seedZ = -1;
        for (int y = 0; y < VoxelField.SIZE; y++) {
            for (int z = 0; z < VoxelField.SIZE; z++) {
                for (int x = 0; x < VoxelField.SIZE; x++) {
                    if (field.get(x, y, z) != 0) {
                        total++;
                        if (seedX < 0) {
                            seedX = x;
                            seedY = y;
                            seedZ = z;
                        }
                    }
                }
            }
        }
        if (total == 0) {
            return false;
        }
        boolean[] seen = new boolean[VoxelField.VOLUME];
        ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
        int seed = VoxelField.index(seedX, seedY, seedZ);
        seen[seed] = true;
        queue.add(seed);
        int visited = 0;
        while (!queue.isEmpty()) {
            int idx = queue.removeFirst();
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
                    queue.add(nidx);
                }
            }
        }
        return visited == total;
    }

    private static int countOccupied(VoxelField field) {
        int count = 0;
        for (int y = 0; y < VoxelField.SIZE; y++) {
            for (int z = 0; z < VoxelField.SIZE; z++) {
                for (int x = 0; x < VoxelField.SIZE; x++) {
                    if (field.get(x, y, z) != 0) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /**
     * BFS over 6-connected empty cells starting from the boundary of the field. Any empty cell
     * inside the occupied bounding box that cannot be reached from the outside is an enclosed
     * front-to-back hole in the rasterized cloth.
     */
    private static int countEnclosedEmptyPockets(VoxelField field) {
        final int n = VoxelField.SIZE;
        boolean[] visited = new boolean[n * n * n];
        int[] queue = new int[n * n * n];
        int head = 0;
        int tail = 0;
        for (int y = 0; y < n; y++) {
            for (int z = 0; z < n; z++) {
                for (int x = 0; x < n; x++) {
                    boolean boundary = x == 0 || y == 0 || z == 0 || x == n - 1 || y == n - 1 || z == n - 1;
                    if (!boundary) {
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
                if (nx < 0 || ny < 0 || nz < 0 || nx >= n || ny >= n || nz >= n) {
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
        int minX = Math.max(0, field.activeMinX);
        int maxX = Math.min(n - 1, field.activeMaxX);
        int minY = Math.max(0, field.activeMinY);
        int maxY = Math.min(n - 1, field.activeMaxY);
        int minZ = Math.max(0, field.activeMinZ);
        int maxZ = Math.min(n - 1, field.activeMaxZ);
        int pockets = 0;
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    if (field.get(x, y, z) == 0 && !visited[VoxelField.index(x, y, z)]) {
                        pockets++;
                    }
                }
            }
        }
        return pockets;
    }
}
