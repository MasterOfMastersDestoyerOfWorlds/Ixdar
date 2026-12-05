package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshSharpEdgeSplit;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.nodes.curve.CurveToMeshNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * The bundled gem library {@code dsl/lib/gems.dsl}: every group evaluates to a closed, outward-wound
 * mesh, faceted cuts shade flat facet by facet, and {@code split_sharp_edges} splits exactly the
 * vertices along sharp edges.
 */
class GemLibraryTest {

    private static final List<String> FACETED = List.of(
            "gem_point(size=0.8, aspect=1.5)",
            "gem_table(size=0.8, sides=8)",
            "gem_step(size=0.7, aspect=1.4)",
            "gem_rose_6(size=0.8)",
            "gem_rose(size=0.8)",
            "gem_rose_24(size=0.8)",
            "gem_table(size=0.8, outline=2, corner=0.3, aspect=1.2)",
            "gem_point(size=0.8, outline=1)",
            "gem_rose(size=0.8, outline=3)",
            "gem_step(size=0.7, rows=4, corner_cut=0.3)");

    private static final List<String> SMOOTH = List.of(
            "gem_cabochon(size=0.8, aspect=1.4)",
            "gem_cabochon(size=0.8, back_dome=0.2, outline=2)",
            "gem_pearl(size=0.8)",
            "gem_pearl_drop(size=0.8, drop=0.8)",
            "gem_pearl_baroque(size=0.8, drop=0.3, irregularity=0.25, seed=3)");

    private static final float FLAT = 1e-4f;

    private static final float MAX_NORMAL_DEVIATION = 0.09f;

    private static final float POSITION_KEY_SCALE = 1e4f;

    private static final String EDGE_SEPARATOR = ">";

    @Test
    void everyGemGroupIsAClosedOutwardWoundMeshAndFacetedCutsShadeFlat() throws Exception {
        List<String> calls = new ArrayList<>(FACETED);
        calls.addAll(SMOOTH);
        Path library = Path.of(GemLibraryTest.class.getResource("/dsl/lib/gems.dsl").toURI());
        Path probe = library.getParent().getParent().resolve("probe.dsl");
        Vector3f faceNormal = new Vector3f();
        Vector3f vertexNormal = new Vector3f();
        for (String call : calls) {
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource("from lib.gems import *\nstone = " + call + "\n", probe);
            MeshTopology mesh = ((GeometryBundle) graph.executeGraphResult("stone", "mesh")).mesh();
            assertTrue(mesh.faceCount() > 0, call + " has faces");
            assertTrue(CurveToMeshTest.signedVolume(mesh) > 0f, call + " winds outward");
            Map<String, Integer> directed = new HashMap<>();
            PackedPoints at = mesh.packedPositions(null);
            int[][] buffers = mesh.faceCornerBuffers(mesh.activeIndexById());
            int start = 0;
            for (int face = 0; face < buffers[0].length; face++) {
                mesh.faceNormal(mesh.faceIdAt(face), faceNormal);
                for (int corner = 0; corner < buffers[0][face]; corner++) {
                    int next = buffers[1][start + (corner + 1) % buffers[0][face]];
                    mesh.vertexNormal(mesh.vertexIdAt(buffers[1][start + corner]), vertexNormal);
                    assertTrue(!FACETED.contains(call) || faceNormal.distance(vertexNormal) < MAX_NORMAL_DEVIATION,
                            call + " corner normal is the facet's, within the split angle");
                    directed.merge(at.at(buffers[1][start + corner]).mul(POSITION_KEY_SCALE).round().toString()
                            + EDGE_SEPARATOR + at.at(next).mul(POSITION_KEY_SCALE).round(), 1, Integer::sum);
                }
                start += buffers[0][face];
            }
            for (Map.Entry<String, Integer> edge : directed.entrySet()) {
                String[] ends = edge.getKey().split(EDGE_SEPARATOR);
                assertEquals(1, edge.getValue(), call + " has each directed edge once");
                assertEquals(Integer.valueOf(1), directed.get(ends[1] + EDGE_SEPARATOR + ends[0]),
                        call + " has every edge's reverse, so it is closed");
            }
        }
    }

    @Test
    void splitSharpEdgesSplitsOnlyVerticesAlongEdgesAboveTheAngle() {
        MeshTopology box = CurveToMeshTest.mesh(CurveToMeshTest.swept(0f, 1f, 1f, 1f, 1f, -1f, 0f, -1f)
                .with(CurveToMeshNode.PROFILE_CURVE, CurveToMeshTest.square()));

        assertEquals(10, box.vertexCount());
        HalfEdgeMesh hard = MeshSharpEdgeSplit.split(box, 30f);
        assertEquals(26, hard.vertexCount(), "each corner is three vertices, one per face direction, plus two poles");
        assertEquals(box.faceCount(), hard.faceCount(), "the faces are unchanged");
        assertEquals(10, MeshSharpEdgeSplit.split(box, 100f).vertexCount(), "right angles are below 100 degrees");
        assertEquals(CurveToMeshTest.signedVolume(box), CurveToMeshTest.signedVolume(hard), FLAT,
                "same enclosed volume");
    }
}
