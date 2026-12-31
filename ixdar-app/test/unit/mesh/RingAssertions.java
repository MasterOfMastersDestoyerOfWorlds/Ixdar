package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ixdar.geometry.mesh.data.representation.MeshTopology;

/** Checks on authored rings shared by synthetic meshes and real scans. */
public final class RingAssertions {
    private RingAssertions() {
    }

    /** Follow every marked edge around one cycle, rejecting branches and disconnected loops.
     *
     * @param mesh the surface carrying the ring
     * @param flags edge marks in edge ID order
     * @param label the ring being checked
     */
    public static void assertClosed(MeshTopology mesh, boolean[] flags, String label) {
        Map<Integer, List<Integer>> neighbours = new HashMap<>();
        for (int edge = 0; edge < flags.length; edge++) {
            if (flags[edge]) {
                int half = mesh.edgeHalfEdge(edge);
                int a = mesh.halfEdgeVertex(half);
                int b = mesh.halfEdgeEndVertex(half);
                neighbours.computeIfAbsent(a, ignored -> new ArrayList<>()).add(b);
                neighbours.computeIfAbsent(b, ignored -> new ArrayList<>()).add(a);
            }
        }
        assertTrue(neighbours.size() >= 3, label);
        int start = neighbours.keySet().iterator().next();
        int current = start;
        int previous = -1;
        do {
            List<Integer> next = neighbours.remove(current);
            assertEquals(2, next.size(), label + " at vertex " + current);
            int destination = next.getFirst() == previous ? next.getLast() : next.getFirst();
            previous = current;
            current = destination;
        } while (current != start);
        assertTrue(neighbours.isEmpty(), label);
    }
}
