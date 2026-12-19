package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.ElementSources;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.nodes.modifier.SetBoneWeightNode;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.transform.TransformGeometryNode;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.nodes.data.TagGeometryNode;
import ixdar.nodegraph.nodes.geometry.JoinGeometryNode;
import ixdar.nodegraph.nodes.modifier.ExtrudeMeshNode;
import ixdar.nodegraph.nodes.modifier.LoopCutNode;
import ixdar.nodegraph.nodes.modifier.MirrorGeometryNode;
import ixdar.nodegraph.nodes.patch.AssignBezierHandlesNode;

/**
 * Slots follow the provenance layers the topology-changing nodes record on their output meshes, on
 * hand-built strips and triangles: tags and marks land on the geometry they described, corner UVs
 * on the mirrored corners, and a weld ORs the tags it fuses.
 */
class SlotCarryTest {

    private static final float EPSILON = 1e-6f;

    private static final float EXTRUDE_OFFSET = 0.5f;

    private static final float WELD_DISTANCE = 1e-3f;

    private static final int QUAD_CORNERS = 4;

    private static final int TRIANGLE_CORNERS = 3;

    private static final String TAG = "t";

    private static final String OTHER_TAG = "u";

    private static final String CREASE = "crease";

    private static final float HANDLE_X = 1f;

    private static final float HANDLE_Y = 2f;

    private static final float HANDLE_Z = 3f;

    private static GeometryBundle markedStrip(HalfEdgeMesh strip, int vertex) {
        boolean[] tagged = new boolean[strip.vertexIdBound()];
        tagged[vertex] = true;
        boolean[] marked = new boolean[strip.edgeIdBound()];
        marked[strip.edgeBetween(0, 1)] = true;
        return EdgeMarks.with(GeometryBundle.ofMesh(strip).withSlot(TagGeometryNode.TAGS_SLOT,
                Map.of(TAG, tagged)), CREASE, marked);
    }

