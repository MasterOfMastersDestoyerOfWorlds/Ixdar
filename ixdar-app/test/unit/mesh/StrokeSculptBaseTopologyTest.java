package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.sculpt.StrokeSculpt;

/**
 * stroke_sculpt sculpts a base of several manifold shells, and refuses a base with non-manifold
 * edges naming the shell count, the edge count, where the first edges are and the fix.
 */
class StrokeSculptBaseTopologyTest {

    private static final String STROKE = "0.01 r=0.5: 0.2 0.2 0.2, 0.3 0.2 0.2";

    private static final float[] TWO_TETRAHEDRA_POSITIONS = { 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 3, 0, 0, 4, 0, 0, 3, 1,
            0, 3, 0, 1 };

    private static final int[] TWO_TETRAHEDRA_FACES = { 0, 2, 1, 0, 1, 3, 0, 3, 2, 1, 2, 3, 4, 6, 5, 4, 5, 7, 4, 7, 6, 5,
            6, 7 };

    private static final float[] BOOK_POSITIONS = { 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 3, 0, 0, 4, 0, 0, 3, 1, 0, 3, 0,
            1, 3, -1, 0 };

    private static final int[] BOOK_FACES = { 0, 2, 1, 0, 1, 3, 0, 3, 2, 1, 2, 3, 4, 5, 6, 5, 4, 7, 4, 5, 8 };

    @Test
    void twoManifoldShellsAreSculptedWhole() {
        MeshTopology base = MeshLoader.indexedMesh(PackedPoints.view(TWO_TETRAHEDRA_POSITIONS, 0, 3), null,
                TWO_TETRAHEDRA_FACES, 3);
        assertTrue(base instanceof HalfEdgeMesh, "two closed shells have a half-edge form");
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.analyze(base);
        assertEquals(2, analysis.shellCount);

        StrokeSculpt sculpt = new StrokeSculpt();
        GeometryBundle sculpted = sculpt.apply(GeometryBundle.ofMesh(base), STROKE);

        assertTrue(sculpted.mesh().vertexCount() >= base.vertexCount());
        assertTrue(sculpt.movedVerticesByStroke[0] > 0, "the stroke reaches the first shell");
    }

    @Test
    void aNonManifoldEdgeIsRefusedWithCountsPositionsAndTheFix() {
        MeshTopology base = MeshLoader.indexedMesh(PackedPoints.view(BOOK_POSITIONS, 0, 3), null, BOOK_FACES, 3);
        assertTrue(!(base instanceof HalfEdgeMesh), "three faces on one edge have no half-edge form");

        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> new StrokeSculpt().apply(GeometryBundle.ofMesh(base), STROKE));

        String message = refusal.getMessage();
        assertTrue(message.contains("1 non-manifold edges"), message);
        assertTrue(message.contains("in 2 shells"), message);
        assertTrue(message.contains("(3.0000 0.0000 0.0000) to (4.0000 0.0000 0.0000)"), message);
        assertTrue(message.contains("repair_mesh"), message);
        assertTrue(message.contains("remesh"), message);
    }

    @Test
    void aBaseWithNoStrokesIsReturnedUntouchedWhateverItsTopology() {
        GeometryBundle base = GeometryBundle.ofMesh(
                MeshLoader.indexedMesh(PackedPoints.view(BOOK_POSITIONS, 0, 3), null, BOOK_FACES, 3));
        assertEquals(base, new StrokeSculpt().apply(base, ""));
    }
}
