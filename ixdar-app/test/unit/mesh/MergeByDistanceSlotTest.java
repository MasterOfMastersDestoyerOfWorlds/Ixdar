package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshMergeByDistance;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.modifier.MergeByDistanceNode;
import ixdar.nodegraph.nodes.modifier.SetBoneWeightNode;

/**
 * {@code merge_by_distance} on a hand-built strip whose two triangles nearly touch: the weld map it
 * now records carries face tags and bone weights onto the survivors, and the per-corner UV
 * field follows the faces the weld kept.
 */
class MergeByDistanceSlotTest {

    private static final float EPSILON = 1e-6f;

    private static final float GAP = 0.001f;

    private static final float WELD_DISTANCE = 0.01f;

    private static final int SOURCE_VERTICES = 6;

    private static final int WELDED_VERTICES = 4;

    private static final int TRIANGLES = 2;

    private static final String TAG = "strip";

    private static final String BONE_SLOT = SetBoneWeightNode.BONE_WEIGHT_PREFIX + "spine";

    @Test
    void weldRecordsTheVertexAndFaceMaps() {
        MeshMergeByDistance welder = new MeshMergeByDistance();

        HalfEdgeMesh welded = welder.weld(splitStrip(), WELD_DISTANCE);

        assertEquals(WELDED_VERTICES, welded.vertexCount(), "the near-duplicate pairs welded");
        assertEquals(TRIANGLES, welded.faceCount(), "both triangles survive");
        assertEquals(SOURCE_VERTICES, welder.weldedVertex.length, "one entry per source vertex");
        assertEquals(welder.weldedVertex[1], welder.weldedVertex[3], "the shared pair welded together");
        assertEquals(welder.weldedVertex[2], welder.weldedVertex[4], "so did the second pair");
        assertArrayEquals(new int[] { 0, 1 }, welder.sourceFace, "no face was dropped");
    }

    @Test
    void eachWeldedFaceKeepsItsOwnTagAndBoneWeightsTakeTheFirstSource() {
        ArrayMesh strip = splitStrip();
        MeshLabels tags = new MeshLabels(strip.faceIdBound());
        tags.putActiveFaces(TAG, strip, new boolean[] { false, true });
        float[] weights = new float[SOURCE_VERTICES];
        weights[1] = 0.5f;
        weights[3] = 0.25f;
        GeometryBundle base = new GeometryBundle(strip, Map.of(
                MeshLabels.SLOT, tags,
                BONE_SLOT, weights,
                CornerUvField.SLOT, stripUv()));

        GeometryBundle out = merge(base);

        MeshMergeByDistance welder = new MeshMergeByDistance();
        welder.weld(splitStrip(), WELD_DISTANCE);
        int shared = welder.weldedVertex[1];
        MeshLabels carried = MeshLabels.of(out);
        assertArrayEquals(new boolean[] { false, true }, carried.activeFaceMask(0, out.mesh()),
                "the weld shares the seam vertices, but only the tagged face carries the tag");
        boolean[] vertices = carried.vertexMask(TAG, out.mesh());
        assertTrue(vertices[out.mesh().vertexIdAt(shared)], "a seam vertex is in the tag of the face beside it");
        assertFalse(vertices[out.mesh().vertexIdAt(welder.weldedVertex[0])], "the other face's own corner is not");
        float[] carriedWeights = (float[]) out.slots().get(BONE_SLOT);
        assertEquals(out.mesh().vertexCount(), carriedWeights.length, "one weight per welded vertex");
        assertEquals(0.5f, carriedWeights[shared], EPSILON, "the first source's weight wins");
    }

    @Test
    void cornerUvsSurviveTheWeld() {
        GeometryBundle base = new GeometryBundle(splitStrip(),
                Map.of(CornerUvField.SLOT, stripUv()));

        GeometryBundle out = merge(base);

        CornerUvField uv = (CornerUvField) out.slots().get(CornerUvField.SLOT);
        assertEquals(out.mesh().faceCount(), uv.faceCount(), "one UV triple per surviving face");
        CornerUvField source = stripUv();
        for (int face = 0; face < TRIANGLES; face++) {
            for (int corner = 0; corner < CornerUvField.CORNERS_PER_FACE; corner++) {
                assertEquals(source.u(face, corner), uv.u(face, corner), EPSILON,
                        "u of face " + face + " corner " + corner);
                assertEquals(source.v(face, corner), uv.v(face, corner), EPSILON,
                        "v of face " + face + " corner " + corner);
            }
        }
    }

    /**
     * Run {@code merge_by_distance} over a bundle.
     *
     * @param base input bundle
     * @return the node's output bundle
     */
    private static GeometryBundle merge(GeometryBundle base) {
        MergeByDistanceNode node = new MergeByDistanceNode();
        return new MapNodeContext(node)
                .with(MergeByDistanceNode.GEOMETRY, base)
                .with(MergeByDistanceNode.DISTANCE, WELD_DISTANCE)
                .eval()
                .output(MergeByDistanceNode.GEOMETRY_OUT, GeometryBundle.class);
    }

    /**
     * Two triangles that share an edge only up to {@link #GAP}, so a weld collapses six vertices
     * into four without dropping either face. The second walks the shared edge the other way, so
     * the welded strip is consistently oriented and has a half-edge form.
     *
     * @return the unwelded strip
     */
    private static ArrayMesh splitStrip() {
        PackedPoints positions = GeometryFixtures.points(0, 0, 0, 1, 0, 0, 1, 1, 0,
                1f + GAP, 0, 0, 1, 1f + GAP, 0, 0, 1, 0);
        int[] indices = { 0, 1, 2, 4, 3, 5 };
        ArrayMesh mesh = new ArrayMesh(positions, null, indices, CornerUvField.CORNERS_PER_FACE);
        mesh.computeNormals();
        return mesh;
    }

    /**
     * Distinct UVs per corner of the strip, so a misindexed carry is visible.
     *
     * @return the strip's per-corner UV field
     */
    private static CornerUvField stripUv() {
        return new CornerUvField(
                new double[] { 0.1, 0.2, 0.3, 0.4, 0.5, 0.6 },
                new double[] { 0.9, 0.8, 0.7, 0.6, 0.5, 0.4 });
    }
}