    @Test
    void packedJoinUsesRangesAcrossAnEmptyOperandAndReversedFace() {
        HalfEdgeMesh left = HalfEdgeMeshOps.bulkAllocate(triangle(0f), new int[] {0, 1, 2}, TRIANGLE_CORNERS);
        ArrayMesh right = new ArrayMesh(triangle(1f), null, new int[] {0, 1, 2}, TRIANGLE_CORNERS);
        String weight = SetBoneWeightNode.BONE_WEIGHT_PREFIX + TAG;
        MaterialData material = new MaterialData(null, 0, 0, null, 0, 0, new float[] {1, 1, 1, 1}, 0, 1);
        MeshLabels labels = new MeshLabels();
        labels.add(TAG, new Vector3f());
        GeometryBundle first = markedStrip(left, 1).withSlot(MaterialData.SLOT, material)
                .withSlot(MeshLabels.SLOT, labels);
        MeshLabels rightLabels = new MeshLabels();
        rightLabels.add(OTHER_TAG, new Vector3f(1f, 0f, 0f));
        GeometryBundle last = GeometryBundle.ofMesh(right).withSlot(weight, new float[] {1, 0, 0})
                .withSlot(MeshLabels.SLOT, rightLabels)
                .withSlot(OTHER_TAG, new FloatField(new float[] {0, 1, 0}))
                .withSlot(CornerUvField.SLOT, new CornerUvField(new double[] {0, 1, 2}, new double[3]));
        ArrayMesh both = new ArrayMesh(new PackedPoints(6), null, new int[] {0, 1, 2, 5, 4, 3},
                TRIANGLE_CORNERS);
        List<GeometryBundle> parts = List.of(first, GeometryBundle.ofMesh(new HalfEdgeMesh()), last);
        SlotCarry transfer = SlotCarry.carryVertices(parts, GeometryBundle.ofMesh(both), true);
        assertNull(transfer.sources.sourceVertex);
        assertNull(transfer.sources.sourceFace);
        assertArrayEquals(new int[] {0, 3, 3}, transfer.sources.vertexStarts);
        assertArrayEquals(new int[] {0, 1, 1}, transfer.sources.faceStarts);
        GeometryBundle joined = transfer.carryEdgesAndFaces();
        assertTrue(TagGeometryNode.getTags(joined).get(TAG)[1]);
        assertTrue(EdgeMarks.bools(joined, CREASE)[both.edgeBetween(0, 1)]);
        assertArrayEquals(new float[] {0, 0, 0, 1, 0, 0}, (float[]) joined.slots().get(weight));
        assertEquals(1f, ((FloatField) joined.slots().get(OTHER_TAG)).get(4));
        assertEquals(2d, CornerUvField.of(joined).u(1, 0));
        assertEquals(0d, CornerUvField.of(joined).u(1, 2));
        assertEquals(0, MaterialSet.faceMaterialOf(joined).get(0));
        assertEquals(MaterialSet.NO_MATERIAL, MaterialSet.faceMaterialOf(joined).get(1));
        assertEquals(List.of(TAG, OTHER_TAG), MeshLabels.inBundle(joined).names);
        assertEquals(List.of(TAG), labels.names);
        ElementSources mapped = new ElementSources(parts, both, new int[] {0, 1, 2, 0, 1, 2},
                null, new int[] {0, 0, 0, 2, 2, 2}, new int[] {0, 0}, new int[] {0, 2});
        GeometryBundle explicit = SlotCarry.carryVertices(mapped, GeometryBundle.ofMesh(both))
                .carryEdgesAndFaces();
        assertArrayEquals(EdgeMarks.bools(joined, CREASE), EdgeMarks.bools(explicit, CREASE));
        assertEquals(MeshLabels.inBundle(joined).names, MeshLabels.inBundle(explicit).names);
        assertArrayEquals((float[]) joined.slots().get(weight), (float[]) explicit.slots().get(weight));
        assertEquals(CornerUvField.of(joined).u(1, 0), CornerUvField.of(explicit).u(1, 0));
        assertEquals(MaterialSet.faceMaterialOf(joined).get(0), MaterialSet.faceMaterialOf(explicit).get(0));
        assertThrows(IllegalArgumentException.class, () -> SlotCarry.carryVertices(parts, first, true));
    }

    @Test
    void sparseInputAndMintedVertexUseDistinctIdSpaces() {
        HalfEdgeMesh input = new HalfEdgeMesh();
        input.addVertex(0f, 0f, 0f);
        input.addVertex(1f, 0f, 0f);
        input.addVertex(0f, 1f, 0f);
        input.addVertex(0f, 0f, 1f);
        input.removeVertex(1);
        GeometryBundle part = GeometryBundle.ofMesh(input).withSlot(OTHER_TAG,
                new FloatField(new float[] {1, 2, 3}));
        ArrayMesh packed = new ArrayMesh(triangle(1f), null, new int[0], TRIANGLE_CORNERS);
        GeometryBundle output = GeometryBundle.ofMesh(packed);
        SlotCarry compact = SlotCarry.carryVertices(List.of(part), output, true);
        for (int vertex = 0; vertex < input.vertexCount(); vertex++) {
            assertEquals(input.vertexIdAt(vertex), compact.sources.vertexSource(vertex));
        }
        FloatField dense = (FloatField) compact.carryEdgesAndFaces().slots().get(OTHER_TAG);
        assertEquals(2f, dense.get(1));
        ElementSources reordered = new ElementSources(List.of(part), packed,
                new int[] {input.vertexIdAt(2), MeshTopology.NONE, input.vertexIdAt(0)}, null, null, null, null);
        FloatField moved = (FloatField) SlotCarry.carryVertices(reordered, output)
                .carryEdgesAndFaces().slots().get(OTHER_TAG);
        assertEquals(3f, moved.get(0));
        assertEquals(0f, moved.get(1));
        assertEquals(1f, moved.get(2));
    }

