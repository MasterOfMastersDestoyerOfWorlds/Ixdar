package benchmark;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Times loading the layered outfit (cloth_outfit_layers.dsl: the mannequin, three garments worn over one another
 * and the cloak, each draped by cloth_drape) from DSL source to mesh: the best of three builds, each parsing and
 * running the whole graph, written to tmp/cloth-outfit-load-timing.txt.
 */
public final class ClothOutfitLoadBenchmark {

    private static final String DEMO = "src/main/resources/dsl/cloth_outfit_layers.dsl";

    private static final String RESULT_NODE = "layers";

    private static final String PORT = "geometry";

    private static final String REPORT = "../tmp/cloth-outfit-load-timing.txt";

    private static final int BUILDS = 3;

    private static final double NANOS_PER_MILLISECOND = 1.0e6;

    /**
     * Builds the layered outfit three times and writes the fastest build.
     *
     * @throws Exception when the graph cannot be built or the report written
     */
    @Test
    void timesTheLayeredOutfitLoad() throws Exception {
        Path file = Path.of(DEMO);
        String source = Files.readString(file);
        double best = Double.MAX_VALUE;
        int faces = 0;
        for (int build = 0; build < BUILDS; build++) {
            long start = System.nanoTime();
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(source, file);
            graph.executeGraphResult(graph.lastId(), PORT);
            best = Math.min(best, (System.nanoTime() - start) / NANOS_PER_MILLISECOND);
            faces = ((GeometryBundle) graph.getNodeOutput(RESULT_NODE, PORT)).mesh().faceCount();
        }
        assertTrue(faces > 0, "the outfit has faces");
        Files.writeString(Path.of(REPORT), "layered outfit: " + faces + " faces, best of " + BUILDS + " builds "
                + String.format("%.1f", best) + " ms\n");
    }
}
