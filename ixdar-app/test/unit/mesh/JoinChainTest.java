package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.ops.MeshAppend;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh;
import benchmark.JoinGeometryChainBenchmark;

/**
 * A chain of join_geometry calls, which now builds its mesh once when read, gives the same mesh
 * and slots as joining eagerly two at a time, the way every join copied before.
 */
class JoinChainTest {

    private static final int PARTS = 12;

    private static final int STRIP_VERTICES = 6;

    private static final int ROW = 3;

    private static final String TAG = "t";

    private static final String CREASE = "crease";

    private static PackedPoints stripPoints(int index) {
        return GeometryFixtures.strip(ROW, 2f * index);
    }

    @Test
    void assembledNormalsKeepAreaWeightsUntilExplicitRecomputation() {
        PackedPoints points = stripPoints(0);
        points.set(ROW, 0f, 0f, 2f);
        int[] corners = {0, 1, 4, 0, ROW, 1};
        ArrayMesh mesh = ArrayMesh.assembled(points, corners, 3);
        assertEquals(new Vector3f(0, 2, 1).normalize(), mesh.vertexNormal(0, new Vector3f()));
        assertEquals(1f, mesh.faceNormalAtActiveIndex(1, new Vector3f()).y);
        mesh.computeNormals();
        ArrayMesh explicit = ArrayMesh.assembled(points, corners, 3);
        explicit.computeNormals();
        Vector3f expected = new Vector3f(0, 1, 1).normalize();
        assertEquals(expected, mesh.vertexNormal(0, new Vector3f()));
        assertEquals(expected, explicit.vertexNormal(0, new Vector3f()));
    }

    @Test
    void mixedPackedJoinPreservesOrderAcrossRepeatedJoins() {
        int[] face = {0, 1, 4};
        ArrayMesh triangle = new ArrayMesh(stripPoints(0), null, face, 3);
        HalfEdgeMesh quad = HalfEdgeMeshOps.bulkAllocateMixed(stripPoints(1), new int[] {4}, new int[] {0, 1, 4, ROW});
        ArrayMesh pair = assertInstanceOf(ArrayMesh.class, MeshAppend.join(triangle, quad));
        ArrayMesh joined = assertInstanceOf(ArrayMesh.class, MeshAppend.join(pair, triangle));
        assertArrayEquals(new int[] {0, 1, 4, 6, 7, 10, 9, 12, 13, 16}, joined.faceIndices);
        assertEquals(4, joined.faceVertexCount(1));
        assertEquals(3, joined.faceVertexCount(2));
        assertEquals(1f, joined.faceNormal(1).z);
        assertEquals(1f, joined.vertexNormal(9, new Vector3f()).z);
        assertEquals(2, joined.edgeFace(joined.edgeBetween(12, 13), 0));
        assertEquals(MeshTopology.NONE, joined.edgeFace(joined.edgeBetween(6, 9), 1));
    }

    @Test
    void packedJoinMatchesRebuildAcrossBoundariesAndAnEditedPart() {
        int[] quads = {0, 1, 4, ROW, 1, 2, 5, 4};
        HalfEdgeMesh strip = HalfEdgeMeshOps.bulkAllocateMixed(stripPoints(0), new int[] {4, 4}, quads);
        HalfEdgeMesh edited = HalfEdgeMeshOps.bulkAllocateMixed(stripPoints(1), new int[] {4, 4}, quads);
        edited.removeFace(0);
        HalfEdgeMesh triangle = HalfEdgeMeshOps.bulkAllocateMixed(stripPoints(2),
                new int[] {3}, new int[] {0, 1, ROW});
        List<MeshTopology> parts = List.of(strip, edited, triangle);
        HalfEdgeMesh joined = (HalfEdgeMesh) MeshAppend.join(parts);
        PackedPoints positions = joined.packedPositions(null);
        assertNotNull(HalfEdgeMesh.copyBulkTopology(parts, positions));
        HalfEdgeMesh rebuilt = HalfEdgeMeshOps.bulkAllocateMixed(positions, new int[] {4, 4, 4, 3},
                new int[] {0, 1, 4, ROW, 1, 2, 5, 4, 7, 8, 11, 10, 12, 13, 15});
        assertArrayEquals(rebuilt.vertexOutgoing, joined.vertexOutgoing);
        assertArrayEquals(rebuilt.edgeHalfEdge, joined.edgeHalfEdge);
        assertArrayEquals(rebuilt.faceHalfEdge, joined.faceHalfEdge);
        assertArrayEquals(rebuilt.halfEdgeTwin, joined.halfEdgeTwin);
        assertArrayEquals(rebuilt.halfEdgeNext, joined.halfEdgeNext);
        assertArrayEquals(rebuilt.halfEdgePrev, joined.halfEdgePrev);
        assertArrayEquals(rebuilt.halfEdgeVertex, joined.halfEdgeVertex);
        assertArrayEquals(rebuilt.halfEdgeFace, joined.halfEdgeFace);
        assertArrayEquals(rebuilt.halfEdgeEdge, joined.halfEdgeEdge);
        var expected = List.of(rebuilt.vertexOutgoingHalfEdges, rebuilt.vertexEdges, rebuilt.vertexFaces,
                rebuilt.faceHalfEdges, rebuilt.faceVertices, rebuilt.faceEdges);
        var actual = List.of(joined.vertexOutgoingHalfEdges, joined.vertexEdges, joined.vertexFaces,
                joined.faceHalfEdges, joined.faceVertices, joined.faceEdges);
        for (int i = 0; i < expected.size(); i++) {
            assertArrayEquals(expected.get(i).packedStart, actual.get(i).packedStart);
            assertArrayEquals(expected.get(i).packedValues, actual.get(i).packedValues);
        }
        assertEquals(1, joined.faceLayers[joined.faceLayer(HalfEdgeMesh.SOURCE_FACE)][2]);
        joined.removeFace(0);
        assertEquals(2, strip.faceCount());
        assertArrayEquals(quads, strip.faceVertices.packedValues);
        strip.ensureVertexCapacity(STRIP_VERTICES + 1);
        HalfEdgeMesh expanded = (HalfEdgeMesh) MeshAppend.join(strip, triangle);
        assertEquals(STRIP_VERTICES * 2, expanded.vertexOutgoing.length);
        assertEquals(STRIP_VERTICES, expanded.faceVertexAt(2, 0));
    }