    @Test
    void disjointJoinKeepsMarksAndTagsOnOnlyTheirOperand() {
        HalfEdgeMesh strip = quadStrip();
        int start = strip.vertexCount();
        GeometryBundle plain = GeometryBundle.ofMesh(strip);
        List<GeometryBundle> operands = List.of(plain, markedStrip(strip, 1), plain);
        GeometryBundle joined = GeometryBundle.joinOf(operands);
        assertEquals(operands, joined.joinParts());
        GeometryBundle fused = new MapNodeContext(new TransformGeometryNode())
                .with(TransformGeometryNode.GEOMETRY, joined)
                .with(TransformGeometryNode.SCALE, new Vector3Value(2f, 2f, 2f))
                .eval().output(TransformGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
        assertEquals(3, joined.joinParts().size());
        MeshTopology mesh = joined.mesh();
        boolean[] expectedTags = new boolean[mesh.vertexIdBound()];
        expectedTags[start + 1] = true;
        boolean[] expectedMarks = new boolean[mesh.edgeIdBound()];
        expectedMarks[mesh.edgeBetween(start, start + 1)] = true;
        assertArrayEquals(expectedTags, TagGeometryNode.getTags(joined).get(TAG));
        assertArrayEquals(expectedMarks, EdgeMarks.bools(joined, CREASE));
        assertArrayEquals(expectedTags, TagGeometryNode.getTags(fused).get(TAG));
        assertArrayEquals(expectedMarks, EdgeMarks.bools(fused, CREASE));
    }

    @Test
    void extrudeCarriesTagsAndMarksOntoTheGeometryTheyDescribed() {
        HalfEdgeMesh strip = quadStrip();
        GeometryBundle base = markedStrip(strip, 0);

        GeometryBundle out = new MapNodeContext(new ExtrudeMeshNode())
                .with(ExtrudeMeshNode.GEOMETRY, base)
                .with(ExtrudeMeshNode.OFFSET, EXTRUDE_OFFSET)
                .with(ExtrudeMeshNode.SELECTION, new BoolField(new boolean[] {true, false}))
                .eval()
                .output(ExtrudeMeshNode.GEOMETRY_OUT, GeometryBundle.class);

        MeshTopology mesh = out.mesh();
        boolean[] carried = TagGeometryNode.getTags(out).get(TAG);
        Vector3f position = new Vector3f();
        int taggedCount = 0;
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            int vertexId = mesh.vertexIdAt(activeVertex);
            mesh.vertexPosition(vertexId, position);
            boolean overOrigin = Math.abs(position.x) < EPSILON && Math.abs(position.y) < EPSILON;
            assertEquals(overOrigin, carried[vertexId],
                    "only the tagged vertex and its extruded copy keep the tag");
            taggedCount += carried[vertexId] ? 1 : 0;
        }
        assertEquals(2, taggedCount, "the tagged corner and its moved copy");

        boolean[] marks = EdgeMarks.bools(out, CREASE);
        int markedCount = 0;
        for (int activeEdge = 0; activeEdge < mesh.edgeCount(); activeEdge++) {
            int edgeId = mesh.edgeIdAt(activeEdge);
            if (!marks[edgeId]) {
                continue;
            }
            markedCount++;
            for (int end = 0; end < 2; end++) {
                int halfEdge = mesh.edgeHalfEdge(edgeId);
                mesh.vertexPosition(end == 0 ? mesh.halfEdgeVertex(halfEdge)
                        : mesh.halfEdgeEndVertex(halfEdge), position);
                assertEquals(0f, position.y, EPSILON, "a marked edge lies along y = 0");
                assertTrue(position.x <= 1f + EPSILON, "a marked edge ends at x <= 1");
            }
        }
        assertEquals(2, markedCount, "the creased edge and the cap's copy of it");
    }

