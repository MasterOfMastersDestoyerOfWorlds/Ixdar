package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.VertexAdjacency;
import ixdar.geometry.mesh.data.representation.TriangleView;

/** The neighbour sequence determines floating point sums and tie breaks on surface walks. */
class VertexAdjacencyTest {
    @Test
    void fanDiagonalsBelongOnlyToTriangleAdjacency() {
        ArrayMesh mesh = new ArrayMesh(new PackedPoints(5), null,
                new int[] {0, 1, 2, 3, 3, 2, 4}, new int[] {4, 3});
        assertEquals(MeshTopology.NONE, mesh.edgeBetween(0, 2));
        VertexAdjacency original = mesh.vertexAdjacency();
        assertArrayEquals(new int[] {1, 3}, row(original, 0));
        TriangleView view = mesh.readTriangles(null);
        VertexAdjacency rings = view.vertexAdjacency();
        assertSame(rings, view.vertexAdjacency());
        assertArrayEquals(new int[] {1, 2, 3}, row(rings, 0));
        assertArrayEquals(new float[] {1.5f, 1f, 2f, 2.25f, 3f}, rings.smoothScalar(new float[] {0, 1, 2, 3, 4}, 1));
    }

    @Test
    void editedVerticesLeaveEmptyRowsWithoutRenumbering() {
        HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocateMixed(new PackedPoints(4),
                new int[] {3, 3}, new int[] {0, 1, 2, 0, 2, 3});
        mesh.removeFace(0);
        mesh.removeVertex(1);
        VertexAdjacency rings = mesh.readTriangles(null).vertexAdjacency();
        assertArrayEquals(new int[] {2, 3}, row(rings, 0));
        assertArrayEquals(new int[0], row(rings, 1));
        assertArrayEquals(new int[] {0, 3}, row(rings, 2));
        assertArrayEquals(new int[] {0, 2}, row(rings, 3));
        assertEquals(6, rings.end(3));
    }

    @Test
    void nonManifoldAndDegenerateFacesPreserveCornerInsertionOrder() {
        int[] triangles = {0, 1, 2, 1, 0, 3, 0, 1, 4, 2, 2, 1, 0, 1, 2, 8, 0, 16, 24, 32, 0};
        int bound = Arrays.stream(triangles).max().orElseThrow() + 1;
        VertexAdjacency rings = new ArrayMesh(new PackedPoints(bound), null, triangles, 3).vertexAdjacency();
        for (int vertex = 0; vertex < bound; vertex++) {
            Set<Integer> expected = new HashSet<>(VertexAdjacency.NEIGHBOUR_SET_ORDER_FIXING_CAPACITY);
            for (int face = 0; face < triangles.length; face += 3) {
                for (int corner = 0; corner < 3; corner++) {
                    if (triangles[face + corner] == vertex) {
                        for (int side = 0; side < 3; side++) {
                            if (side != corner) expected.add(triangles[face + side]);
                        }
                    }
                }
            }
            assertArrayEquals(expected.stream().mapToInt(Integer::intValue).toArray(),
                    row(rings, vertex));
        }
        assertEquals(0, new TriangleView(new PackedPoints(0), new int[0]).vertexAdjacency().start(0));
    }

    private static int[] row(VertexAdjacency adjacency, int vertex) {
        return IntStream.range(adjacency.start(vertex), adjacency.end(vertex)).map(adjacency::vertexAt).toArray();
    }
}
