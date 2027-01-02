package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.ElementSources;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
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
import ixdar.nodegraph.nodes.data.LabelGeometryNode;
import ixdar.nodegraph.nodes.geometry.JoinGeometryNode;
import ixdar.nodegraph.nodes.modifier.ExtrudeMeshNode;
import ixdar.nodegraph.nodes.modifier.LoopCutNode;
import ixdar.nodegraph.nodes.modifier.MirrorGeometryNode;
import ixdar.nodegraph.nodes.patch.AssignBezierHandlesNode;

/**
 * Slots follow the provenance layers the topology-changing nodes record on their output meshes, on
 * hand-built strips and triangles: tags and marks land on the geometry they described, corner UVs
 * on the mirrored corners, and a weld keeps each face's tag while the seam vertices it fuses
 * belong to both sides.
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

    private static GeometryBundle markedStrip(HalfEdgeMesh strip) {
        boolean[] marked = new boolean[strip.edgeIdBound()];
        marked[strip.edgeBetween(0, 1)] = true;
        return EdgeMarks.with(taggedEverywhere(strip, TAG), CREASE, marked);
    }

    @Test
    void packedJoinUsesRangesAcrossAnEmptyOperandAndReversedFace() {
        HalfEdgeMesh left = HalfEdgeMeshOps.bulkAllocate(triangle(0f), new int[] {0, 1, 2}, TRIANGLE_CORNERS);
        ArrayMesh right = new ArrayMesh(triangle(1f), null, new int[] {0, 1, 2}, TRIANGLE_CORNERS);
        String weight = SetBoneWeightNode.BONE_WEIGHT_PREFIX + TAG;
        MaterialData material = new MaterialData(null, 0, 0, null, 0, 0, new float[] {1, 1, 1, 1}, 0, 1);
        GeometryBundle marked = markedStrip(left);
        MeshLabels labels = MeshLabels.editable(marked);
        labels.add(TAG, new Vector3f());
        GeometryBundle first = marked.withSlot(MaterialData.SLOT, material)
                .withSlot(MeshLabels.SLOT, labels);
        MeshLabels rightLabels = new MeshLabels(right.faceIdBound());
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
        assertTrue(MeshLabels.of(joined).vertexMask(TAG, joined.mesh())[1]);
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
        List<GeometryBundle> operands = List.of(plain, markedStrip(strip), plain);
        GeometryBundle joined = GeometryBundle.joinOf(operands);
        assertEquals(operands, joined.joinParts());
        GeometryBundle fused = new MapNodeContext(new TransformGeometryNode())
                .with(TransformGeometryNode.GEOMETRY, joined)
                .with(TransformGeometryNode.SCALE, new Vector3Value(2f, 2f, 2f))
                .eval().output(TransformGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
        assertEquals(3, joined.joinParts().size());
        MeshTopology mesh = joined.mesh();
        boolean[] expectedTags = new boolean[mesh.vertexIdBound()];
        Arrays.fill(expectedTags, start, start + strip.vertexCount(), true);
        boolean[] expectedMarks = new boolean[mesh.edgeIdBound()];
        expectedMarks[mesh.edgeBetween(start, start + 1)] = true;
        assertArrayEquals(expectedTags, MeshLabels.of(joined).vertexMask(TAG, joined.mesh()));
        assertArrayEquals(expectedMarks, EdgeMarks.bools(joined, CREASE));
        assertArrayEquals(expectedTags, MeshLabels.of(fused).vertexMask(TAG, fused.mesh()));
        assertArrayEquals(expectedMarks, EdgeMarks.bools(fused, CREASE));
    }

    @Test
    void extrudeCarriesTagsAndMarksOntoTheGeometryTheyDescribed() {
        HalfEdgeMesh strip = quadStrip();
        MeshLabels tags = new MeshLabels(strip.faceIdBound());
        tags.putActiveFaces(TAG, strip, new boolean[] {false, true});
        boolean[] crease = new boolean[strip.edgeIdBound()];
        crease[strip.edgeBetween(0, 1)] = true;
        GeometryBundle base = EdgeMarks.with(GeometryBundle.ofMesh(strip)
                .withSlot(MeshLabels.SLOT, tags), CREASE, crease);

        GeometryBundle out = new MapNodeContext(new ExtrudeMeshNode())
                .with(ExtrudeMeshNode.GEOMETRY, base)
                .with(ExtrudeMeshNode.OFFSET, EXTRUDE_OFFSET)
                .with(ExtrudeMeshNode.SELECTION, new BoolField(new boolean[] {true, false}))
                .eval()
                .output(ExtrudeMeshNode.GEOMETRY_OUT, GeometryBundle.class);

        MeshTopology mesh = out.mesh();
        boolean[] carried = MeshLabels.of(out).activeFaceMask(0, mesh);
        Vector3f position = new Vector3f();
        int taggedCount = 0;
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            if (!carried[activeFace]) {
                continue;
            }
            taggedCount++;
            assertTrue(everyCorner(mesh, activeFace, at -> at.x >= 1f - EPSILON && Math.abs(at.z) < EPSILON),
                    "only the tagged quad, which did not move, keeps the tag");
        }
        assertEquals(1, taggedCount, "the tagged quad and nothing the extrusion made");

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
        GeometryBundle base = markedStrip(strip);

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
        mirror.with(MirrorGeometryNode.GEOMETRY, markedStrip(triangle));
        mirror.with(MirrorGeometryNode.MERGE_DISTANCE, WELD_DISTANCE);
        GeometryBundle joined = mirror.eval().output(MirrorGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
        MeshTopology mesh = joined.mesh();
        assertEquals(QUAD_CORNERS, mesh.vertexCount());
        assertEquals(2, mesh.faceCount());
        boolean[] tagged = MeshLabels.of(joined).vertexMask(TAG, joined.mesh());
        for (int i = 0; i < mesh.vertexCount(); i++) {
            int vertex = mesh.vertexIdAt(i);
            assertTrue(tagged[vertex]);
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
    void joinWithAWeldKeepsEachFacesTagAndTheSeamVerticesInBoth() {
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
        MeshLabels tags = MeshLabels.of(out);
        int leftTag = tags.indexOf(TAG);
        int rightTag = tags.indexOf(OTHER_TAG);
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int face = mesh.faceIdAt(activeFace);
            boolean onLeft = tags.contains(leftTag, face);
            assertTrue(onLeft ^ tags.contains(rightTag, face), "each face holds its own tag only");
            assertTrue(everyCorner(mesh, activeFace, at -> onLeft ? at.x < 1f + EPSILON : at.x > 1f - EPSILON),
                    "the tag stays on the triangle it was given to");
        }
        boolean[] leftVertices = tags.vertexMask(TAG, mesh);
        boolean[] rightVertices = tags.vertexMask(OTHER_TAG, mesh);
        Vector3f position = new Vector3f();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            int vertexId = mesh.vertexIdAt(activeVertex);
            mesh.vertexPosition(vertexId, position);
            assertEquals(position.x < 1f + EPSILON, leftVertices[vertexId],
                    "the left triangle's vertices, seam included, keep its tag");
            assertEquals(position.x > 1f - EPSILON, rightVertices[vertexId],
                    "the right triangle's vertices, seam included, keep its tag");
        }
    }

    @Test
    void tagGeometryLeavesTheUpstreamTagsUntouched() {
        HalfEdgeMesh strip = quadStrip();
        MeshLabels upstream = new MeshLabels(strip.faceIdBound());
        upstream.putActiveFaces(TAG, strip, new boolean[] {true, false});
        GeometryBundle base = GeometryBundle.ofMesh(strip).withSlot(MeshLabels.SLOT, upstream);

        GeometryBundle out = new MapNodeContext(new LabelGeometryNode())
                .with(LabelGeometryNode.GEOMETRY, base)
                .with(LabelGeometryNode.LABELS, TAG + "," + OTHER_TAG)
                .eval()
                .output(LabelGeometryNode.GEOMETRY_OUT, GeometryBundle.class);

        MeshLabels tagged = MeshLabels.of(out);
        assertArrayEquals(new boolean[] {true, true}, tagged.activeFaceMask(tagged.indexOf(TAG), strip),
                "the output tags every face");
        assertArrayEquals(new boolean[] {true, true}, tagged.activeFaceMask(tagged.indexOf(OTHER_TAG), strip));
        assertArrayEquals(new boolean[] {true, false}, upstream.activeFaceMask(0, strip),
                "the input bundle's tags, an upstream node's output, are not written");
        assertFalse(upstream.names.contains(OTHER_TAG), "nor is a name added to them");
    }

    /**
     * Whether every corner of a face passes a test on its position.
     *
     * @param mesh       mesh holding the face
     * @param activeFace the face's active index
     * @param test       test on a corner's position
     * @return true when no corner fails
     */
    static boolean everyCorner(MeshTopology mesh, int activeFace, Predicate<Vector3f> test) {
        int faceId = mesh.faceIdAt(activeFace);
        Vector3f position = new Vector3f();
        for (int corner = 0; corner < mesh.faceVertexCount(faceId); corner++) {
            if (!test.test(mesh.vertexPosition(mesh.faceVertexAt(faceId, corner), position))) {
                return false;
            }
        }
        return true;
    }

    /**
     * A right triangle in the z = 0 plane with legs 1 along x and y, its right angle at
     * {@code (left, 0)}.
     *
     * @param left x of the right-angle corner
     * @return its three corners, the right angle first
     */
    private static PackedPoints triangle(float left) {
        return GeometryFixtures.points(left, 0, 0, left + 1, 0, 0, left, 1, 0);
    }

    /**
     * Two unit quads side by side in the z = 0 plane, x in [0, 2], y in [0, 1].
     *
     * @return the strip, vertices 0..2 along y = 0 and 3..5 along y = 1
     */
    private static HalfEdgeMesh quadStrip() {
        PackedPoints positions = GeometryFixtures.points(0, 0, 0, 1, 0, 0, 2, 0, 0,
                0, 1, 0, 1, 1, 0, 2, 1, 0);
        HalfEdgeMesh strip = HalfEdgeMeshOps.bulkAllocate(positions,
                new int[] {0, 1, 4, TRIANGLE_CORNERS, 1, 2, 5, 4}, QUAD_CORNERS);
        strip.computeNormals();
        return strip;
    }

    /**
     * A bundle tagging every face of a mesh.
     *
     * @param mesh mesh to wrap
     * @param tag  tag name
     * @return the bundle
     */
    static GeometryBundle taggedEverywhere(HalfEdgeMesh mesh, String tag) {
        mesh.computeNormals();
        MeshLabels tags = new MeshLabels(mesh.faceIdBound());
        tags.putEveryFace(tag);
        return GeometryBundle.ofMesh(mesh).withSlot(MeshLabels.SLOT, tags);
    }
}
