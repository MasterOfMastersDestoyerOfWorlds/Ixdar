package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Times {@code instance_on_points} placing a small icosphere on every vertex of a subdivided
 * sphere, the hot path of ornament and rivet rows. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=InstanceOnPointsBenchmark
 * </pre>
 */
public final class InstanceOnPointsBenchmark {

    private static final String GRAPH = """
            base = uv_sphere(radius=1.0, segments=128, rings=64)
            bead = icosphere(radius=0.002, subdivisions=1)
            beads = instance_on_points(points=base.mesh, instance=bead.mesh)
            """;

    private static final String INSTANCES_PORT = "instances";

    private static final int ICOSPHERE_VERTICES = 42;

    private static final int RUNS = 5;

    /**
     * Instances the bead on every point of the sphere several times and checks the vertex count.
     *
     * @throws Exception when the graph fails to run
     */
    @Test
    public void instanceBeadOnEveryVertex() throws Exception {
        int points = 0;
        for (int run = 0; run < RUNS; run++) {
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(GRAPH);
            GeometryBundle base = (GeometryBundle) graph.executeGraphResult("base", "mesh");
            points = base.mesh().vertexCount();
            GeometryBundle beads = (GeometryBundle) graph.executeGraphResult(graph.lastId(), INSTANCES_PORT);
            assertEquals(points * ICOSPHERE_VERTICES, beads.mesh().vertexCount(), "one bead per vertex");
        }
    }
}
