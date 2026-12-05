package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * The quad cylinder node: every face is a quad, closed when capped, the default keeps its counts,
 * and an odd count is refused only when capped.
 */
class QuadCylinderMeshNodeTest {

    private static final int FIRST_SEGMENTS = 3;

    private static final int LAST_SEGMENTS = 12;

    private static final int LAST_CAP_RINGS = 3;

    private static final int DEFAULT_SEGMENTS = 8;

    private static final int DEFAULT_VERTICES = 50;

    private static final int DEFAULT_FACES = 48;

    private static final String GRAPH = "tube = quad_cylinder(segments=%d, rings=%d, cap_rings=%d)\n";

    private static final String GEOMETRY = "geometry";

    private static MeshTopology build(int segments, int rings, int capRings) throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(GRAPH.formatted(segments, rings, capRings));
        return runtime.executeGraphToMesh("tube", GEOMETRY);
    }

    @Test
    void everyBuildableCountIsAllQuadsClosedWhenCapped() throws Exception {
        int rings = 2;
        for (int segments = FIRST_SEGMENTS; segments <= LAST_SEGMENTS; segments++) {
            int lastCapRings = segments % 2 == 0 ? LAST_CAP_RINGS : 0;
            for (int capRings = 0; capRings <= lastCapRings; capRings++) {
                String label = "segments=" + segments + " cap_rings=" + capRings;
                MeshTopology mesh = build(segments, rings, capRings);
                for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
                    assertEquals(4, mesh.faceVertexCount(mesh.faceIdAt(activeFace)),
                            label + " has a face that is not a quad");
                }
                int boundaryEdges = mesh.boundaryEdgeCount();
                if (capRings > 0) {
                    assertEquals(0, boundaryEdges, label + " is not closed");
                } else {
                    assertEquals(2 * segments, boundaryEdges, label + " should leave its two end rings open");
                }
            }
        }
    }

    @Test
    void theDefaultKeepsItsCounts() throws Exception {
        MeshTopology mesh = build(DEFAULT_SEGMENTS, 1, 2);
        assertEquals(DEFAULT_VERTICES, mesh.vertexCount());
        assertEquals(DEFAULT_FACES, mesh.faceCount());
    }

    @Test
    void oddCountsAreRefusedWithTheParityReason() {
        IntStream.of(5, 7, 9, 11).forEach(segments -> {
            Exception refusal = assertThrows(Exception.class, () -> build(segments, 1, 2));
            assertTrue(refusal.getMessage().contains("segments=" + segments)
                    && refusal.getMessage().contains("even"), refusal.getMessage());
        });
    }
}
