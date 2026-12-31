package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import static ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh.QUAD_CORNERS;

import ixdar.geometry.mesh.csg.QuadTriangulation;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.TriangulationRule;

/**
 * The one face triangulation: a fan from corner 0, or for a quad under the shorter-diagonal rule a
 * cut along its shorter diagonal, the 0-2 one on a tie; the boolean's quad split goes through it.
 */
class TriangulationRuleTest {

    private static final int PENTAGON = 5;

    @Test
    void aFanStartsAtTheFirstCorner() {
        var vertices = GeometryFixtures.planar(new float[] {0, 0, 2, 0, 3, 1, 1, 2, 0, 1}, true);
        var face = HalfEdgeMeshOps.bulkAllocate(vertices.positions, new int[] {0, 1, 2, 3, 4}, PENTAGON);
        int[] corners = new int[3 * PENTAGON];
        assertEquals(PENTAGON - 2, MeshTopology.triangleCorners(TriangulationRule.FAN, PENTAGON,
                false, corners));
        assertArrayEquals(new int[] { 0, 1, 2, 0, 2, 3, 0, 3, 4 },
                Arrays.copyOf(corners, 3 * (PENTAGON - 2)));
        assertArrayEquals(Arrays.copyOf(corners, 9), face.triangulate(TriangulationRule.FAN, null));
    }

    @Test
    void aQuadIsCutAlongItsShorterDiagonal() {
        var kite = GeometryFixtures.geometry("kite.dsl");
        int[] corners = new int[3 * QUAD_CORNERS];
        MeshTopology.triangleCorners(TriangulationRule.SHORTER_DIAGONAL, QUAD_CORNERS, false, corners);
        assertArrayEquals(new int[] { 1, 2, 3, 1, 3, 0 }, Arrays.copyOf(corners, 6));
        var vertices = CurveGeometry.of(kite).positions;
        var quad = HalfEdgeMeshOps.bulkAllocate(vertices, new int[] {0, 1, 2, 3}, QUAD_CORNERS);
        assertArrayEquals(Arrays.copyOf(corners, 6), quad.triangulate(TriangulationRule.SHORTER_DIAGONAL, null));
        MeshTopology.triangleCorners(TriangulationRule.SHORTER_DIAGONAL, QUAD_CORNERS, true, corners);
        assertArrayEquals(new int[] { 0, 1, 2, 0, 2, 3 }, Arrays.copyOf(corners, 6));
    }

    @Test
    void theBooleanSplitsQuadsThroughTheMeshTriangulation() {
        PackedPoints positions = GeometryFixtures.planar(new float[] {
            0, 0, 2, -1, 4, 0, 2, 1, 10, 0, 12, 0, 12, 2, 10, 2
        }, false).positions;
        int[] quads = { 0, 1, 2, 3, 4, 5, 6, 7 };
        MeshTopology mesh = HalfEdgeMeshOps.bulkAllocate(positions, quads, QUAD_CORNERS);
        int[] faceOfTriangle = new int[mesh.triangleCount()];
        int[] expected = mesh.triangulate(TriangulationRule.SHORTER_DIAGONAL, faceOfTriangle);
        assertEquals(mesh.faceVertexAt(mesh.faceIdAt(0), 1), expected[0],
                "the kite fans from corner 1");
        assertEquals(mesh.faceVertexAt(mesh.faceIdAt(1), 0), expected[2 * 3],
                "the square, a tie, fans from corner 0");

        QuadTriangulation split = new QuadTriangulation(mesh).build();
        assertArrayEquals(faceOfTriangle, split.triangleSourceFace);
        for (int corner = 0; corner < expected.length; corner++) {
            assertEquals(expected[corner], mesh.vertexIdAt(split.triangles[corner]));
        }
    }
}