    @Test
    void loopCutKeepsAMarkOnBothHalvesOfTheEdgeItSplits() {
        HalfEdgeMesh strip = quadStrip();
        GeometryBundle base = markedStrip(strip, 0);

        GeometryBundle out = new MapNodeContext(new LoopCutNode())
                .with(LoopCutNode.GEOMETRY_IN, base)
                .with(LoopCutNode.CUTS, 1)
                .with(LoopCutNode.AXIS, "X")
                .eval()
                .output(LoopCutNode.GEOMETRY_OUT, GeometryBundle.class);

        MeshTopology mesh = out.mesh();
        boolean[] marks = EdgeMarks.bools(out, CREASE);
        Vector3f tail = new Vector3f();
        Vector3f head = new Vector3f();
        int markedCount = 0;
        for (int activeEdge = 0; activeEdge < mesh.edgeCount(); activeEdge++) {
            int edgeId = mesh.edgeIdAt(activeEdge);
            int halfEdge = mesh.edgeHalfEdge(edgeId);
            mesh.vertexPosition(mesh.halfEdgeVertex(halfEdge), tail);
            mesh.vertexPosition(mesh.halfEdgeEndVertex(halfEdge), head);
            boolean onCreasedEdge = Math.abs(tail.y) < EPSILON && Math.abs(head.y) < EPSILON
                    && Math.max(tail.x, head.x) <= 1f + EPSILON;
            assertEquals(onCreasedEdge, marks[edgeId], "the mark covers exactly the cut edge");
            markedCount += marks[edgeId] ? 1 : 0;
        }
        assertEquals(2, markedCount, "both halves of the creased edge");
    }

