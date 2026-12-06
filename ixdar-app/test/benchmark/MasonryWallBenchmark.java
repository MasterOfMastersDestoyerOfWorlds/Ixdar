package benchmark;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Times the DSL masonry library (lib/masonry.dsl) on a 30 m by 24 m gable with four openings, the wall the former
 * ashlar_courses node was timed on: the best of five builds, each parsing and running the whole graph, written to
 * tmp/masonry-wall-timing.txt.
 */
public final class MasonryWallBenchmark {

    private static final String DEMO = "src/main/resources/dsl/masonry_gabled_front.dsl";

    private static final String SMALL_GABLE = "gable_outline(width=10.0, eave=5.0, ridge=8.0)";

    private static final String BIG_GABLE = "gable_outline(width=30.0, eave=16.0, ridge=24.0)";

    private static final String RESULT_NODE = "stones";

    private static final String PORT = "geometry";

    private static final String REPORT = "../tmp/masonry-wall-timing.txt";

    private static final int BUILDS = 5;

    private static final double NANOS_PER_MILLISECOND = 1.0e6;

    /**
     * Builds the big gable through the library graph five times and writes the fastest build.
     *
     * @throws Exception when the graph cannot be built or the report written
     */
    @Test
    void timesTheLibraryWall() throws Exception {
        Path file = Path.of(DEMO);
        String source = Files.readString(file).replace(SMALL_GABLE, BIG_GABLE);
        double best = Double.MAX_VALUE;
        int faces = 0;
        for (int build = 0; build < BUILDS; build++) {
            long start = System.nanoTime();
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(source, file);
            graph.executeGraphResult(graph.lastId(), PORT);
            best = Math.min(best, (System.nanoTime() - start) / NANOS_PER_MILLISECOND);
            faces = ((GeometryBundle) graph.getNodeOutput(RESULT_NODE, PORT)).mesh().faceCount();
        }
        assertTrue(faces > 0, "the wall has stones");
        Files.writeString(Path.of(REPORT), "30 m x 24 m gable, 4 openings, library graph: " + faces + " stone faces, best of " + BUILDS
                + " builds " + String.format("%.1f", best) + " ms\n");
    }
}
