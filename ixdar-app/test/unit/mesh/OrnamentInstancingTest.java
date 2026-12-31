package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.RotationField;
import ixdar.nodegraph.field.RotationValue;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.data.InputNormalNode;
import ixdar.nodegraph.nodes.data.InputTangentNode;
import ixdar.nodegraph.nodes.modifier.InstanceOnPointsNode;
import ixdar.nodegraph.nodes.transform.AlignRotationToVectorNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import unit.graph.RootCause;

/**
 * Per-point rotation, scale and alignment on {@code instance_on_points}, and the field domains
 * they read: the bug where a rotation field over the wrong mesh was applied to the wrong points.
 */
class OrnamentInstancingTest {

    private static final float EPSILON = 1e-4f;

    private static final int RING_POINTS = 24;

    private static final int KNOT_POINTS = 400;

    private static final float KNOT_TANGENT_TOLERANCE = 2e-2f;

    private static final String PLACED = "placed";

    private static final String INSTANCES = "instances";

    private static final String MESH = "mesh";

    private static final String LEAF = "leaf";

    private static final String LEAF_AND_RING = """
            ring = circle_curve(radius=2.0, resolution=24)
            leaf = mesh_grid(u_tiles=1, v_tiles=1, u_tile_size=0.2, v_tile_size=0.2)
            """;

    private static final Vector3f UP = new Vector3f(0f, 1f, 0f);

    private static final HalfEdgeMesh TRIANGLE_WITH_DISTINCT_EDGES = new HalfEdgeMesh();

    static {
        TRIANGLE_WITH_DISTINCT_EDGES.addFace(TRIANGLE_WITH_DISTINCT_EDGES.addVertex(0f, 0f, 0f),
                TRIANGLE_WITH_DISTINCT_EDGES.addVertex(1f, 0f, 0f), TRIANGLE_WITH_DISTINCT_EDGES.addVertex(0f, 2f, 0f));
    }

