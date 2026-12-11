package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * {@code dsl/boolean_seat_rims.dsl}: a prism cutter out of a torus band by mesh_boolean alone. The
 * kernel's exact result leaves flat triangles and vertex pairs one float apart at the cutter's rim, and
 * the backend must not hand them on, so no repair step is needed after the boolean.
 */
class MeshBooleanSliverTest {

    private static MeshTopology cut;

    @BeforeAll
    static void cutTheBand() throws Exception {
        Path source = Path.of(MeshBooleanSliverTest.class.getResource("/dsl/boolean_seat_rims.dsl").toURI());
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource(Files.readString(source), source);
        cut = ((GeometryBundle) graph.executeGraphResult("cut", "geometry")).mesh();
    }

    @Test
    void theBooleanLeavesNoFlatTriangleAndNoVertexPairOneFloatApart() {
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.analyze(cut);
        assertEquals(0, cut.degenerateFaceCount(), "no zero-area face");
        assertEquals(0, analysis.duplicatePositionVertexCount, "no two vertices one float apart");
        assertEquals(0, analysis.inwardFaceCount, "no face winds inward");
    }

    @Test
    void theBooleanStaysAClosedTorusWithEveryVertexUsed() {
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.analyze(cut);
        assertEquals(0, analysis.boundaryEdgeCount, "no open edge");
        assertEquals(0, analysis.nonManifoldEdgeCount, "no edge shared by three faces");
        assertEquals(0, analysis.isolatedVertexCount, "no vertex left over from a weld");
        assertEquals(1, analysis.shellCount, "one shell");
        assertEquals(0, analysis.eulerCharacteristic, "the band is still a torus");
        assertTrue(analysis.faceCount > 0, "the cut has faces");
    }
}
