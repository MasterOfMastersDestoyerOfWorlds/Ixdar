package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.analysis.segmentation.SemanticPatchDecomposer;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.geometry.mesh.data.ops.ClothDrape;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.ops.MeshVertexOffset;
import ixdar.nodegraph.nodes.modifier.SolidifyMeshNode;
import ixdar.geometry.mesh.data.ops.ParticleSeparation;
import ixdar.geometry.mesh.data.ops.SeamPairs;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** A sheet dropped on a body settles on it without entering it, and pinned vertices stay put. */
public class ClothDrapeTest {

    private static final int CELLS = 24;
    private static final float OFFSET = 0.02f;
    private static final ClothDrape.Settings SETTINGS = new ClothDrape.Settings(9.8f, 90, 8, 1f, 0.2f, OFFSET, 0.3f, 0.05f, 0f, true);

    private static PackedPoints settleUnsewn(MeshTopology sheet, boolean[] pinned, MeshTopology body,
            ClothDrape.Settings settings) {
        return ClothDrape.settle(sheet, pinned, body, settings, new int[0][]);
    }

    /** Every vertex of a sheet dropped on a box ends outside the box. */
    @Test
    public void sheetDroppedOnABodyStaysOutsideIt() {
        float half = 0.5f;
        int segments = 32;
        float flatFaceRadius = half * (float) Math.pow(Math.cos(Math.PI / segments), 2);
        MeshTopology[] bodies = {ClothTestMeshes.box(half), ClothTestMeshes.sphere(half, segments)};
        MeshTopology sheet = ClothTestMeshes.grid(CELLS, 2f, 0.8f);
        for (int body = 0; body < bodies.length; body++) {
            PackedPoints settled = settleUnsewn(sheet, new boolean[sheet.vertexCount()],
                    bodies[body], SETTINGS);
            float lowest = Float.POSITIVE_INFINITY;
            for (int vertex = 0; vertex < settled.size(); vertex++) {
                Vector3f at = settled.at(vertex);
                float outside = body == 0
                        ? Math.max(Math.abs(at.x), Math.max(Math.abs(at.y), Math.abs(at.z))) - half
                        : at.length() - flatFaceRadius;
                assertTrue(outside >= OFFSET / 2, "body " + body + " vertex " + vertex + " is " + outside + " outside");
                lowest = Math.min(lowest, at.y);
            }
            assertTrue(lowest < half, "body " + body + ": the free edges fell past the top of the body, lowest " + lowest);
        }
    }

    /**
     * A sheet whose triangles are wider than a cube, held by its border, has the cube standing up
     * through the middle of a quad, so no sheet vertex meets the cube; no sheet triangle may pass
     * through the cube and the sheet must be lifted over it.
     */
    @Test
    public void coarseSheetOverANarrowBoxHasNoTriangleThroughIt() {
        float half = 0.08f;
        MeshTopology box = ClothTestMeshes.box(half);
        MeshTopology sheet = ClothTestMeshes.grid(7, 1.75f, 0.12f);
        PackedPoints rest = sheet.packedPositions(null);
        boolean[] pinned = new boolean[sheet.vertexCount()];
        for (int vertex = 0; vertex < pinned.length; vertex++) {
            pinned[vertex] = Math.max(Math.abs(rest.at(vertex).x), Math.abs(rest.at(vertex).z)) > 0.8f;
        }
        ClothDrape.Settings vertexOnly = new ClothDrape.Settings(9.8f, 90, 8, 1f, 0.2f, OFFSET, 0.3f, 0.2f, 0f, false);
        PackedPoints throughBox = settleUnsewn(sheet, pinned, box, vertexOnly);
        assertTrue(ClothTestMeshes.crossingPairs(sheet, throughBox, box) > 0,
                "with vertices alone the box stands through the sheet, so the test can fail");
        ClothDrape.Settings settings = new ClothDrape.Settings(9.8f, 90, 8, 1f, 0.2f, OFFSET, 0.3f, 0.2f, 0f, true);
        PackedPoints settled = settleUnsewn(sheet, pinned, box, settings);
        float highest = Float.NEGATIVE_INFINITY;
        for (int vertex = 0; vertex < settled.size(); vertex++) {
            highest = Math.max(highest, settled.at(vertex).y);
        }
        assertEquals(0, ClothTestMeshes.crossingPairs(sheet, settled, box), "sheet and box triangle pairs that cross");
        assertTrue(highest > half, "the sheet is lifted over the box, its highest vertex " + highest);
    }