    private static GeometryBundle polyline(PackedPoints points, boolean closed) {
        return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.singlePolyline(points, closed));
    }

    private static MapNodeContext instancing(GeometryBundle points) {
        return new MapNodeContext(new InstanceOnPointsNode())
                .with(InstanceOnPointsNode.POINTS, points)
                .with(InstanceOnPointsNode.INSTANCE, GeometryBundle.ofMesh(TRIANGLE_WITH_DISTINCT_EDGES));
    }


    private static Vector3f corner(MeshTopology mesh, int index) {
        return mesh.vertexPosition(mesh.vertexIdAt(index), new Vector3f());
    }

    private static Quaternionf[] aimedUp(Vector3f[] directions) {
        return Arrays.stream(directions).map(direction -> new Quaternionf().rotationTo(UP, direction))
                .toArray(Quaternionf[]::new);
    }

    private static void assertCopiesFollow(MeshTopology instance, MeshTopology placed, Quaternionf[] turns,
            float tolerance) {
        int perInstance = instance.vertexCount();
        assertEquals(turns.length * perInstance, placed.vertexCount(), "one copy per rotation");
        Vector3f base = corner(instance, 1).sub(corner(instance, 0));
        for (int point = 0; point < turns.length; point++) {
            Vector3f expected = turns[point].transform(base, new Vector3f());
            Vector3f actual = corner(placed, point * perInstance + 1).sub(corner(placed, point * perInstance));
            assertEquals(0f, expected.sub(actual).length(), tolerance, "copy " + point + " follows its direction");
        }
    }

    @Test
    void tangentFieldRotatesEveryInstanceNotOnlyTheFirstFew() throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(LEAF_AND_RING + """
                tangent = input_tangent(geometry=ring.curve)
                align = align_rotation_to_vector(vector=tangent.tangent)
                placed = instance_on_points(points=ring.curve, instance=leaf.mesh, rotation=align.rotation)
                """);
        runtime.executeGraphResult(PLACED, INSTANCES);

        Vector3f[] tangents = new Vector3f[RING_POINTS];
        for (int point = 0; point < RING_POINTS; point++) {
            double angle = 2.0 * Math.PI * point / RING_POINTS;
            tangents[point] = new Vector3f((float) -Math.sin(angle), 0f, (float) Math.cos(angle));
        }
        assertCopiesFollow(((GeometryBundle) runtime.getNodeOutput(LEAF, MESH)).mesh(),
                ((GeometryBundle) runtime.getNodeOutput(PLACED, INSTANCES)).mesh(), aimedUp(tangents), EPSILON);
    }

    @Test
    void aFieldOverAnotherMeshIsRefusedNotAppliedToTheWrongPoints() {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(LEAF_AND_RING + """
                tangent = input_tangent(geometry=leaf.mesh)
                align = align_rotation_to_vector(vector=tangent.tangent)
                placed = instance_on_points(points=ring.curve, instance=leaf.mesh, rotation=align.rotation)
                """);
        String message = RootCause.messageOf(() -> runtime.executeGraphResult(PLACED, INSTANCES));
        assertTrue(message.contains("name the points input as its geometry"), message);
    }

    @Test
    void perPointScaleAndRotationFieldsApplyToTheirOwnPoint() {
        PackedPoints places = new PackedPoints(3);
        places.set(0, 0f, 0f, 0f);
        places.set(1, 10f, 0f, 0f);
        places.set(2, 20f, 0f, 0f);
        GeometryBundle points = polyline(places, false);
        PackedPoints scales = new PackedPoints(3);
        scales.set(0, 1f, 1f, 1f);
        scales.set(1, 2f, 1f, 1f);
        scales.set(2, 1f, 3f, 1f);
        float half = (float) Math.sqrt(0.5);
        RotationField turns = new RotationField(new float[] { 0, 0, 0, 1, 0, 0, half, half, 0, 0, 0, 1 });

        MapNodeContext run = instancing(points)
                .with(InstanceOnPointsNode.SCALE, new Vector3Field(scales))
                .with(InstanceOnPointsNode.ROTATION, turns)
                .eval();
        MeshTopology placed = run.output(InstanceOnPointsNode.INSTANCES, GeometryBundle.class).mesh();

        Vector3f first = corner(placed, 1).sub(corner(placed, 0));
        Vector3f second = corner(placed, 4).sub(corner(placed, 3));
        Vector3f third = corner(placed, 7).sub(corner(placed, 6));
        assertEquals(0f, first.sub(new Vector3f(1f, 0f, 0f)).length(), EPSILON, "first copy untouched");
        assertEquals(0f, second.sub(new Vector3f(0f, 2f, 0f)).length(), EPSILON,
                "second copy scaled 2 then turned 90 degrees");
        assertEquals(0f, third.sub(new Vector3f(1f, 0f, 0f)).length(), EPSILON, "third copy is not turned");
        assertEquals(6f, corner(placed, 8).y - corner(placed, 6).y, EPSILON, "third copy is three times taller");
        assertEquals(20f, corner(placed, 6).x, EPSILON, "each copy sits on its own point");
    }

    @Test
    void eulerAnglesTurnCopiesAsTransformGeometryDoes() throws Exception {
        String[] rotations = { "<0.0, 1.5707964, 0.0>", "yaw.vector" };
        for (String rotation : rotations) {
            NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(LEAF_AND_RING + """
                    index = input_vertex_index(geometry=ring.curve)
                    yaw = combine_xyz(x=0.0, y=index.vertex_index, z=0.0)
                    placed = instance_on_points(points=ring.curve, instance=leaf.mesh, rotation=%s)
                    """.formatted(rotation));
            runtime.executeGraphResult(PLACED, INSTANCES);
            Quaternionf[] turns = new Quaternionf[RING_POINTS];
            Arrays.setAll(turns, point -> new Quaternionf().rotationXYZ(0f,
                    rotation.startsWith("<") ? (float) (Math.PI / 2) : point, 0f));
            assertCopiesFollow(((GeometryBundle) runtime.getNodeOutput(LEAF, MESH)).mesh(),
                    ((GeometryBundle) runtime.getNodeOutput(PLACED, INSTANCES)).mesh(), turns, EPSILON);
        }
    }

    @Test
    void alternatingMirrorsKeepPolygonBoundariesAndTheOriginalIndices() {
        PackedPoints places = TRIANGLE_WITH_DISTINCT_EDGES.packedPositions(null);
        int[] corners = {0, 1, 2, 3, 3, 2, 4};
        ArrayMesh patch = new ArrayMesh(new PackedPoints(5), null, corners, new int[] {4, 3});
        GeometryBundle placedGeometry = new MapNodeContext(new InstanceOnPointsNode())
                .with(InstanceOnPointsNode.POINTS, polyline(places, false))
                .with(InstanceOnPointsNode.INSTANCE, GeometryBundle.ofMesh(patch))
                .with(InstanceOnPointsNode.UNIFORM_SCALE, new FloatField(new float[] {-1f, 1f, -1f}))
                .eval().output(InstanceOnPointsNode.INSTANCES, GeometryBundle.class);
        MeshTopology placed = placedGeometry.mesh();
        int[][] result = placed.faceCornerBuffers(placed.activeIndexById());
        assertArrayEquals(new int[] {4, 3, 4, 3, 4, 3}, result[0]);
        assertArrayEquals(new int[] {3, 2, 1, 0, 4, 2, 3, 5, 6, 7, 8, 8, 7, 9, 13, 12, 11, 10, 14, 12, 13},
                result[1]);
        assertEquals(0, patch.faceVertexAt(0, 0));
        assertEquals(4, patch.faceVertexAt(1, 2));
    }

    @Test
    void uniformScaleFieldMultipliesTheVectorScale() {
        PackedPoints places = new PackedPoints(2);
        places.set(0, 0f, 0f, 0f);
        places.set(1, 5f, 0f, 0f);
        MapNodeContext run = instancing(polyline(places, false))
                .with(InstanceOnPointsNode.SCALE, new Vector3Value(1f, 2f, 1f))
                .with(InstanceOnPointsNode.UNIFORM_SCALE, new FloatField(new float[] { 1f, 4f }))
                .eval();
        MeshTopology placed = run.output(InstanceOnPointsNode.INSTANCES, GeometryBundle.class).mesh();
        assertEquals(4f, corner(placed, 2).y, EPSILON, "scale <1,2,1> on a 2 tall triangle");
        assertEquals(16f, corner(placed, 5).y, EPSILON, "times the uniform scale 4");
        assertEquals(4f, corner(placed, 4).x - corner(placed, 3).x, EPSILON, "x scaled by the uniform scale alone");
    }

    @Test
    void stonesOnASphereStandOnItsNormals() throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource("""
                ball = icosphere(radius=1.0, subdivisions=1)
                leaf = mesh_grid(u_tiles=1, v_tiles=1, u_tile_size=0.1, v_tile_size=0.1)
                normals = input_normal(geometry=ball.mesh)
                align = align_rotation_to_vector(vector=normals.normal)
                placed = instance_on_points(points=ball.mesh, instance=leaf.mesh, rotation=align.rotation)
                """);
        runtime.executeGraphResult(PLACED, INSTANCES);

        Vector3Field normals = (Vector3Field) runtime.getNodeOutput("normals", "normal");
        Vector3f[] directions = new Vector3f[normals.length()];
        for (int point = 0; point < directions.length; point++) {
            directions[point] = new Vector3f(normals.getX(point), normals.getY(point), normals.getZ(point));
            assertTrue(directions[point].dot(corner(((GeometryBundle) runtime.getNodeOutput("ball", MESH)).mesh(), point)) > 0f,
                    "a sphere vertex normal points out");
        }
        assertCopiesFollow(((GeometryBundle) runtime.getNodeOutput(LEAF, MESH)).mesh(),
                ((GeometryBundle) runtime.getNodeOutput(PLACED, INSTANCES)).mesh(), aimedUp(directions), EPSILON);
    }

    @Test
    void copiesOnATorusKnotLieAlongItsTangent() {
        PackedPoints knot = new PackedPoints(KNOT_POINTS);
        Vector3f[] tangents = new Vector3f[KNOT_POINTS];
        for (int point = 0; point < KNOT_POINTS; point++) {
            double t = 2.0 * Math.PI * point / KNOT_POINTS;
            double radius = 2.0 + Math.cos(3 * t);
            knot.set(point, (float) (radius * Math.cos(2 * t)), (float) Math.sin(3 * t),
                    (float) (radius * Math.sin(2 * t)));
            tangents[point] = new Vector3f(
                    (float) (-3 * Math.sin(3 * t) * Math.cos(2 * t) - 2 * radius * Math.sin(2 * t)),
                    (float) (3 * Math.cos(3 * t)),
                    (float) (-3 * Math.sin(3 * t) * Math.sin(2 * t) + 2 * radius * Math.cos(2 * t))).normalize();
        }
        GeometryBundle curve = polyline(knot, true);

        Vector3Field field = new MapNodeContext(new InputTangentNode()).with(InputTangentNode.GEOMETRY, curve).eval()
                .output(InputTangentNode.TANGENT, Vector3Field.class);
        RotationField rotation = new MapNodeContext(new AlignRotationToVectorNode())
                .with(AlignRotationToVectorNode.VECTOR, field).eval()
                .output(AlignRotationToVectorNode.ROTATION, RotationField.class);
        MeshTopology placed = instancing(curve).with(InstanceOnPointsNode.ROTATION, rotation).eval()
                .output(InstanceOnPointsNode.INSTANCES, GeometryBundle.class).mesh();

        assertEquals(KNOT_POINTS, field.length(), "one tangent per knot point");
        assertCopiesFollow(TRIANGLE_WITH_DISTINCT_EDGES, placed, aimedUp(tangents), KNOT_TANGENT_TOLERANCE);
    }

    @Test
    void referenceTwistsTheAlignedCopyAboutItsAxis() {
        RotationValue turn = new MapNodeContext(new AlignRotationToVectorNode())
                .with(AlignRotationToVectorNode.VECTOR, new Vector3Value(0f, 0f, 1f))
                .with(AlignRotationToVectorNode.REFERENCE, new Vector3Value(1f, 0f, 0f)).eval()
                .output(AlignRotationToVectorNode.ROTATION, RotationValue.class);
        Quaternionf rotation = new Quaternionf(turn.x(), turn.y(), turn.z(), turn.w());
        assertEquals(0f, rotation.transform(new Vector3f(UP)).sub(0f, 0f, 1f).length(), EPSILON,
                "+Y lands on the vector");
        assertEquals(0f, rotation.transform(new Vector3f(0f, 0f, 1f)).sub(1f, 0f, 0f).length(), EPSILON,
                "+Z lands on the reference");
    }

    @Test
    void curveNormalsPointOutOfTheRing() {
        PackedPoints ring = new PackedPoints(RING_POINTS);
        for (int point = 0; point < RING_POINTS; point++) {
            double angle = 2.0 * Math.PI * point / RING_POINTS;
            ring.set(point, (float) (3 * Math.cos(angle)), 1f, (float) (3 * Math.sin(angle)));
        }
        GeometryBundle curve = polyline(ring, true);
        Vector3Field normals = new MapNodeContext(new InputNormalNode()).with(InputNormalNode.GEOMETRY, curve).eval()
                .output(InputNormalNode.NORMAL, Vector3Field.class);
        for (int point = 0; point < RING_POINTS; point++) {
            Vector3f outward = new Vector3f(ring.at(point)).sub(0f, 1f, 0f).normalize();
            Vector3f actual = new Vector3f(normals.getX(point), normals.getY(point), normals.getZ(point));
            assertEquals(0f, actual.sub(outward).length(), EPSILON, "ring normal " + point);
        }
        assertEquals(RING_POINTS, PointDomain.points(curve).size(), "the domain is the curve's points");
    }
}