    @Test
    void aDeferredChainMatchesTheEagerPairwiseChain() {
        List<GeometryBundle> parts = new ArrayList<>();
        for (int index = 0; index < PARTS; index++) {
            PackedPoints positions = stripPoints(index);
            HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocate(positions,
                    new int[] {0, 1, 4, ROW, 1, 2, 5, 4}, ExtractedQuadMesh.QUAD_CORNERS);
            mesh.computeNormals();
            GeometryBundle bundle = GeometryBundle.ofMesh(mesh);
            if (index % 2 == 0) {
                boolean[] tagged = new boolean[mesh.faceCount()];
                tagged[index / 2 % mesh.faceCount()] = true;
                MeshLabels tags = new MeshLabels(mesh.faceIdBound());
                tags.putActiveFaces(TAG, mesh, tagged);
                boolean[] crease = new boolean[mesh.edgeIdBound()];
                crease[mesh.edgeBetween(0, 1)] = true;
                bundle = EdgeMarks.with(bundle.withSlot(MeshLabels.SLOT, tags), CREASE, crease);
            }
            parts.add(bundle);
        }

        GeometryBundle deferred = JoinGeometryChainBenchmark.joinChain(parts);
        GeometryBundle eager = parts.get(0);
        for (int part = 1; part < PARTS; part++) {
            eager = SlotCarry.carry(List.of(eager, parts.get(part)),
                    GeometryBundle.ofMesh(MeshAppend.join(eager.mesh(), parts.get(part).mesh())));
        }

        MeshTopology got = deferred.mesh();
        MeshTopology want = eager.mesh();
        assertEquals(want.vertexCount(), got.vertexCount(), "vertex count");
        assertEquals(want.faceCount(), got.faceCount(), "face count");
        Vector3f gotPosition = new Vector3f();
        Vector3f wantPosition = new Vector3f();
        for (int active = 0; active < want.vertexCount(); active++) {
            assertEquals(want.vertexIdAt(active), got.vertexIdAt(active), "vertex id order");
            assertEquals(want.vertexPosition(want.vertexIdAt(active), wantPosition),
                    got.vertexPosition(got.vertexIdAt(active), gotPosition), "vertex position");
        }
        for (int active = 0; active < want.faceCount(); active++) {
            int face = want.faceIdAt(active);
            assertEquals(face, got.faceIdAt(active), "face id order");
            for (int corner = 0; corner < want.faceVertexCount(face); corner++) {
                assertEquals(want.faceVertexAt(face, corner), got.faceVertexAt(face, corner), "face corner");
            }
        }
        MeshLabels gotTags = MeshLabels.of(deferred);
        assertNotNull(gotTags, "the tag survives the chain");
        boolean[] gotFaces = gotTags.activeFaceMask(gotTags.indexOf(TAG), got);
        assertArrayEquals(MeshLabels.of(eager).activeFaceMask(MeshLabels.of(eager).indexOf(TAG), want), gotFaces,
                "tags");
        int tagged = 0;
        for (boolean face : gotFaces) {
            tagged += face ? 1 : 0;
        }
        assertEquals((PARTS + 1) / 2, tagged, "one face of every other part");
        assertArrayEquals(EdgeMarks.bools(eager, CREASE), EdgeMarks.bools(deferred, CREASE), "edge marks");
    }
}
