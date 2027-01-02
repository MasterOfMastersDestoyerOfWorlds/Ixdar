package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/** Compares a collection of overlapping closed solids against explicit binary unions. */
public class BatchUnionTest {
    private static final String RESULT = "final";
    private static final String PORT = "geometry";
    private static final int LEAVES = 8;
    private static final int RUNS = 5;
    private static final double VOLUME_ERROR = 1e-5;

    /**
     * Times the same graph prefix with sequential, balanced and spatially grouped unions.
     *
     * @throws Exception when a graph fails or its timing report cannot be saved
     */
    @Test
    @Timeout(10)
    void repeatedLeaves() throws Exception {
        String fixture = Files.readString(Path.of("src/main/resources/dsl/fixtures/batch_union.dsl"));
        String batch = fixture.substring(0, fixture.indexOf("stock ="))
                + fixture.substring(fixture.indexOf("final =")).replace("stock.geometry", "leaves.geometry");
        String prefix = batch.substring(0, batch.indexOf("pair_a ="));
        String sequential = prefix + """
                one = mesh_boolean(mesh_a=left.geometry, mesh_b=second.geometry, operation="UNION")
                two = mesh_boolean(mesh_a=one.geometry, mesh_b=third.geometry, operation="UNION")
                three = mesh_boolean(mesh_a=two.geometry, mesh_b=fourth.geometry, operation="UNION")
                four = mesh_boolean(mesh_a=three.geometry, mesh_b=fifth.geometry, operation="UNION")
                five = mesh_boolean(mesh_a=four.geometry, mesh_b=sixth.geometry, operation="UNION")
                six = mesh_boolean(mesh_a=five.geometry, mesh_b=seventh.geometry, operation="UNION")
                final = mesh_boolean(mesh_a=six.geometry, mesh_b=right.geometry, operation="UNION")
                """;
        String assignment = RESULT + " =";
        String balanced = batch.substring(0, batch.indexOf(assignment))
                .replace("leaves =", assignment).replace("join_geometry(a=", "mesh_boolean(operation=\"UNION\", mesh_a=")
                .replace(", b=", ", mesh_b=");
        String[] graphs = {sequential, balanced, batch};
        long[] fastest = new long[graphs.length];
        Arrays.fill(fastest, Long.MAX_VALUE);
        double expectedVolume = 0;
        for (int run = 0; run <= RUNS; run++) {
            for (int variant = 0; variant < graphs.length; variant++) {
                long start = System.nanoTime();
                NodeGraphRuntime graph = NodeGraphRuntime.fromSource(graphs[variant]);
                graph.executeGraphResult(RESULT, PORT);
                GeometryBundle result = (GeometryBundle) graph.getNodeOutput(RESULT, PORT);
                if (run > 0) {
                    fastest[variant] = Math.min(fastest[variant], System.nanoTime() - start);
                }
                HalfEdgeMesh mesh = (HalfEdgeMesh) result.mesh();
                MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
                analysis.analyze(mesh);
                assertEquals(2, analysis.shellCount);
                assertEquals(0, mesh.boundaryEdgeCount());
                assertEquals(0, analysis.nonManifoldEdgeCount);
                assertEquals(0, analysis.unorientedEdgeCount);
                if (variant == 0) {
                    expectedVolume = mesh.signedVolume();
                    assertTrue(expectedVolume > 0);
                }
                assertEquals(expectedVolume, mesh.signedVolume(), VOLUME_ERROR);
                if (variant == graphs.length - 1) {
                    MeshLabels labels = MeshLabels.of(result);
                    assertEquals(LEAVES, labels.names.size());
                    for (String name : labels.names) {
                        boolean[] mask = labels.vertexMask(name, mesh);
                        int selected = 0;
                        for (boolean tagged : mask) {
                            selected += tagged ? 1 : 0;
                        }
                        assertTrue(selected > 0 && selected < mesh.vertexCount());
                    }
                    int[] sources = mesh.faceLayers[mesh.faceLayer(HalfEdgeMesh.SOURCE_OPERAND)];
                    assertEquals(LEAVES, Arrays.stream(sources, 0, mesh.faceCount()).distinct().count());
                }
            }
        }
        Files.writeString(Path.of("../tmp/leaves.txt"), "Sequential, balanced, batch (best ns after warmup) "
                + Arrays.toString(fastest) + " volume " + expectedVolume);
    }

    @Test
    @Timeout(10)
    void joinedShells() throws Exception {
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource("""
                a = icosphere(radius=1.0, subdivisions=2)
                b = transform_geometry(geometry=a.mesh, translation=<1.0, 0.0, 0.0>)
                both = join_geometry(a=a.mesh, b=b.geometry)
                final = mesh_boolean(mesh_a=both.geometry, operation="BATCH_UNION")
                """);
        graph.executeGraphResult(RESULT, PORT);
        MeshTopology mesh = ((GeometryBundle) graph.getNodeOutput(RESULT, PORT)).mesh();
        assertEquals(2, mesh.vertexCount() - mesh.edgeCount() + mesh.faceCount());
    }
}
