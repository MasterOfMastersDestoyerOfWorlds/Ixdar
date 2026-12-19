package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.nodegraph.nodes.modifier.MirrorGeometryNode;
import ixdar.nodegraph.nodes.modifier.SetBoneWeightNode;
import ixdar.geometry.mesh.data.ops.MeshAppend;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.modifier.InstanceOnPointsNode;
import ixdar.nodegraph.nodes.transform.TransformGeometryNode;

/**
 * A scale with a negative determinant mirrors the surface, so every path that applies one must
 * wind the faces the other way: a mirrored closed mesh keeps a positive volume and outward faces.
 */
class MirroringTransformWindingTest {

    private static final String WING = "wing";
    private static final String RIM = "rim";

    private static final double TOLERANCE = 1e-6;

    private static final double TETRAHEDRON_VOLUME = 1.0 / 6.0;

    private static HalfEdgeMesh tetrahedron() {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int origin = mesh.addVertex(0f, 0f, 0f);
        int alongX = mesh.addVertex(1f, 0f, 0f);
        int alongY = mesh.addVertex(0f, 1f, 0f);
        int alongZ = mesh.addVertex(0f, 0f, 1f);
        mesh.addFace(origin, alongY, alongX);
        mesh.addFace(origin, alongX, alongZ);
        mesh.addFace(origin, alongZ, alongY);
        mesh.addFace(alongX, alongY, alongZ);
        mesh.computeNormals();
        return mesh;
    }

