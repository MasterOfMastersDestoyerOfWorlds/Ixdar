package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleView;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * The repo graphs coons_cube and test_bridge execute headless through the path the mesh viewer's
 * model menu uses, and the mesh they produce answers every half-edge topology query.
 */
class GraphTopologyLoadTest {

    private static final String GEOMETRY_PORT = "geometry";

    private static final int SHARED_STRIP_EDGES = 7;

    private static final int READERS = 8;

    @Test
    void mixedFacesShareEdgesAndWrapCornersWithinEachPolygon() {
        PackedPoints points = new PackedPoints(5);
        points.set(0, 0, 0, 0);
        points.set(1, 1, 0, 0);
        points.set(2, 0, 1, 0);
        points.set(3, 0, -1, 0);
        points.set(4, 1, -1, 0);
        int[] corners = {0, 1, 2, 1, 0, 3, 4};
        ArrayMesh mesh = new ArrayMesh(points, null, corners, new int[] {3, 4});
        mesh.computeNormals();
        assertEquals(2, mesh.faceCount());
        assertEquals(4, mesh.faceHalfEdgeCount(1));
        assertEquals(6, mesh.faceHalfEdgeAt(1, 3));
        assertEquals(1f, mesh.vertexNormal(4, new Vector3f()).z);
        assertEquals(1f, mesh.faceNormal(1).z);
        assertEquals(6, mesh.edgeCount());
        assertEquals(3, mesh.halfEdgeTwin(0));
        assertEquals(3, mesh.halfEdgeNext(6));
        assertEquals(6, mesh.halfEdgePrev(3));
        assertEquals(1, mesh.halfEdgeFace(6));
        assertEquals(1, mesh.vertexFaceAt(4, 0));
        int shared = mesh.edgeBetween(0, 1);
        assertEquals(mesh.edgeBetween(1, 0), shared);
        assertEquals(0, mesh.edgeFace(shared, 0));
        assertEquals(1, mesh.edgeFace(shared, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> mesh.faceHalfEdgeAt(0, 3));
        assertThrows(IllegalArgumentException.class, () -> new ArrayMesh(points, null, corners, new int[] {3, 3}));
        assertThrows(IllegalArgumentException.class, () -> new ArrayMesh(points, null, corners, new int[] {3, 5}));
        assertThrows(IllegalArgumentException.class, () -> new ArrayMesh(points, null, corners, new int[] {2, 5}));
    }

    @Test
    void readViewsRetainOriginalIdsAndIsolateOwnedCopies() {
        PackedPoints points = PackedPoints.view(new float[] {
                0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0}, 0, PackedPoints.XYZ);
        int[] corners = {0, 1, 2, 0, 2, 3};
        ArrayMesh array = new ArrayMesh(points, null, corners, 3);
        HalfEdgeMesh editable = HalfEdgeMeshOps.bulkAllocateMixed(points.copy(), new int[] {3, 3}, corners.clone());
        for (MeshTopology mesh : new MeshTopology[] {array, editable}) {
            assertTrue(mesh.hasDenseTriangleFaces());
            int[] faces = new int[2];
            TriangleView view = mesh.readTriangles(faces);
            assertArrayEquals(new int[] {0, 1}, faces);
            assertEquals(corners.length, view.cornerCount());
            mesh.triangulate(TriangulationRule.FAN, null)[0] = 3;
            mesh.packedPositions(null).set(0, 9, 9, 9);
            assertEquals(0, view.vertexId(0));
            assertEquals(new Vector3f(), view.position(0, new Vector3f()));
            assertArrayEquals(new float[] {1f / 3, 1f / 6, 1f / 3, 1f / 6}, mesh.vertexAreas());
        }
        editable.removeFace(0);
        editable.removeVertex(1);
        assertFalse(editable.hasDenseTriangleFaces());
        int[] source = new int[1];
        TriangleView sparse = editable.readTriangles(source);
        assertEquals(1, source[0]);
        assertEquals(3, sparse.vertexId(2));
        assertEquals(3, sparse.cornerCount());
        int[] sizes = {0, -1};
        int[] indices = {0, 0, 0, -1};
        int[] remap = editable.activeIndexById();
        assertEquals(3, editable.copyFaceSizesInto(sizes));
        editable.copyFaceCornersInto(remap, sizes, indices);
        assertArrayEquals(new int[] {3, -1}, sizes);
        assertArrayEquals(new int[] {remap[0], remap[2], remap[3], -1}, indices);
        indices[0] = -1;
        assertEquals(0, editable.faceVertexAt(1, 0));
        assertEquals(editable.vertexPosition(3), sparse.position(sparse.vertexId(2), new Vector3f()));
        assertArrayEquals(new float[] {1f / 6, 1f / 6, 1f / 6}, editable.vertexAreas());
    }

    @Test
    void mixedFanPreservesPolygonAndTriangleOrder() {
        HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocateMixed(new PackedPoints(5), new int[] {4, 3},
                new int[] {0, 1, 2, 3, 3, 2, 4});
        int[] faces = new int[3];
        TriangleView view = mesh.readTriangles(faces);
        assertArrayEquals(new int[] {0, 0, 1}, faces);
        int[] fan = mesh.triangulate(TriangulationRule.FAN, null);
        assertEquals(fan.length, view.cornerCount());
        for (int corner = 0; corner < fan.length; corner++) {
            assertEquals(fan[corner], view.vertexId(corner));
        }
    }

    @Test
    void coonsCubeLoads() throws Exception {
        assertConnected(execute("dsl/coons_cube.dsl"));
    }

    @Test
    void testBridgeLoads() throws Exception {
        assertConnected(execute("dsl/test_bridge.dsl"));
    }

    @Test
    void arrayMeshBuildsItsEdgesOnFirstQuery() {
        ArrayMesh strip = twoQuadStrip();

        assertEquals(SHARED_STRIP_EDGES, strip.edgeCount(), "two quads sharing one edge");
        int sharedEdge = strip.faceEdgeAt(0, 1);
        assertEquals(sharedEdge, strip.faceEdgeAt(1, 3), "both quads name the same middle edge");
        assertFalse(strip.isBoundaryEdge(sharedEdge), "the middle edge has a twin");
        assertTrue(strip.isBoundaryEdge(strip.faceEdgeAt(0, 0)), "an outer edge has none");
        assertConnected(strip);
    }

    @Test
    void meshNeverAskedForEdgesNeverBuildsThem() throws Exception {
        ArrayMesh strip = twoQuadStrip();
        strip.computeNormals();
        strip.faceVertexAt(1, 3);
        strip.radius();
        assertNull(builtTopology(strip), "faces, normals and bounds need no edges");

        strip.faceEdgeAt(0, 0);
        assertNotNull(builtTopology(strip), "the first edge query builds");
    }

    @Test
    void incidentEdgesAreSeparateFromIncidentFaces() throws Exception {
        ArrayMesh strip = twoQuadStrip();
        Field edges = ArrayMesh.class.getDeclaredField("incidentEdges");
        edges.setAccessible(true);
        assertEquals(2, strip.vertexFaceCount(1));
        assertEquals(0, strip.vertexFaceAt(1, 0));
        assertEquals(1, strip.vertexFaceAt(1, 1));
        assertNull(edges.get(strip));
        assertEquals(strip.faceEdgeAt(0, 1), strip.edgeBetween(1, 4));
        assertEquals(strip.edgeBetween(1, 4), strip.edgeBetween(4, 1));
        assertEquals(MeshTopology.NONE, strip.edgeBetween(0, 2));
        assertNotNull(edges.get(strip));
        assertThrows(IndexOutOfBoundsException.class, () -> strip.vertexEdgeCount(strip.vertexCount()));
        assertThrows(IndexOutOfBoundsException.class, () -> strip.vertexEdgeAt(strip.vertexCount(), 0));
        assertThrows(IndexOutOfBoundsException.class, () -> strip.edgeBetween(strip.vertexCount(), 0));
        for (int vertex = 0; vertex < strip.vertexCount(); vertex++) {
            int prior = MeshTopology.NONE;
            for (int i = 0; i < strip.vertexEdgeCount(vertex); i++) {
                int edge = strip.vertexEdgeAt(vertex, i);
                assertTrue(edge > prior);
                assertEquals(edge, strip.edgeBetween(vertex, strip.edgeOtherVertex(edge, vertex)));
                prior = edge;
            }
        }
    }

    @Test
    void concurrentReadersSeeCompleteTables() throws Exception {
        ArrayMesh strip = twoQuadStrip();
        CyclicBarrier start = new CyclicBarrier(READERS);
        try (var pool = Executors.newFixedThreadPool(READERS)) {
            var queries = new ArrayList<Future<Object>>();
            for (int i = 0; i < READERS; i++) {
                queries.add(pool.submit(() -> {
                    start.await();
                    assertEquals(1, strip.edgeBetween(1, 4));
                    assertEquals(3, strip.vertexEdgeCount(1));
                    return builtTopology(strip);
                }));
            }
            for (Future<Object> query : queries) {
                Object built = query.get();
                assertSame(builtTopology(strip), built);
            }
        }
    }

    @Test
    void decodedFacesKeepIndicesAndPartialNormals() throws Exception {
        PackedPoints points = twoQuadStrip().positions;
        int[] corners = { 0, 1, 3 };
        PackedPoints normals = new PackedPoints(1);
        normals.set(0, 1, 0, 0);
        ArrayMesh mesh = ArrayMesh.fromDecoded(points, normals, corners, 3);
        assertSame(corners, mesh.faceIndices);
        assertSame(points, mesh.positions);
        assertEquals(new Vector3f(1, 0, 0), mesh.vertexNormal(0, new Vector3f()));
        assertEquals(new Vector3f(0, 0, 1), mesh.vertexNormal(1, new Vector3f()));
        assertNull(builtTopology(mesh));
        assertThrows(IllegalArgumentException.class,
                () -> ArrayMesh.fromDecoded(points, null, new int[] {0, 1, -1}, 3));
        assertThrows(IllegalArgumentException.class,
                () -> ArrayMesh.fromDecoded(points, null, corners, 0));
        ArrayMesh crowded = ArrayMesh.fromDecoded(points, null, new int[] {0, 1, 2, 1, 0, 3, 0, 1, 4}, 3);
        assertEquals(3, crowded.halfEdgeTwin(0));
        assertEquals(0, crowded.halfEdgeTwin(3));
        assertEquals(MeshTopology.NONE, crowded.halfEdgeTwin(6));
    }

    private static ArrayMesh twoQuadStrip() {
        PackedPoints positions = new PackedPoints();
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 3; column++) {
                positions.append(column, row, 0);
            }
        }
        return new ArrayMesh(positions, null, new int[] {0, 1, 4, 3, 1, 2, 5, 4}, 4);
    }

    private static Object builtTopology(ArrayMesh mesh) throws ReflectiveOperationException {
        Field holder = ArrayMesh.class.getDeclaredField("topology");
        holder.setAccessible(true);
        return holder.get(mesh);
    }

    private static MeshTopology execute(String dslPath) throws Exception {
        String source = new String(GraphTopologyLoadTest.class.getClassLoader().getResourceAsStream(dslPath)
                .readAllBytes(), StandardCharsets.UTF_8);
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(source);
        MeshTopology mesh = runtime.executeGraphToMesh(runtime.lastId(), GEOMETRY_PORT);
        assertNotNull(mesh, dslPath + " produced no mesh");
        return mesh;
    }

    private static void assertConnected(MeshTopology mesh) {
        assertTrue(mesh.faceCount() > 0, "mesh has faces");
        assertTrue(mesh.edgeCount() > 0, "mesh has edges");
        for (int activeHalfEdge = 0; activeHalfEdge < mesh.halfEdgeCount(); activeHalfEdge++) {
            int halfEdgeId = mesh.halfEdgeIdAt(activeHalfEdge);
            assertTrue(mesh.hasEdge(mesh.halfEdgeEdge(halfEdgeId)), "half-edge " + halfEdgeId + " has an edge");
        }
    }
}