    /** Points that met across a fold are pushed apart; sheet neighbours and pinned points are not. */
    @Test
    public void foldedLayersAreKeptApartButNeighboursAreNot() {
        PackedPoints positions = new PackedPoints(5);
        float[][] folded = {{0f, 0f, 0f}, {0.002f, 0f, 0f}, {2f, 0f, 0f}, {2.01f, 0f, 0f}, {-0.001f, 0f, 0f}};
        for (int point = 0; point < folded.length; point++) {
            positions.set(point, folded[point][0], folded[point][1], folded[point][2]);
        }
        int[][] related = {{0}, {1}, {2, 3}, {2, 3}, {4}};
        boolean[] pinned = {true, false, false, false, false};
        new ParticleSeparation(positions.size()).push(positions, related, pinned, 0.05f);
        assertEquals(0f, positions.at(0).length(), 0f, "the pinned point stays");
        assertTrue(positions.at(1).distance(positions.at(0)) >= 0.05f - 1e-5f, "a folded-over layer is pushed off");
        assertTrue(positions.at(4).distance(positions.at(0)) >= 0.05f - 1e-5f, "a second layer too");
        assertEquals(0.01f, positions.at(2).distance(positions.at(3)), 1e-6f, "sheet neighbours are left alone");
    }

    /** A wide sheet gathered over a sphere, thickened, has no inward face when its layers keep apart. */
    @Test
    public void gatheredSheetThickenedHasNoInwardFaces() {
        MeshTopology sheet = ClothTestMeshes.grid(40, 2.4f, 0.8f);
        MeshTopology sphere = ClothTestMeshes.sphere(0.4f, 32);
        ClothDrape.Settings settings = new ClothDrape.Settings(9.8f, 90, 12, 1f, 0.3f, OFFSET, 0.4f, 0.2f, 0.12f, true);
        PackedPoints settled = settleUnsewn(sheet, new boolean[sheet.vertexCount()], sphere, settings);
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.analyze(SolidifyMeshNode.solidify(MeshVertexOffset.atPositions(sheet, settled), 0.01f));
        assertEquals(0, analysis.inwardFaceCount, "the shell is outward everywhere");
        assertEquals(0, analysis.boundaryEdgeCount, "and closed");
    }

    /**
     * Two pieces cut a quad apart and held at their far edges are sewn along the cut: every
     * stitched pair of boundary vertices ends at one point, so merge_by_distance can weld them.
     */
    @Test
    public void sewnPiecesMeetAlongTheirSeam() {
        int cells = 8;
        Set<Integer> cut = new HashSet<>();
        for (int row = 0; row < cells; row++) {
            cut.add(row * cells + 3);
        }
        MeshTopology sheet = ClothTestMeshes.gridWithHoles(cells, 2f, 1f, cut);
        PackedPoints before = sheet.packedPositions(null);
        boolean[] pinned = new boolean[sheet.vertexCount()];
        boolean[] seam = new boolean[sheet.vertexCount()];
        int[] numbered = new int[sheet.vertexCount()];
        for (int vertex = 0; vertex < pinned.length; vertex++) {
            int column = Math.round((before.at(vertex).x / 2f + 0.5f) * cells);
            pinned[vertex] = column == 0 || column == cells;
            seam[vertex] = column == 3 || column == 4;
            numbered[vertex] = seam[vertex] ? 7 : 0;
        }
        int[][] seams = SeamPairs.pair(sheet, before, seam);
        assertTrue(seams.length >= cells + 1, "both seam edges are paired, pairs " + seams.length);
        assertEquals(seams.length, SeamPairs.pairGroups(sheet, before, numbered).length, "a numbered seam pairs alike");
        assertEquals(0, SeamPairs.pairGroups(sheet, before, new int[numbered.length]).length, "seam 0 is no seam");
        PackedPoints settled = ClothDrape.settle(sheet, pinned, null, SETTINGS, seams);
        for (int[] pair : seams) {
            assertEquals(0f, settled.at(pair[0]).distance(settled.at(pair[1])), 1e-5f, "stitched pair " + pair[0] + ", " + pair[1]);
        }
    }

