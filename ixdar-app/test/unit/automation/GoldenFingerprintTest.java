package unit.automation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

import ixdar.automation.Snapshot;
import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.nodes.selection.SplineCutNode;
import ixdar.nodegraph.nodes.selection.SplineRingNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import unit.mesh.RingAssertions;

/**
 * Real scans retain their topology and named rings even when a route moves on the surface.
 */
class GoldenFingerprintTest {

    private static final String GEOMETRY = "geometry";

    private static final String RESOURCES = "src/main/resources/";

    private static final String CRAWFISH_SCANS = "dsl/crawfish";

    private static final List<String> FIXTURE_SCANS = List.of(
            "dsl/fixtures/crawfish_rings.dsl",
            "test/resources/quadlayout/figure_8/fertility_rings.dsl");

    /**
     * The ring graphs over the scans: the fixtures' and one per segmented crawfish scan.
     *
     * @throws IOException when the scan graph folder cannot be listed
     * @return one test per graph
     */
    @Tag("heavy")
    @Tag("mesh")
    @TestFactory
    Stream<DynamicTest> scanGraphsPreserveTopologyAndAuthoredRings() throws IOException {
        List<String> graphs = new ArrayList<>(FIXTURE_SCANS);
        try (Stream<Path> files = Files.list(Path.of(RESOURCES + CRAWFISH_SCANS))) {
            files.map(file -> CRAWFISH_SCANS + "/" + file.getFileName())
                    .filter(graph -> graph.endsWith(Snapshot.GRAPH_SUFFIX))
                    .sorted()
                    .forEach(graphs::add);
        }
        return graphs.stream().map(graph -> dynamicTest(graph, () -> {
            var run = NodeGraphRuntime.executeResource(graph, Map.of());
            var bundle = (GeometryBundle) run.getNodeOutput(run.lastId(), GEOMETRY);
            MeshTopology mesh = bundle.mesh();
            assertTrue(mesh.faceCount() > 0);
            assertEquals(mesh.faceCount(), mesh.triangleCount());
            assertEquals(0, mesh.boundaryEdgeCount());
            assertEquals(3 * mesh.faceCount(), 2 * mesh.edgeCount());
            boolean repaired = run.node("repaired") != null;
            var original = (GeometryBundle) run.getNodeOutput(repaired ? "repaired" : "carrier", GEOMETRY);
            assertEquals(original.mesh().vertexCount(), mesh.vertexCount());
            assertEquals(original.mesh().edgeCount(), mesh.edgeCount());
            assertEquals(original.mesh().faceCount(), mesh.faceCount());
            Set<String> labels = new HashSet<>();
            if (repaired) {
                labels.add("open_boundary");
                boolean[] open = EdgeMarks.bools(bundle, "open_boundary");
                assertTrue(Arrays.equals(new boolean[open.length], open));
            }
            for (var statement : run.topLevelStatements()) {
                if (statement.node instanceof SplineRingNode || statement.node instanceof SplineCutNode) {
                    String label = statement.nodeAssignmentId();
                    assertTrue(labels.add(label), label);
                    boolean[] flags = EdgeMarks.bools(bundle, label);
                    if (statement.node instanceof SplineRingNode) {
                        RingAssertions.assertClosed(mesh, flags, label);
                    } else {
                        assertFalse(Arrays.equals(new boolean[flags.length], flags), label);
                    }
                }
            }
            int expectedLabels = switch (Path.of(graph).getFileName().toString()) {
                case "crawfish_rings.dsl" -> 103;
                case "fertility_rings.dsl" -> 13;
                case "IMG_4110.dsl" -> 73;
                case "IMG_4111.dsl" -> 95;
                case "IMG_4112.dsl" -> 46;
                default -> 1;
            };
            assertEquals(expectedLabels, labels.size(), graph);
            var marks = (Map<?, ?>) bundle.slots().get(EdgeMarks.SLOT);
            assertEquals(labels, marks.keySet(), graph);
        }));
    }
}
