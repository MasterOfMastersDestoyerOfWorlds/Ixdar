package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.nodes.curve.CurveToMeshNode;

/**
 * {@code curve_to_mesh} as before without the new inputs, and with a {@code radius_profile}: ring
 * counts and positions, poles, cross-section scaling, twist, steps, aligned frames along a
 * straight path, and a closed outward-wound surface.
 */
class CurveToMeshTest {

    private static final float EPSILON = 1e-4f;

    private static final int AROUND = 8;

    /**
     * An open polyline through points given as consecutive x, y, z triples.
     *
     * @param coordinates three numbers per point
     * @return a curve bundle holding the polyline
     */
    static GeometryBundle curve(float... coordinates) {
        PackedPoints packed = new PackedPoints(coordinates.length / PackedPoints.XYZ);
        for (int point = 0; point < packed.size(); point++) {
            packed.set(point, coordinates[PackedPoints.XYZ * point], coordinates[PackedPoints.XYZ * point + 1],
                    coordinates[PackedPoints.XYZ * point + 2]);
        }
        return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.singlePolyline(packed, false));
    }

    /**
     * A sweep up a unit path whose rings are given as consecutive radius, distance pairs.
     *
     * @param ringPairs a radius and a distance per ring
     * @return the node context, ready for more inputs
     */
    static MapNodeContext swept(float... ringPairs) {
        float[] corners = new float[ringPairs.length / 2 * PackedPoints.XYZ];
        for (int ring = 0; ring < ringPairs.length / 2; ring++) {
            corners[PackedPoints.XYZ * ring] = ringPairs[2 * ring];
            corners[PackedPoints.XYZ * ring + 1] = ringPairs[2 * ring + 1];
        }
        return new MapNodeContext(new CurveToMeshNode())
                .with(CurveToMeshNode.CURVE, curve(0f, 0f, 0f, 0f, 1f, 0f))
                .with(CurveToMeshNode.RESOLUTION, AROUND)
                .with(CurveToMeshNode.RADIUS_PROFILE, curve(corners));
    }

    /**
     * The square cross-section with corners at plus and minus one.
     *
     * @return a curve bundle of four points
     */
    static GeometryBundle square() {
        return curve(1f, 1f, 0f, -1f, 1f, 0f, -1f, -1f, 0f, 1f, -1f, 0f);
    }

    static MeshTopology mesh(MapNodeContext context) {
        return context.eval().output(CurveToMeshNode.GEOMETRY, GeometryBundle.class).mesh();
    }

    private static long count(MeshTopology mesh, Predicate<Vector3f> wanted) {
        PackedPoints packed = mesh.packedPositions(null);
        return IntStream.range(0, packed.size()).mapToObj(packed::at).filter(wanted).count();
    }

    /**
     * Signed volume of a closed mesh by the divergence theorem: positive when its faces wind
     * outward.
     *
     * @param mesh a closed mesh
     * @return the enclosed volume, negative when wound inward
     */
    static float signedVolume(MeshTopology mesh) {
        PackedPoints packed = mesh.packedPositions(null);
        int[][] buffers = mesh.faceCornerBuffers(mesh.activeIndexById());
        float volume = 0f;
        int start = 0;
        for (int size : buffers[0]) {
            for (int corner = 1; corner + 1 < size; corner++) {
                volume += packed.at(buffers[1][start]).dot(packed.at(buffers[1][start + corner])
                        .cross(packed.at(buffers[1][start + corner + 1]))) / 6f;
            }
            start += size;
        }
        return volume;
    }

    private static void assertShape(MeshTopology mesh, int vertices, int faces) {
        assertEquals(vertices, mesh.vertexCount(), "vertices");
        assertEquals(faces, mesh.faceCount(), "faces");
        assertEquals(0, mesh.boundaryEdgeCount());
        assertTrue(signedVolume(mesh) > 0f, "faces wind outward");
    }

    @Test
    void withoutARadiusProfileTheTubeIsAsBefore() {
        MeshTopology tube = mesh(new MapNodeContext(new CurveToMeshNode())
                .with(CurveToMeshNode.CURVE, curve(0f, 0f, 0f, 0f, 1f, 0f, 0f, 2f, 0f))
                .with(CurveToMeshNode.RADIUS, 0.5f)
                .with(CurveToMeshNode.RESOLUTION, AROUND));

        assertEquals(3 * AROUND + 2, tube.vertexCount(), "three rings and a centre vertex for each cap");
        assertEquals(2 * AROUND + 2 * AROUND, tube.faceCount(), "two bands of quads and two fans");
        assertEquals(0, tube.boundaryEdgeCount());
        assertEquals(2, count(tube, point -> Math.hypot(point.x, point.z) < EPSILON), "the cap centres");
        assertEquals(3 * AROUND, count(tube, point -> Math.abs(Math.hypot(point.x, point.z) - 0.5f) < EPSILON),
                "rim at the radius");
    }

    @Test
    void polesCloseTheEndsAndRimsSitAtTheirRadiusAndDistance() {
        MeshTopology mesh = mesh(swept(0f, 1f, 1f, 0f, 0f, -1f));

        assertShape(mesh, AROUND + 2, 2 * AROUND);
        assertEquals(AROUND, count(mesh, point -> point.y == 0f && Math.abs(Math.hypot(point.x, point.z) - 1f) < EPSILON),
                "the ring sits at its distance and radius");
        assertEquals(2, count(mesh, point -> Math.abs(point.y) == 1f && point.x == 0f && point.z == 0f),
                "a pole on the axis at each end distance");
    }

    @Test
    void aDrawnCrossSectionScalesWithEachRingsRadius() {
        MeshTopology mesh = mesh(swept(0f, 1f, 2f, 1f, 2f, -1f, 0f, -1f).with(CurveToMeshNode.PROFILE_CURVE, square()));

        assertShape(mesh, 2 + 2 * 4, 3 * 4);
        assertEquals(2 * 4, count(mesh, point -> Math.abs(Math.abs(point.x) - 2f) < EPSILON
                && Math.abs(Math.abs(point.z) - 2f) < EPSILON), "square corners scaled by the radius");
    }

    @Test
    void aProfileFaceIsTheCrossSectionLikeADrawnCurve() {
        PackedPoints corners = new PackedPoints(4);
        corners.set(0, 1f, 1f, 0f);
        corners.set(1, -1f, 1f, 0f);
        corners.set(2, -1f, -1f, 0f);
        corners.set(3, 1f, -1f, 0f);
        HalfEdgeMesh square = HalfEdgeMeshOps.bulkAllocateMixed(corners, new int[] { 4 }, new int[] { 0, 1, 2, 3 });
        square.computeNormals();
        GeometryBundle face = GeometryBundle.ofMesh(square);
        GeometryBundle triangle = curve(1f, 0f, 0f, -1f, 1f, 0f, -1f, -1f, 0f);
        float[] rings = { 0f, 2f, 3f, 2f, 3f, -2f, 0f, -2f };
        PackedPoints drawn = mesh(swept(rings).with(CurveToMeshNode.PROFILE_CURVE, square())).packedPositions(null);
        PackedPoints fromFace = mesh(swept(rings).with(CurveToMeshNode.PROFILE_FACE, face)).packedPositions(null);
        PackedPoints beside = mesh(swept(rings).with(CurveToMeshNode.PROFILE_FACE, face)
                .with(CurveToMeshNode.PROFILE_CURVE, triangle)).packedPositions(null);

        assertEquals(drawn.size(), fromFace.size());
        assertEquals(drawn.size(), beside.size(), "the face wins over a profile curve");
        for (int point = 0; point < drawn.size(); point++) {
            Vector3f wanted = drawn.at(point);
            assertTrue(IntStream.range(0, fromFace.size()).anyMatch(other -> fromFace.at(other).distance(wanted) < EPSILON),
                    "the drawn square's vertex " + point + " is a vertex of the face's sweep");
        }
    }

    @Test
    void twistTurnsOneRingAgainstTheOtherAndJoinsThemInTriangles() {
        float turn = (float) (Math.PI / AROUND);
        MeshTopology mesh = mesh(swept(1f, 1f, 1f, -1f).with(CurveToMeshNode.TWIST, new FloatField(new float[] { 0f, turn })));

        assertShape(mesh, 2 * AROUND, 2 * AROUND + 2);
        assertEquals(1, count(mesh, point -> point.y < 0f && Math.abs(point.x - Math.cos(turn)) < EPSILON
                && Math.abs(point.z + Math.sin(turn)) < EPSILON), "the lower ring's first corner is turned about +Y");
    }

    @Test
    void twoRingsAtOneDistanceMakeAFlatStep() {
        MeshTopology mesh = mesh(swept(0f, 1f, 1f, 1f, 2f, 0f, 0f, -1f));

        assertShape(mesh, 2 + 2 * AROUND, 3 * AROUND);
        assertEquals(AROUND + 1, count(mesh, point -> point.y == 1f), "the pole and the first ring share the top height");
    }

    @Test
    void anOpenSweepFarFromTheOriginStillWindsOutward() {
        float[] corners = { 1f, 0f, 0f, 0.1f, 1f, 0f };
        for (float height : new float[] { -100f, 100f }) {
            MeshTopology frustum = mesh(new MapNodeContext(new CurveToMeshNode())
                    .with(CurveToMeshNode.CURVE, curve(0f, height, 0f, 0f, height + 1f, 0f))
                    .with(CurveToMeshNode.RESOLUTION, AROUND)
                    .with(CurveToMeshNode.FILL_CAPS, false)
                    .with(CurveToMeshNode.RADIUS_PROFILE, curve(corners)));
            Vector3f normal = new Vector3f();
            for (int vertex = 0; vertex < frustum.vertexCount(); vertex++) {
                int id = frustum.vertexIdAt(vertex);
                Vector3f position = frustum.vertexPosition(id, new Vector3f());
                assertTrue(frustum.vertexNormal(id, normal).dot(position.x, 0f, position.z) > 0f,
                        "the side faces point away from the path at height " + height);
            }
        }
    }

    /**
     * The sword bars of DSL-175: a circle stood up by a quarter turn about +X runs clockwise in
     * the profile's x and y, and the sweep without a radius_profile still winds outward.
     */
    @Test
    void aClockwiseDrawnCrossSectionStillWindsOutward() {
        float[] clockwise = new float[AROUND * PackedPoints.XYZ];
        float[] counterClockwise = new float[AROUND * PackedPoints.XYZ];
        for (int corner = 0; corner < AROUND; corner++) {
            double angle = 2.0 * Math.PI * corner / AROUND;
            clockwise[PackedPoints.XYZ * corner] = (float) Math.cos(angle);
            clockwise[PackedPoints.XYZ * corner + 1] = (float) -Math.sin(angle);
            counterClockwise[PackedPoints.XYZ * corner] = (float) Math.cos(angle);
            counterClockwise[PackedPoints.XYZ * corner + 1] = (float) Math.sin(angle);
        }
        for (float[] section : List.of(clockwise, counterClockwise)) {
            MeshTopology tube = mesh(new MapNodeContext(new CurveToMeshNode())
                    .with(CurveToMeshNode.CURVE, curve(0f, 0f, 0f, 0f, 1f, 0.5f, 0f, 2f, 0f))
                    .with(CurveToMeshNode.PROFILE_CURVE, curve(section)));

            assertEquals(0, tube.boundaryEdgeCount());
            assertTrue(signedVolume(tube) > 0f, "faces wind outward for a section running "
                    + (section == clockwise ? "clockwise" : "counter-clockwise"));
        }
    }

    @Test
    void framesStayAlignedAlongAStraightPath() {
        MeshTopology mesh = mesh(swept(1f, 0f, 1f, 0.3f, 1f, 1.1f, 1f, 2.5f, 1f, 4f));

        assertEquals(5 * AROUND, mesh.vertexCount(), "five rings");
        assertEquals(0, count(mesh, point -> {
            double steps = Math.atan2(-point.z, point.x) * AROUND / (2 * Math.PI);
            return Math.abs(steps - Math.rint(steps)) > EPSILON;
        }), "every ring's corners stand over the first ring's: no roll or flip");
    }
}
