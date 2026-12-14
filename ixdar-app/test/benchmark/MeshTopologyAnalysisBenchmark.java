package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.primitives.TorusMeshNode;

/**
 * Times {@link MeshTopologyAnalysis#analyze} on a large closed torus, the shell and signed-volume
 * pass included. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=MeshTopologyAnalysisBenchmark
 * </pre>
 */
public final class MeshTopologyAnalysisBenchmark {

    private static final int SEGMENTS = 400;

    private static final int REPEATS = 5;

    /**
     * Analyses the torus several times, timed by the benchmark runner; it stays one closed shell.
     */
    @Test
    public void analyseLargeTorus() {
        MeshTopology torus = new MapNodeContext(new TorusMeshNode())
                .with(TorusMeshNode.MAJOR_SEGMENTS, SEGMENTS)
                .with(TorusMeshNode.MINOR_SEGMENTS, SEGMENTS)
                .with(TorusMeshNode.TRIANGULATE, true)
                .eval()
                .output(TorusMeshNode.MESH, GeometryBundle.class)
                .mesh();
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
            analysis.analyze(torus);
            assertEquals(1, analysis.shellCount, "the torus is one shell");
        }
    }
}