    /**
     * Two strips whose facing edges are numbered in opposite directions, one up and one down, are
     * stitched vertex to vertex at the same height: an open chain is reversed from its last vertex.
     */
    @Test
    public void openChainsNumberedInOppositeDirectionsPairAtTheSameHeight() {
        int rows = 6;
        PackedPoints positions = new PackedPoints(4 * (rows + 1));
        int[] sizes = new int[2 * rows];
        int[] corners = new int[8 * rows];
        for (int row = 0; row <= rows; row++) {
            float height = row / (float) rows;
            for (int side = 0; side < 2; side++) {
                positions.set(2 * row + side, -0.5f * (1 - side), height, 0f);
                positions.set(2 * (rows + 1) + 2 * (rows - row) + side, 0.1f + 0.5f * side, height, 0f);
            }
        }
        for (int row = 0; row < rows; row++) {
            int[] lower = {2 * row, 2 * row + 1, 2 * row + 3, 2 * row + 2};
            int top = 2 * (rows + 1) + 2 * (rows - row - 1);
            int bottom = 2 * (rows + 1) + 2 * (rows - row);
            int[] upper = {bottom, bottom + 1, top + 1, top};
            sizes[2 * row] = 4;
            sizes[2 * row + 1] = 4;
            System.arraycopy(lower, 0, corners, 8 * row, 4);
            System.arraycopy(upper, 0, corners, 8 * row + 4, 4);
        }
        MeshTopology sheet = HalfEdgeMeshOps.bulkAllocateMixed(positions, sizes, corners);
        boolean[] seam = new boolean[positions.size()];
        for (int vertex = 0; vertex < seam.length; vertex++) {
            float x = positions.at(vertex).x;
            seam[vertex] = Math.abs(x) < 1e-6f || Math.abs(x - 0.1f) < 1e-6f;
        }
        int[][] pairs = SeamPairs.pair(sheet, positions, seam);
        assertTrue(pairs.length >= rows + 1, "both edges are paired, pairs " + pairs.length);
        for (int[] pair : pairs) {
            assertEquals(positions.at(pair[0]).y, positions.at(pair[1]).y, 1e-5f, "stitched at one height");
        }
    }

    /** Pinned vertices keep their exact positions while the rest of the sheet hangs. */
    @Test
    public void pinnedVerticesDoNotMove() {
        MeshTopology sheet = ClothTestMeshes.grid(CELLS, 2f, 1f);
        PackedPoints before = sheet.packedPositions(null);
        boolean[] pinned = new boolean[sheet.vertexCount()];
        for (int vertex = 0; vertex < pinned.length; vertex++) {
            pinned[vertex] = before.at(vertex).z <= -0.99f;
        }
        PackedPoints settled = settleUnsewn(sheet, pinned, null, SETTINGS);
        float drop = 0f;
        for (int vertex = 0; vertex < pinned.length; vertex++) {
            if (pinned[vertex]) {
                assertEquals(0f, settled.at(vertex).distance(before.at(vertex)), 0f, "pinned vertex " + vertex);
            } else {
                drop = Math.max(drop, before.at(vertex).y - settled.at(vertex).y);
            }
        }
        assertTrue(drop > 0.5f, "the free vertices hang from the pinned edge, dropped " + drop);
    }
}
