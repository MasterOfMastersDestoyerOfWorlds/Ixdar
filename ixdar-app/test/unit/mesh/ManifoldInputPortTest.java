package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.InvalidMeshTopologyException;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.nodes.data.SurfaceMetricNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Indexed surfaces must satisfy manifold readers while concrete half-edge ports retain their guard.
 */
class ManifoldInputPortTest {

    private static final String GRAPH = """
            carrier = cube()
            surface = surface_metric(geometry=carrier.mesh)
            """;

    private static final String SURFACE = "surface";

    private static final String METRIC_NODE = "surface_metric";

    private static final String CROSS_FIELD = "cross_field";

    private static final String WAIST = "waist";

    private static final String SELECTION = "selection";

    private static final String SURFACE_GEOMETRY = SURFACE + "." + SurfaceMetricNode.GEOMETRY.name;

    private static final int[] TRIANGLE_CORNERS = { 0, 1, 2 };

    @Test
    void indexedMeshOnAConcretePortIsRefusedNamingTheNode() {
        PackedPoints positions = new PackedPoints(3);
        positions.set(1, 1f, 0f, 0f);
        positions.set(2, 0f, 1f, 0f);
        ArrayMesh indexed = new ArrayMesh(positions, null, TRIANGLE_CORNERS, HalfEdgeMesh.TRIANGLE_CORNERS);
        InvalidMeshTopologyException refused = assertThrows(InvalidMeshTopologyException.class,
                () -> NodeGraphRuntime.fromSource(GRAPH.replace(METRIC_NODE, CROSS_FIELD))
                        .executeGraphResult(SURFACE, "geometry",
                        Map.of(SURFACE_GEOMETRY, GeometryBundle.ofMesh(indexed))));
        assertEquals(CROSS_FIELD + NodeGraphRuntime.NEEDS_HALF_EDGE_MESH, refused.getMessage());
    }

    @Test
    void manifoldReaderRejectsInvalidSidesAndDisconnectedVertexFans() {
        for (int[] faces : new int[][] {
                { 0, 0, 1 },
                { 0, 1, 2, 0, 1, 3 },
                { 0, 1, 2, 1, 0, 3, 0, 1, 4 },
                { 0, 1, 2, 0, 3, 4 },
                { 0, 1, 2, 2, 1, 3, 0, 2, 3, 1, 0, 3, 0, 4, 5 } }) {
            ArrayMesh indexed = new ArrayMesh(new PackedPoints(6), null, faces, HalfEdgeMesh.TRIANGLE_CORNERS);
            InvalidMeshTopologyException refused = assertThrows(InvalidMeshTopologyException.class,
                    () -> measure(indexed));
            assertEquals(METRIC_NODE + NodeGraphRuntime.NEEDS_MANIFOLD_MESH, refused.getMessage());
        }
    }

    @Test
    void activeIndexInvertsSparseEdgeIds() {
        HalfEdgeMesh edited = new HalfEdgeMesh();
        for (int i = 0; i < 4; i++) {
            edited.addVertex(i, 0f, 0f);
        }
        int deleted = edited.addEdge(0, 1);
        edited.addEdge(2, 3);
        edited.removeEdge(deleted);
        MeshTopology surface = edited;
        assertEquals(MeshTopology.NONE, surface.activeEdgeIndexOf(deleted));
        assertEquals(0, surface.activeEdgeIndexOf(surface.edgeIdAt(0)));
    }

    @Test
    void indexedRingSelectionMatchesHalfEdges() throws Exception {
        String graph = GRAPH + """
                waist = spline_ring(geometry=surface.geometry, metric=surface.metric, points="0,1,0; 1,0,0; 0,-1,0; -1,0,0", normal="0,0,1", label="waist")
                """;
        MeshTopology sphere = NodeGraphRuntime.fromSource("ball = icosphere(radius=1.0, subdivisions=2)")
                .executeGraphToMesh("ball", "mesh");
        ArrayMesh indexed = new ArrayMesh(sphere.packedPositions(null), null,
                sphere.triangulate(TriangulationRule.FAN, null), HalfEdgeMesh.TRIANGLE_CORNERS);
        BoolField expected = (BoolField) NodeGraphRuntime.fromSource(graph).executeGraphResult(WAIST,
                SELECTION, Map.of(SURFACE_GEOMETRY, GeometryBundle.ofMesh(sphere)));
        BoolField actual = (BoolField) NodeGraphRuntime.fromSource(graph).executeGraphResult(WAIST,
                SELECTION, Map.of(SURFACE_GEOMETRY, GeometryBundle.ofMesh(indexed)));
        assertArrayEquals(expected.data(), actual.data());
    }

    @Test
    void openTriangleHasTheSameBoundaryAndMetricInBothRepresentations() throws Exception {
        PackedPoints positions = new PackedPoints(3);
        positions.set(1, 1f, 0f, 0f);
        positions.set(2, 0f, 1f, 0f);
        HalfEdgeMesh surface = HalfEdgeMesh.buildFromIndexedMesh(positions, TRIANGLE_CORNERS);
        ArrayMesh indexed = new ArrayMesh(positions, null, TRIANGLE_CORNERS, HalfEdgeMesh.TRIANGLE_CORNERS);
        SurfaceMetric actual = measure(indexed);
        SurfaceMetric expected = measure(surface);
        assertNotNull(actual);
        assertArrayEquals(expected.vertexIsBoundary, actual.vertexIsBoundary);
        assertArrayEquals(expected.edgeLength, actual.edgeLength);
        assertArrayEquals(expected.sourceEdgeId, actual.sourceEdgeId);
        assertEquals(MeshTopology.NONE, indexed.activeEdgeIndexOf(indexed.edgeCount()));
        assertEquals(MeshTopology.NONE, indexed.activeEdgeIndexOf(MeshTopology.NONE));
    }

    /**
     * Evaluate the real graph port with the given surface in place of the carrier.
     *
     * @param mesh surface to measure
     * @return metric returned by the graph
     * @throws Exception when the graph rejects the input
     */
    private static SurfaceMetric measure(MeshTopology mesh) throws Exception {
        return (SurfaceMetric) NodeGraphRuntime.fromSource(GRAPH).executeGraphResult(SURFACE,
                SurfaceMetricNode.METRIC.name, Map.of(SURFACE_GEOMETRY, GeometryBundle.ofMesh(mesh)));
    }
}