    @Test
    void mirroredSeamWeldKeepsWindingAndTags() {
        HalfEdgeMesh triangle = HalfEdgeMeshOps.bulkAllocate(triangle(0f), new int[] {0, 1, 2},
                TRIANGLE_CORNERS);
        MapNodeContext mirror = new MapNodeContext(new MirrorGeometryNode());
        mirror.with(MirrorGeometryNode.GEOMETRY, markedStrip(triangle, 1));
        mirror.with(MirrorGeometryNode.MERGE_DISTANCE, WELD_DISTANCE);
        GeometryBundle joined = mirror.eval().output(MirrorGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
        MeshTopology mesh = joined.mesh();
        assertEquals(QUAD_CORNERS, mesh.vertexCount());
        assertEquals(2, mesh.faceCount());
        boolean[] tagged = TagGeometryNode.getTags(joined).get(TAG);
        for (int i = 0; i < mesh.vertexCount(); i++) {
            int vertex = mesh.vertexIdAt(i);
            assertEquals(Math.abs(mesh.vertexPosition(vertex).x) > EPSILON, tagged[vertex]);
        }
        for (int face = 0; face < mesh.faceCount(); face++) {
            assertEquals(1f, mesh.faceNormal(mesh.faceIdAt(face)).z, EPSILON);
        }
    }

    @Test
    void mirrorMatchesEachCornerUvThroughTheReversedWindingAndReflectsHandles() {
        PackedPoints positions = triangle(1f);
        HalfEdgeMesh triangle = HalfEdgeMeshOps.bulkAllocate(triangle(1f), new int[] {0, 1, 2},
                TRIANGLE_CORNERS);
        triangle.computeNormals();
        double[] cornerU = {0.1, 0.2, 0.3};
        double[] cornerV = {0.4, 0.5, 0.6};
        PackedPoints startHandles = new PackedPoints(triangle.edgeIdBound());
        PackedPoints endHandles = new PackedPoints(triangle.edgeIdBound());
        for (int edgeId = 0; edgeId < triangle.edgeIdBound(); edgeId++) {
            startHandles.set(edgeId, HANDLE_X, HANDLE_Y, HANDLE_Z);
            endHandles.set(edgeId, HANDLE_X, HANDLE_Y, HANDLE_Z);
        }
        GeometryBundle base = GeometryBundle.ofMesh(triangle)
                .withSlot(CornerUvField.SLOT, new CornerUvField(cornerU, cornerV))
                .withSlot(AssignBezierHandlesNode.SLOT_HANDLES_START, startHandles)
                .withSlot(AssignBezierHandlesNode.SLOT_HANDLES_END, endHandles);

        GeometryBundle out = new MapNodeContext(new MirrorGeometryNode())
                .with(MirrorGeometryNode.GEOMETRY, base)
                .with(MirrorGeometryNode.AXIS, MirrorGeometryNode.X)
                .with(MirrorGeometryNode.MERGE_DISTANCE, 0f)
                .eval()
                .output(MirrorGeometryNode.GEOMETRY_OUT, GeometryBundle.class);

        MeshTopology mesh = out.mesh();
        CornerUvField uv = CornerUvField.of(out);
        Vector3f position = new Vector3f();
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            for (int corner = 0; corner < TRIANGLE_CORNERS; corner++) {
                mesh.vertexPosition(mesh.faceVertexAt(faceId, corner), position);
                int source = -1;
                for (int inputCorner = 0; inputCorner < TRIANGLE_CORNERS; inputCorner++) {
                    if (Math.abs(positions.get(inputCorner, 0) - Math.abs(position.x)) < EPSILON
                            && Math.abs(positions.get(inputCorner, 1) - position.y) < EPSILON) {
                        source = inputCorner;
                    }
                }
                assertTrue(source >= 0, "every output corner reflects an input corner");
                assertEquals(cornerU[source], uv.u(faceId, corner), EPSILON,
                        "a mirrored corner samples the u of the corner it reflects");
                assertEquals(cornerV[source], uv.v(faceId, corner), EPSILON,
                        "a mirrored corner samples the v of the corner it reflects");
            }
        }

        PackedPoints start = (PackedPoints) out.slots().get(AssignBezierHandlesNode.SLOT_HANDLES_START);
        for (int activeEdge = 0; activeEdge < mesh.edgeCount(); activeEdge++) {
            int edgeId = mesh.edgeIdAt(activeEdge);
            mesh.vertexPosition(mesh.halfEdgeVertex(mesh.edgeHalfEdge(edgeId)), position);
            float expectedX = position.x < 0f ? -HANDLE_X : HANDLE_X;
            assertArrayEquals(new float[] {expectedX, HANDLE_Y, HANDLE_Z},
                    new float[] {start.get(edgeId, 0), start.get(edgeId, 1), start.get(edgeId, 2)},
                    EPSILON, "the mirrored half's handles reflect across the plane");
        }
    }