    private static GeometryBundle transformed(GeometryBundle input, Vector3Value scale) {
        return new MapNodeContext(new TransformGeometryNode())
                .with(TransformGeometryNode.GEOMETRY, input)
                .with(TransformGeometryNode.SCALE, scale)
                .eval().output(TransformGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
    }

    private static void assertOutward(MeshTopology mesh) {
        Vector3f centre = new Vector3f();
        Vector3f position = new Vector3f();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            centre.add(mesh.vertexPosition(mesh.vertexIdAt(activeVertex), position));
        }
        centre.div(mesh.vertexCount());
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            Vector3f first = mesh.vertexPosition(mesh.faceVertexAt(faceId, 0), new Vector3f());
            Vector3f second = mesh.vertexPosition(mesh.faceVertexAt(faceId, 1), new Vector3f());
            Vector3f third = mesh.vertexPosition(mesh.faceVertexAt(faceId, 2), new Vector3f());
            Vector3f winding = second.sub(first, new Vector3f()).cross(third.sub(first, new Vector3f()));
            assertTrue(winding.dot(first.sub(centre, new Vector3f())) > 0f, "face " + faceId + " faces inward");
            Vector3f stored = mesh.faceNormal(faceId, new Vector3f());
            assertTrue(stored.dot(winding) > 0f, "stored normal of face " + faceId + " disagrees with its winding");
        }
    }

    @Test
    void packedTransformsMatchAreaWeightedNormalsAndMixedJoinsStayDeferred() {
        HalfEdgeMesh editable = tetrahedron();
        int[] triangles = editable.triangulate(TriangulationRule.FAN, null);
        ArrayMesh mesh = ArrayMesh.assembled(editable.packedPositions(null), triangles, HalfEdgeMesh.TRIANGLE_CORNERS);
        GeometryBundle packed = GeometryBundle.ofMesh(mesh);
        GeometryBundle source = GeometryBundle.ofMesh(editable);
        Vector3Value scale = new Vector3Value(2f, 3f, 4f);
        assertSame(packed, transformed(packed, new Vector3Value(1f, 1f, 1f)));
        assertSame(triangles, ((ArrayMesh) transformed(packed, scale).mesh()).faceIndices);
        GeometryBundle joined = GeometryBundle.joinOf(List.of(packed, source));
        MeshTopology fused = transformed(joined, scale).mesh();
        assertTrue(fused instanceof ArrayMesh);
        assertEquals(2, joined.joinParts().size());
        assertTrue(joined.mesh() instanceof ArrayMesh);
        MeshTopology reference = transformed(GeometryBundle.joinOf(List.of(source, source)), scale).mesh();
        assertArrayEquals(reference.triangulate(TriangulationRule.FAN, null),
                fused.triangulate(TriangulationRule.FAN, null));
        for (int vertex = 0; vertex < reference.vertexCount(); vertex++) {
            assertEquals(reference.vertexPosition(vertex), fused.vertexPosition(vertex));
            assertEquals(reference.vertexNormal(vertex, new Vector3f()), fused.vertexNormal(vertex, new Vector3f()));
        }
        for (int face = 0; face < reference.faceCount(); face++) {
            assertEquals(reference.faceNormal(face, new Vector3f()), fused.faceNormal(face, new Vector3f()));
        }
        MeshTopology quad = new ArrayMesh(mesh.positions, null, new int[] {0, 1, 2, 3}, 4);
        MeshTopology mixed = MeshAppend.join(mesh, quad);
        assertTrue(mixed instanceof HalfEdgeMesh);
        assertEquals(4, mixed.faceVertexCount(mesh.faceCount()));
    }

    @Test
    void packedMirrorRemapsMarksLabelsWeightsAndUvs() {
        HalfEdgeMesh source = tetrahedron();
        int[] triangles = source.triangulate(TriangulationRule.FAN, null);
        ArrayMesh packed = ArrayMesh.assembled(source.packedPositions(null), triangles, HalfEdgeMesh.TRIANGLE_CORNERS);
        boolean[] edges = new boolean[packed.edgeCount()];
        edges[packed.edgeBetween(0, 1)] = true;
        MeshLabels labels = new MeshLabels();
        labels.add(WING, new Vector3f(1f, 0f, 0f));
        String weight = SetBoneWeightNode.BONE_WEIGHT_PREFIX + WING;
        double[] u = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
        GeometryBundle base = EdgeMarks.with(GeometryBundle.ofMesh(packed), RIM, edges)
                .withSlot(MeshLabels.SLOT, labels).withSlot(weight, new float[] {0, 1, 0, 0})
                .withSlot(CornerUvField.SLOT, new CornerUvField(u, new double[u.length]));
        GeometryBundle reflected = transformed(base, new Vector3Value(-1f, 1f, 1f));
        assertTrue(reflected.mesh() instanceof ArrayMesh);
        assertOutward(reflected.mesh());
        assertTrue(EdgeMarks.bools(reflected, RIM)[reflected.mesh().edgeBetween(0, 1)]);
        assertEquals(2d, CornerUvField.of(reflected).u(0, 0));
        assertEquals(-1f, MeshLabels.inBundle(reflected).pointsByLabel.get(0).get(0, 0));
        GeometryBundle doubled = new MapNodeContext(new MirrorGeometryNode())
                .with(MirrorGeometryNode.GEOMETRY, base)
                .with(MirrorGeometryNode.AXIS, MirrorGeometryNode.X)
                .with(MirrorGeometryNode.MERGE_DISTANCE, 0f)
                .eval().output(MirrorGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
        MeshTopology both = doubled.mesh();
        assertTrue(both instanceof ArrayMesh);
        assertEquals(2 * TETRAHEDRON_VOLUME, both.signedVolume(), TOLERANCE);
        assertTrue(EdgeMarks.bools(doubled, RIM)[both.edgeBetween(4, 5)]);
        assertArrayEquals(new float[] {0, 1, 0, 0, 0, 1, 0, 0}, (float[]) doubled.slots().get(weight));
        assertEquals(2d, CornerUvField.of(doubled).u(4, 0));
        PackedPoints anchors = MeshLabels.inBundle(doubled).pointsByLabel.get(0);
        assertEquals(1f, anchors.get(0, 0));
        assertEquals(-1f, anchors.get(1, 0));
        assertEquals(1, labels.pointsByLabel.get(0).size());
        assertArrayEquals(source.triangulate(TriangulationRule.FAN, null), packed.faceIndices);
    }

    @Test
    void bulkTransformUsesCurrentPositionsAndOwnsItsTopology() {
        HalfEdgeMesh source = tetrahedron();
        int[] ids = new int[source.vertexCount()];
        PackedPoints positions = source.packedPositions(ids);
        HalfEdgeMesh packed = HalfEdgeMeshOps.bulkAllocate(positions, source.faceCornerBuffers(ids)[1], 3);
        int[] faces = new int[packed.faceCount()];
        int[] corners = packed.triangulate(TriangulationRule.FAN, faces);
        for (int i = 0; i < faces.length; i++) {
            assertEquals(i, faces[i]);
        }
        assertEquals(packed.signedVolume(), packed.signedVolume(corners));
        corners[0] = -1;
        assertEquals(source.faceVertexAt(0, 0), packed.faceVertexAt(0, 0));
        assertEquals(TETRAHEDRON_VOLUME, packed.signedVolume(), TOLERANCE);
        packed.setVertexPosition(1, 2f, 0f, 0f);
        Vector3Value scale = new Vector3Value(1f, 2f, 1f);
        HalfEdgeMesh copy = (HalfEdgeMesh) transformed(GeometryBundle.ofMesh(packed), scale).mesh();
        assertEquals(TETRAHEDRON_VOLUME * 2 * 2, copy.signedVolume(), TOLERANCE);
        assertOutward(copy);
        copy.removeFace(0);
        assertNull(copy.copyBulkTopology(copy.packedPositions(null)));
        assertEquals(source.faceCount(), packed.faceCount());
        assertEquals(TETRAHEDRON_VOLUME * 2, packed.signedVolume(), TOLERANCE);
        assertEquals(copy.faceCount(), transformed(GeometryBundle.ofMesh(copy), scale).mesh().faceCount());
        assertOutward(transformed(GeometryBundle.ofMesh(packed), new Vector3Value(-1f, 1f, 1f)).mesh());
        packed.addVertex(2f, 2f, 2f);
        assertNull(packed.copyBulkTopology(packed.packedPositions(null)));
    }

    @Test
    void sourceTetrahedronIsOutward() {
        assertEquals(TETRAHEDRON_VOLUME, tetrahedron().signedVolume(), TOLERANCE);
        assertOutward(tetrahedron());
    }

    @Test
    void mirroringOnOneAxisKeepsVolumePositiveAndFacesOutward() {
        MeshTopology mirrored = transformed(GeometryBundle.ofMesh(tetrahedron()), new Vector3Value(-1f, 1f, 1f)).mesh();
        assertEquals(TETRAHEDRON_VOLUME, mirrored.signedVolume(), TOLERANCE);
        assertOutward(mirrored);
    }

    @Test
    void mirroringOnTwoAxesIsARotationAndKeepsTheWinding() {
        MeshTopology turned = transformed(GeometryBundle.ofMesh(tetrahedron()), new Vector3Value(-1f, -2f, 1f)).mesh();
        assertEquals(2 * TETRAHEDRON_VOLUME, turned.signedVolume(), TOLERANCE);
        assertOutward(turned);
    }

    @Test
    void mirroringOnThreeAxesReversesTheWindingAgain() {
        MeshTopology inverted = transformed(GeometryBundle.ofMesh(tetrahedron()), new Vector3Value(-1f, -1f, -1f)).mesh();
        assertEquals(TETRAHEDRON_VOLUME, inverted.signedVolume(), TOLERANCE);
        assertOutward(inverted);
    }

    @Test
    void transformingPlainPartsDoesNotBuildOrMutateTheSourceJoin() {
        GeometryBundle part = GeometryBundle.ofMesh(tetrahedron());
        GeometryBundle pending = GeometryBundle.joinOf(List.of(part, part));
        Vector3Value scale = new Vector3Value(2f, 3f, 4f);
        MeshTopology fused = transformed(pending, scale).mesh();
        assertEquals(2, pending.joinParts().size());
        assertEquals(2 * TETRAHEDRON_VOLUME, pending.mesh().signedVolume(), TOLERANCE);
        MeshTopology eager = transformed(pending, scale).mesh();
        assertEquals(eager.faceCount(), fused.faceCount());
        assertEquals(eager.vertexCount(), fused.vertexCount());
        for (int vertex = 0; vertex < eager.vertexCount(); vertex++) {
            assertEquals(eager.vertexPosition(vertex), fused.vertexPosition(vertex));
        }
        assertEquals(eager.signedVolume(), fused.signedVolume());
    }

    @Test
    void mirroredCornerUvsFollowTheirCorners() {
        double[] u = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11 };
        double[] v = { 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21 };
        GeometryBundle input = GeometryBundle.ofMesh(tetrahedron()).withSlot(CornerUvField.SLOT,
                new CornerUvField(u, v));
        GeometryBundle mirrored = transformed(input, new Vector3Value(1f, 1f, -1f));
        CornerUvField uv = CornerUvField.of(mirrored);
        for (int face = 0; face < 4; face++) {
            for (int corner = 0; corner < 3; corner++) {
                assertEquals(u[face * 3 + 2 - corner], uv.u(face, corner), TOLERANCE);
                assertEquals(v[face * 3 + 2 - corner], uv.v(face, corner), TOLERANCE);
            }
        }
    }

    @Test
    void instancingWithANegativeScaleWindsOutwardAndLeavesPositiveScaleAlone() {
        PackedPoints places = new PackedPoints(2);
        places.set(0, 5f, 0f, 0f);
        places.set(1, -5f, 0f, 0f);
        GeometryBundle points = GeometryBundle.empty().withSlot(CurveGeometry.SLOT,
                CurveGeometry.singlePolyline(places, false));
        for (Vector3Value scale : new Vector3Value[] { new Vector3Value(-1f, 1f, 1f), new Vector3Value(1f, 1f, 1f) }) {
            MeshTopology placed = new MapNodeContext(new InstanceOnPointsNode())
                    .with(InstanceOnPointsNode.POINTS, points)
                    .with(InstanceOnPointsNode.INSTANCE, GeometryBundle.ofMesh(tetrahedron()))
                    .with(InstanceOnPointsNode.SCALE, scale)
                    .eval().output(InstanceOnPointsNode.GEOMETRY, GeometryBundle.class).mesh();
            assertEquals(2 * TETRAHEDRON_VOLUME, placed.signedVolume(), TOLERANCE);
        }
    }

    @Test
    void appendingThroughAMirroringMatrixWindsOutward() {
        HalfEdgeMesh out = MeshAppend.append(new HalfEdgeMesh(), tetrahedron(), new Matrix4f().scaling(1f, -1f, 1f));
        assertEquals(TETRAHEDRON_VOLUME, out.signedVolume(), TOLERANCE);
    }
}
