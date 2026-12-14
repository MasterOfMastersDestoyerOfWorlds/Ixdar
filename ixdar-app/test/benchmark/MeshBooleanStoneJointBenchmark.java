package benchmark;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * MESH-126: times the abbey's ashlar wall, trimmed to a gable and cut by a round opening that crosses a
 * course joint (the DSL-62 stone library and its three-line repro): the best of five builds, each
 * parsing and running the graph, written to tmp/mesh-boolean-stone-joint-timing.txt.
 */
public final class MeshBooleanStoneJointBenchmark {

    private static final String REPRO = "test/resources/benchmark/stone_joint_circle_cut.dsl";

    private static final String RESULT_NODE = "final";

    private static final String PORT = "geometry";

    private static final String REPORT = "../tmp/mesh-boolean-stone-joint-timing.txt";

    private static final int BUILDS = 5;

    private static final double NANOS_PER_MILLISECOND = 1.0e6;

    /**
     * Builds the wall, its gable and its round opening five times and writes the fastest build.
     *
     * @throws Exception when the graph cannot be built or the report written
     */
    @Test
    void timesTheGableAndTheRoundOpening() throws Exception {
        Path file = Path.of(REPRO);
        String source = Files.readString(file);
        double best = Double.MAX_VALUE;
        int faces = 0;
        for (int build = 0; build < BUILDS; build++) {
            long start = System.nanoTime();
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(source, file);
            graph.executeGraphResult(RESULT_NODE, PORT);
            best = Math.min(best, (System.nanoTime() - start) / NANOS_PER_MILLISECOND);
            faces = ((GeometryBundle) graph.getNodeOutput(RESULT_NODE, PORT)).mesh().faceCount();
        }
        assertTrue(faces > 0, "the cut wall has faces");
        Files.writeString(Path.of(REPORT), "ashlar wall, gable and round opening: " + faces + " faces, best of " + BUILDS
                + " builds " + String.format("%.1f", best) + " ms\n");
    }
}
