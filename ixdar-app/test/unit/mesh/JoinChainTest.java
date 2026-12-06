package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.ops.MeshAppend;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh;
import benchmark.JoinGeometryChainBenchmark;
import ixdar.nodegraph.nodes.data.TagGeometryNode;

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

    @Test
    void aDeferredChainMatchesTheEagerPairwiseChain() {
        List<GeometryBundle> parts = new ArrayList<>();
        for (int index = 0; index < PARTS; index++) {
            PackedPoints positions = new PackedPoints(STRIP_VERTICES);
            for (int vertex = 0; vertex < STRIP_VERTICES; vertex++) {
                positions.set(vertex, vertex % ROW, vertex / ROW + 2f * index, 0f);
            }
            HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocate(positions,
                    new int[] {0, 1, 4, ROW, 1, 2, 5, 4}, ExtractedQuadMesh.QUAD_CORNERS);
            mesh.computeNormals();
            GeometryBundle bundle = GeometryBundle.ofMesh(mesh);
            if (index % 2 == 0) {
                boolean[] tagged = new boolean[mesh.vertexIdBound()];
                tagged[index % STRIP_VERTICES] = true;
                boolean[] crease = new boolean[mesh.edgeIdBound()];
                crease[mesh.edgeBetween(0, 1)] = true;
                bundle = EdgeMarks.with(bundle.withSlot(TagGeometryNode.TAGS_SLOT, Map.of(TAG, tagged)),
                        CREASE, crease);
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
        boolean[] gotTags = TagGeometryNode.getTags(deferred).get(TAG);
        assertNotNull(gotTags, "the tag survives the chain");
        assertArrayEquals(TagGeometryNode.getTags(eager).get(TAG), gotTags, "tags");
        assertArrayEquals(EdgeMarks.bools(eager, CREASE), EdgeMarks.bools(deferred, CREASE), "edge marks");
    }
}