    @Test
    void joinWithAWeldOrsTheTagsOfTheVerticesItFuses() {
        PackedPoints leftPositions = new PackedPoints(TRIANGLE_CORNERS);
        leftPositions.set(1, 1f, 0f, 0f);
        leftPositions.set(2, 1f, 1f, 0f);
        HalfEdgeMesh left = HalfEdgeMeshOps.bulkAllocate(leftPositions, new int[] {0, 1, 2},
                TRIANGLE_CORNERS);
        HalfEdgeMesh right = HalfEdgeMeshOps.bulkAllocate(triangle(1f), new int[] {0, 1, 2},
                TRIANGLE_CORNERS);
        GeometryBundle a = taggedEverywhere(left, TAG);
        GeometryBundle b = taggedEverywhere(right, OTHER_TAG);

        GeometryBundle out = new MapNodeContext(new JoinGeometryNode())
                .with(JoinGeometryNode.A, a)
                .with(JoinGeometryNode.B, b)
                .with(JoinGeometryNode.MERGE_DISTANCE, WELD_DISTANCE)
                .eval()
                .output(JoinGeometryNode.GEOMETRY, GeometryBundle.class);

        MeshTopology mesh = out.mesh();
        assertEquals(QUAD_CORNERS, mesh.vertexCount(), "the shared edge's two pairs welded");
        Map<String, boolean[]> tags = TagGeometryNode.getTags(out);
        Vector3f position = new Vector3f();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            int vertexId = mesh.vertexIdAt(activeVertex);
            mesh.vertexPosition(vertexId, position);
            boolean onSeam = Math.abs(position.x - 1f) < EPSILON;
            assertEquals(position.x < 1f + EPSILON, tags.get(TAG)[vertexId],
                    "the left triangle's vertices, seam included, keep its tag");
            assertEquals(position.x > 1f - EPSILON, tags.get(OTHER_TAG)[vertexId],
                    "the right triangle's vertices, seam included, keep its tag");
            if (onSeam) {
                assertTrue(tags.get(TAG)[vertexId] && tags.get(OTHER_TAG)[vertexId],
                        "a welded seam vertex holds both tags");
            }
        }
    }

    @Test
    void tagGeometryLeavesTheUpstreamTagArrayUntouched() {
        HalfEdgeMesh strip = quadStrip();
        boolean[] upstream = new boolean[strip.vertexCount()];
        Map<String, boolean[]> tags = new HashMap<>();
        tags.put(TAG, upstream);
        GeometryBundle base = GeometryBundle.ofMesh(strip).withSlot(TagGeometryNode.TAGS_SLOT, tags);

        GeometryBundle out = new MapNodeContext(new TagGeometryNode())
                .with(TagGeometryNode.GEOMETRY, base)
                .with(TagGeometryNode.TAGS, TAG)
                .eval()
                .output(TagGeometryNode.GEOMETRY_OUT, GeometryBundle.class);

        boolean[] tagged = TagGeometryNode.getTags(out).get(TAG);
        for (boolean flag : tagged) {
            assertTrue(flag, "the output tags every vertex");
        }
        for (boolean flag : upstream) {
            assertFalse(flag, "the input bundle's array, an upstream node's output, is not written");
        }
    }

    /**
     * A right triangle in the z = 0 plane with legs 1 along x and y, its right angle at
     * {@code (left, 0)}.
     *
     * @param left x of the right-angle corner
     * @return its three corners, the right angle first
     */
    private static PackedPoints triangle(float left) {
        PackedPoints positions = new PackedPoints(TRIANGLE_CORNERS);
        positions.set(0, left, 0f, 0f);
        positions.set(1, left + 1f, 0f, 0f);
        positions.set(2, left, 1f, 0f);
        return positions;
    }

    /**
     * Two unit quads side by side in the z = 0 plane, x in [0, 2], y in [0, 1].
     *
     * @return the strip, vertices 0..2 along y = 0 and 3..5 along y = 1
     */
    private static HalfEdgeMesh quadStrip() {
        PackedPoints positions = new PackedPoints(2 * TRIANGLE_CORNERS);
        for (int vertex = 0; vertex < 2 * TRIANGLE_CORNERS; vertex++) {
            positions.set(vertex, vertex % TRIANGLE_CORNERS, vertex / TRIANGLE_CORNERS, 0f);
        }
        HalfEdgeMesh strip = HalfEdgeMeshOps.bulkAllocate(positions,
                new int[] {0, 1, 4, TRIANGLE_CORNERS, 1, 2, 5, 4}, QUAD_CORNERS);
        strip.computeNormals();
        return strip;
    }

    /**
     * A bundle tagging every vertex of a mesh.
     *
     * @param mesh mesh to wrap
     * @param tag  tag name
     * @return the bundle
     */
    private static GeometryBundle taggedEverywhere(HalfEdgeMesh mesh, String tag) {
        mesh.computeNormals();
        boolean[] all = new boolean[mesh.vertexCount()];
        Arrays.fill(all, true);
        return GeometryBundle.ofMesh(mesh).withSlot(TagGeometryNode.TAGS_SLOT, Map.of(tag, all));
    }
}
