package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.numeric.graph.UnionFind;

/**
 * MESH-126, the incident: a wall whose stones are joined to the slab they pass through cuts to the
 * same single solid as the wall united with the slab first, with no inverted sliver.
 */
public final class MeshBooleanOverlappingOperandTest {

    private static final String[] FIXTURES = {"test/resources/benchmark/stone_joint_overlapping_operand.dsl",
        "test/resources/benchmark/stone_joint_circle_cut.dsl"};

    private static final String RESULT_NODE = "final";

    private static final String PORT = "geometry";

    private static final int CORNERS = HalfEdgeMesh.TRIANGLE_CORNERS;

    private static final double TETRAHEDRON = 6.0;

    private static final double SAME_VOLUME = 1e-6;

    /**
     * The three-line repro with the original join (first fixture), which on master cuts to a
     * zero-volume inverted sliver, cuts to one shell of positive volume, the volume the wall united
     * first (second fixture) cuts to. Volumes are summed in double about each edge-connected shell's
     * first vertex.
     *
     * @throws Exception when a fixture cannot be built
     */
    @Test
    void aWallJoinedToTheSlabItPenetratesCutsLikeTheUnitedWall() throws Exception {
        double[] volume = new double[FIXTURES.length];
        for (int fixture = 0; fixture < FIXTURES.length; fixture++) {
            Path file = Path.of(FIXTURES[fixture]);
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(Files.readString(file), file);
            graph.executeGraphResult(RESULT_NODE, PORT);
            MeshTopology mesh = ((GeometryBundle) graph.getNodeOutput(RESULT_NODE, PORT)).mesh();
            int[] corners = mesh.triangulate(TriangulationRule.FAN, null);
            int triangles = corners.length / CORNERS;
            int[] parent = UnionFind.singletons(triangles);
            Map<Long, Integer> edgeOwner = new HashMap<>();
            long bound = mesh.vertexIdBound();
            for (int triangle = 0; triangle < triangles; triangle++) {
                for (int corner = 0; corner < CORNERS; corner++) {
                    long from = corners[triangle * CORNERS + corner];
                    long to = corners[triangle * CORNERS + (corner + 1) % CORNERS];
                    Integer other = edgeOwner.putIfAbsent(Math.min(from, to) * bound + Math.max(from, to), triangle);
                    if (other != null) {
                        UnionFind.union(parent, triangle, other);
                    }
                }
            }
            Map<Integer, Double> volumeOfShell = new HashMap<>();
            Map<Integer, Vector3f> originOfShell = new HashMap<>();
            Vector3f[] point = {new Vector3f(), new Vector3f(), new Vector3f()};
            for (int triangle = 0; triangle < triangles; triangle++) {
                int shell = UnionFind.find(parent, triangle);
                for (int corner = 0; corner < CORNERS; corner++) {
                    mesh.vertexPosition(corners[triangle * CORNERS + corner], point[corner]);
                }
                Vector3f origin = originOfShell.computeIfAbsent(shell, key -> new Vector3f(point[0]));
                Vector3d[] relative = new Vector3d[CORNERS];
                for (int corner = 0; corner < CORNERS; corner++) {
                    relative[corner] = new Vector3d(point[corner]).sub(origin.x, origin.y, origin.z);
                }
                double tripleProduct = relative[0].dot(new Vector3d(relative[1]).cross(relative[2]));
                volumeOfShell.merge(shell, tripleProduct / TETRAHEDRON, Double::sum);
            }
            assertEquals(1, volumeOfShell.size(), FIXTURES[fixture] + " cuts to one shell: " + volumeOfShell.values());
            volume[fixture] = volumeOfShell.values().iterator().next();
            assertTrue(volume[fixture] > 0, FIXTURES[fixture] + " cuts to a positive volume");
        }
        assertEquals(volume[1], volume[0], SAME_VOLUME, "the joined and the united wall hold the same solid");
    }
}
