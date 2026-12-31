package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.RepeatedTest;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.geometry.mesh.quadlayout.embedding.ArcNetwork;
import ixdar.nodegraph.nodes.curve.ProfileLoftNode;

/** Times a synthetic carrier with paired and planar profiles and mirrored branches. */
public final class ProfileLoftBenchmark {
    private static final int SAMPLES = 20;
    private static final int BUILDS = 3;
    private static final Path MODEL = Path.of("test/resources/dsl/profile_carrier.dsl");
    private static final String CAGE = "cage";
    private static final String GEOMETRY = "geometry";

    /** Initialize the node registry and loft kernels on a coarse grid before timing fresh graphs.
     * @throws Exception if the model cannot be evaluated
     */
    @BeforeAll
    static void warmUp() throws Exception {
        String coarse = Files.readString(MODEL).replace("samples=" + SAMPLES, "samples=4");
        NodeGraphRuntime.fromSource(coarse, MODEL).executeGraphResult(CAGE, GEOMETRY);
    }

    /**
     * Evaluate a fresh graph per run and check that the patches retain the full grid.
     *
     * @throws Exception if the fixture cannot be read or built
     */
    @RepeatedTest(BUILDS)
    public void buildGuidedLoft() throws Exception {
        var graph = NodeGraphRuntime.fromSource(Files.readString(MODEL), MODEL);
        var loft = (GeometryBundle) graph.executeGraphResult(CAGE, GEOMETRY);
        var network = (ArcNetwork) loft.slots().get(ProfileLoftNode.PATCH_NETWORK);
        assertEquals(network.patches.size() * SAMPLES * SAMPLES, loft.mesh().faceCount());
    }
}
