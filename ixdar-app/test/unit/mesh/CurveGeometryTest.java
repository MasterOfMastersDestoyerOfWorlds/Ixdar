package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.curve.BiRailLoftNode;
import ixdar.nodegraph.nodes.curve.CircleCurveNode;
import ixdar.nodegraph.nodes.curve.CurvePrimitiveBezierNode;
import ixdar.nodegraph.nodes.curve.JoinCurvesNode;
import ixdar.nodegraph.nodes.curve.ResampleCurveNode;
import ixdar.nodegraph.nodes.transform.TransformGeometryNode;

/**
 * {@code CurveGeometry} on hand-built curves: per-curve access, the closed flag the primitives set
 * and the lofts read, resampling, splitting and simplifying per curve, and attributes carried
 * through join, resample and transform.
 */
class CurveGeometryTest {

    private static final float EPSILON = 1e-6f;

    private static final String WIDTH = "width";

    private static final String LIT_SIDE = "lit_side";

    private static final int CIRCLE_RESOLUTION = 12;

    private static final int SQUARE_SAMPLES = 8;

    private static final int LOFT_U = 6;

    private static final int LOFT_V = 3;

    private static final int DIAMOND_ROWS = 5;

    private static final int MEETING_STATIONS = 5;

    private static final float[] MEETING_ABOVE = { 0f, 0f, 0f, 1f, 1f, 0f, 2f, 1.5f, 0f, 3f, 1f, 0f, 4f, 0f, 0f };

    private static final float[] MEETING_BELOW = { 0f, 0f, 0f, 1f, -1f, 0f, 2f, -1.5f, 0f, 3f, -1f, 0f, 4f, 0f, 0f };

    private static final float SHIFT = 2f;

    private static final int OPEN_STATIONS = 7;

    private static final int OPEN_ROWS = 4;

    private static final float[] MASTER_OPEN_RULED = {
        0.0f, 0.0f, 0.0f, 0.0f, 0.6666667f, 0.0f, 0.0f, 1.3333334f, 0.0f, 0.0f, 2.0f, 0.0f,
        0.5805819f, 0.0f, 0.11611638f, 0.5184815f, 0.71923745f, 0.3402647f, 0.45638108f, 1.4384749f, 0.564413f,
        0.39428067f, 2.1577122f, 0.78856134f,
        1.0830121f, 0.049807243f, 0.3328193f, 1.1052532f, 0.73766106f, 0.55521286f, 1.1274943f, 1.4255148f,
        0.7776064f, 1.1497355f, 2.1133687f, 1.0f,
        1.3820574f, 0.22923447f, 0.8112919f, 1.5964481f, 0.8236946f, 0.8826044f, 1.8108388f, 1.4181547f,
        0.9539169f, 2.0252295f, 2.0126147f, 1.0252295f,
        1.8486351f, 0.230273f, 1.0464847f, 2.1065295f, 0.92390174f, 1.2384293f, 2.364424f, 1.6175305f,
        1.4303739f, 2.6223185f, 2.3111591f, 1.6223185f,
        2.4243176f, 0.115136474f, 1.1232424f, 2.7057846f, 0.8653046f, 1.4602814f, 2.9872515f, 1.6154727f,
        1.7973204f, 3.2687185f, 2.3656406f, 2.1343594f,
        3.0f, 0.0f, 1.2f, 3.3333333f, 0.6666667f, 1.6333334f, 3.6666667f, 1.3333334f, 2.0666666f, 4.0f, 2.0f, 2.5f,
    };

    private static final float[] MASTER_CLOSED_RULED = {
        0.0f, 0.0f, 0.0f, 0.0f, 0.5f, 0.0f, 0.0f, 1.0f, 0.0f,
        0.6666667f, 0.0f, 0.0f, 0.6666667f, 0.5f, 0.0f, 0.6666667f, 1.0f, 0.0f,
        1.0f, 0.0f, 0.33333337f, 1.0f, 0.5f, 0.33333337f, 1.0f, 1.0f, 0.33333337f,
        1.0f, 0.0f, 1.0f, 1.0f, 0.5f, 1.0f, 1.0f, 1.0f, 1.0f,
        0.33333325f, 0.0f, 1.0f, 0.33333325f, 0.5f, 1.0f, 0.33333325f, 1.0f, 1.0f,
        0.0f, 0.0f, 0.66666675f, 0.0f, 0.5f, 0.66666675f, 0.0f, 1.0f, 0.66666675f,
    };

    private static final float[] UNIT_SQUARE_IN_XZ = {
        0f, 0f, 0f,
        1f, 0f, 0f,
        1f, 0f, 1f,
        0f, 0f, 1f,
    };

    @Test
    void perCurveAccessReadsEachCurvesOwnPoints() {
        float[] positions = new float[UNIT_SQUARE_IN_XZ.length + 6];
        System.arraycopy(UNIT_SQUARE_IN_XZ, 0, positions, 0, UNIT_SQUARE_IN_XZ.length);
        System.arraycopy(new float[] { 5f, 0f, 0f, 6f, 0f, 0f }, 0, positions, UNIT_SQUARE_IN_XZ.length, 6);
        CurveGeometry curves = new CurveGeometry(points(positions), new int[] { 0, 4, 6 }, new boolean[] { true, false },
                Map.of(), Map.of());

        assertEquals(2, curves.curveCount());
        assertEquals(0, curves.firstPoint(0));
        assertEquals(4, curves.pointCount(0));
        assertEquals(4, curves.firstPoint(1));
        assertEquals(2, curves.pointCount(1));
        assertArrayEquals(new float[] { 5f, 0f, 0f, 6f, 0f, 0f }, curves.curvePositions(1).toArray());
        assertTrue(curves.closed[0], "the square is a loop");
        assertFalse(curves.closed[1], "the segment is not");
    }

    @Test
    void primitivesSetTheClosedFlag() {
        CurveGeometry circle = curveOf(new MapNodeContext(new CircleCurveNode())
                .with(CircleCurveNode.RESOLUTION, CIRCLE_RESOLUTION)
                .eval()
                .output(CircleCurveNode.GEOMETRY, GeometryBundle.class));
        CurveGeometry bezier = curveOf(new MapNodeContext(new CurvePrimitiveBezierNode())
                .eval()
                .output(CurvePrimitiveBezierNode.GEOMETRY, GeometryBundle.class));

        assertTrue(circle.closed[0], "circle_curve is closed");
        assertEquals(CIRCLE_RESOLUTION, circle.pointCount(0), "its first point is not repeated");
        assertFalse(bezier.closed[0], "curve_bezier is open");
    }

    @Test
    void resampledWalksTheClosingSegmentAndInterpolatesAttributes() {
        CurveGeometry square = withWidth(CurveGeometry.singlePolyline(points(UNIT_SQUARE_IN_XZ), true));

        CurveGeometry resampled = square.resampled(SQUARE_SAMPLES);

        assertTrue(resampled.closed[0]);
        assertEquals(SQUARE_SAMPLES, resampled.pointCount(0));
        assertArrayEquals(new float[] { 0f, 0f, 0.5f }, sample(resampled, SQUARE_SAMPLES - 1), EPSILON);
        assertEquals(1.5f, resampled.pointAttributes.get(WIDTH)[SQUARE_SAMPLES - 1], EPSILON,
                "halfway between the last corner's width 3 and the first's 0");
        assertEquals(0.5f, resampled.pointAttributes.get(WIDTH)[1], EPSILON);
    }

    @Test
    void subdividedKeepsEveryCornerAndDoesNotRepeatAClosedStart() {
        CurveGeometry square = withWidth(CurveGeometry.singlePolyline(points(UNIT_SQUARE_IN_XZ), true));

        CurveGeometry split = square.subdivided(0.5f);

        assertTrue(split.closed[0]);
        assertEquals(SQUARE_SAMPLES, split.pointCount(0), "four edges in two pieces each");
        for (int corner = 0; corner < 4; corner++) {
            assertArrayEquals(new float[] { UNIT_SQUARE_IN_XZ[corner * 3], UNIT_SQUARE_IN_XZ[corner * 3 + 1], UNIT_SQUARE_IN_XZ[corner * 3 + 2] },
                    sample(split, corner * 2), EPSILON, "corner " + corner + " kept");
        }
        assertEquals(2.5f, split.pointAttributes.get(WIDTH)[5], EPSILON);
    }

    @Test
    void simplifiedDropsCollinearPointsAndKeepsSurvivorsAttributes() {
        float[] line = { 0f, 0f, 0f, 1f, 0f, 0f, 2f, 0f, 0f, 2f, 1f, 0f };
        CurveGeometry curve = new CurveGeometry(points(line), new int[] { 0, 4 }, new boolean[1],
                Map.of(WIDTH, new float[] { 0f, 1f, 2f, 3f }), Map.of());

        CurveGeometry simplified = curve.simplified(EPSILON);

        assertEquals(3, simplified.pointCount(0), "the straight run's middle point is dropped");
        assertArrayEquals(new float[] { 0f, 2f, 3f }, simplified.pointAttributes.get(WIDTH));
    }

    @Test
    void pictureOutlineRoundTripsThroughTheDrawnLoop() {
        float[] drawnSquare = { 0f, 0f, 1f, 0f, 2f, 0f, 2f, 2f, 0f, 2f, 0f, 0f };

        CurveGeometry outline = CurveGeometry.planarLoop(drawnSquare);
        float[] simplified = outline.simplified(EPSILON).drawnPlanar(0);

        assertTrue(outline.closed[0]);
        assertEquals(5, outline.pointCount(0), "the repeated first point is dropped");
        assertEquals(0f, outline.positions.get(0, 2), "the outline lies in z = 0");
        assertArrayEquals(new float[] { 0f, 0f, 2f, 0f, 2f, 2f, 0f, 2f, 0f, 0f }, simplified,
                "the collinear point goes and the loop is drawn closed again");
    }

    @Test
    void joinCarriesAttributesFromBothSides() {
        CurveGeometry left = new CurveGeometry(points(0f, 0f, 0f, 1f, 0f, 0f), new int[] { 0, 2 },
                new boolean[1], Map.of(WIDTH, new float[] { 1f, 2f }), Map.of(LIT_SIDE, new float[] { -1f }));
        CurveGeometry right = new CurveGeometry(points(1f, 0f, 0f, 2f, 0f, 0f), new int[] { 0, 2 },
                new boolean[1], Map.of(WIDTH, new float[] { 9f, 4f }), Map.of());

        CurveGeometry joined = curveOf(new MapNodeContext(new JoinCurvesNode())
                .with(JoinCurvesNode.CURVE_A, bundle(left))
                .with(JoinCurvesNode.CURVE_B, bundle(right))
                .eval()
                .output(JoinCurvesNode.GEOMETRY, GeometryBundle.class));

        assertEquals(3, joined.pointCount(), "the shared point is kept once");
        assertArrayEquals(new float[] { 1f, 2f, 4f }, joined.pointAttributes.get(WIDTH));
        assertArrayEquals(new float[] { -1f }, joined.curveAttributes.get(LIT_SIDE));
        assertFalse(joined.closed[0]);
    }

    @Test
    void resampleNodeKeepsClosedAndAttributes() {
        CurveGeometry square = withWidth(CurveGeometry.singlePolyline(points(UNIT_SQUARE_IN_XZ), true));

        CurveGeometry resampled = curveOf(new MapNodeContext(new ResampleCurveNode())
                .with(ResampleCurveNode.CURVE, bundle(square))
                .with(ResampleCurveNode.LENGTH, 0.5f)
                .eval()
                .output(ResampleCurveNode.GEOMETRY_OUT, GeometryBundle.class));

        assertTrue(resampled.closed[0]);
        assertEquals(SQUARE_SAMPLES, resampled.pointAttributes.get(WIDTH).length);
        assertArrayEquals(new float[] { 2f }, resampled.curveAttributes.get(LIT_SIDE));
    }

    @Test
    void transformMovesPointsAndKeepsClosedAndAttributes() {
        CurveGeometry square = withWidth(CurveGeometry.singlePolyline(points(UNIT_SQUARE_IN_XZ), true));

        CurveGeometry moved = curveOf(new MapNodeContext(new TransformGeometryNode())
                .with(TransformGeometryNode.GEOMETRY, bundle(square))
                .with(TransformGeometryNode.TRANSLATION, new Vector3Value(0f, SHIFT, 0f))
                .eval()
                .output(TransformGeometryNode.GEOMETRY_OUT, GeometryBundle.class));

        assertEquals(SHIFT, moved.positions.get(0, 1), EPSILON);
        assertTrue(moved.closed[0]);
        assertArrayEquals(square.pointAttributes.get(WIDTH), moved.pointAttributes.get(WIDTH));
        assertArrayEquals(new float[] { 2f }, moved.curveAttributes.get(LIT_SIDE));
    }

    @Test
    void birailLoftWrapsClosedRailsAndRefusesMixedOnes() {
        CurveGeometry lower = CurveGeometry.singlePolyline(points(UNIT_SQUARE_IN_XZ), true);
        float[] raised = UNIT_SQUARE_IN_XZ.clone();
        for (int point = 0; point < 4; point++) {
            raised[point * 3 + 1] = 1f;
        }
        CurveGeometry upper = CurveGeometry.singlePolyline(points(raised), true);
        CurveGeometry openUpper = CurveGeometry.singlePolyline(points(raised), false);

        assertEquals(LOFT_U * (LOFT_V - 1), loft(lower, upper, LOFT_U, LOFT_V).mesh().faceCount(),
                "a closed band wraps around");
        assertEquals((LOFT_U - 1) * (LOFT_V - 1),
                loft(CurveGeometry.singlePolyline(points(UNIT_SQUARE_IN_XZ), false), openUpper, LOFT_U, LOFT_V)
                        .mesh().faceCount(),
                "an open strip does not");
        assertEquals(0, loft(lower, openUpper, LOFT_U, LOFT_V).mesh().faceCount(),
                "a closed rail and an open one make nothing");
    }

    /**
     * Vertex positions that {@code birail_loft} gave on master for the same rails and counts,
     * recorded before the node was folded into {@code bi_rail_loft}.
     */
    @Test
    void biRailLoftWithoutProfileMatchesTheRetiredRuledLoft() {
        CurveGeometry openA = CurveGeometry.singlePolyline(points(0f, 0f, 0f, 1f, 0f, 0.2f, 1.5f, 0.3f, 1f, 3f, 0f, 1.2f),
                false);
        CurveGeometry openB = CurveGeometry.singlePolyline(
                points(0f, 2f, 0f, 0.5f, 2.2f, 1f, 2f, 2f, 1f, 3f, 2.5f, 2f, 4f, 2f, 2.5f), false);
        float[] raised = UNIT_SQUARE_IN_XZ.clone();
        for (int point = 0; point < 4; point++) {
            raised[point * 3 + 1] = 1f;
        }
        float[][] expected = { MASTER_OPEN_RULED, MASTER_CLOSED_RULED };
        GeometryBundle[] lofts = {
            loft(openA, openB, OPEN_STATIONS, OPEN_ROWS),
            loft(CurveGeometry.singlePolyline(points(UNIT_SQUARE_IN_XZ), true),
                    CurveGeometry.singlePolyline(points(raised), true), LOFT_U, LOFT_V),
        };

        for (int which = 0; which < lofts.length; which++) {
            HalfEdgeMesh mesh = (HalfEdgeMesh) lofts[which].mesh();
            assertEquals(expected[which].length / PackedPoints.XYZ, mesh.vertexCount());
            for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
                Vector3f position = mesh.vertexPosition(vertex);
                assertEquals(expected[which][vertex * 3], position.x, EPSILON, "loft " + which + " vertex " + vertex);
                assertEquals(expected[which][vertex * 3 + 1], position.y, EPSILON, "loft " + which + " vertex " + vertex);
                assertEquals(expected[which][vertex * 3 + 2], position.z, EPSILON, "loft " + which + " vertex " + vertex);
            }
        }
    }

    @Test
    void biRailLoftOfRailsMeetingAtBothEndsPinchesToTwoApexesAndCloses() {
        float[] diamond = { 0.5f, 0f, 0f, 0f, 0.3f, 0f, -0.5f, 0f, 0f, 0f, -0.3f, 0f, 0.5f, 0f, 0f };
        GeometryBundle lofted = loft(CurveGeometry.singlePolyline(points(MEETING_ABOVE), false),
                CurveGeometry.singlePolyline(points(MEETING_BELOW), false), MEETING_STATIONS, DIAMOND_ROWS,
                CurveGeometry.singlePolyline(points(diamond), false));
        HalfEdgeMesh mesh = (HalfEdgeMesh) lofted.mesh();

        int atStart = 0;
        int atEnd = 0;
        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            Vector3f position = mesh.vertexPosition(vertex);
            assertTrue(position.isFinite(), "vertex " + vertex + " is finite");
            atStart += position.x == 0f ? 1 : 0;
            atEnd += position.x == 4f ? 1 : 0;
        }
        assertEquals(1, atStart, "one apex vertex at the first tip");
        assertEquals(1, atEnd, "one apex vertex at the last tip");
        assertEquals(0, mesh.boundaryEdgeCount(), "the pinched loft is closed");
    }

    /**
     * The curve with a point attribute counting its points and a curve attribute of 2.
     *
     * @param curve a single-curve geometry
     * @return the same curve carrying {@link #WIDTH} and {@link #LIT_SIDE}
     */
    private static CurveGeometry withWidth(CurveGeometry curve) {
        float[] width = new float[curve.pointCount()];
        for (int point = 0; point < width.length; point++) {
            width[point] = point;
        }
        return new CurveGeometry(curve.positions, curve.curveOffsets, curve.closed, Map.of(WIDTH, width),
                Map.of(LIT_SIDE, new float[] { 2f }));
    }

    private static float[] sample(CurveGeometry curve, int point) {
        return new float[] { curve.positions.get(point, 0), curve.positions.get(point, 1),
            curve.positions.get(point, 2) };
    }

    /**
     * Hand-written fixture coordinates as points.
     *
     * @param xyz packed x, y, z per point
     * @return a new buffer holding them
     */
    private static PackedPoints points(float... xyz) {
        PackedPoints points = new PackedPoints(xyz.length / PackedPoints.XYZ);
        for (int point = 0; point < points.size(); point++) {
            points.set(point, xyz[point * PackedPoints.XYZ], xyz[point * PackedPoints.XYZ + 1],
                    xyz[point * PackedPoints.XYZ + 2]);
        }
        return points;
    }

    private static GeometryBundle bundle(CurveGeometry curve) {
        return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curve);
    }

    private static CurveGeometry curveOf(GeometryBundle bundle) {
        return (CurveGeometry) bundle.slots().get(CurveGeometry.SLOT);
    }

    private static GeometryBundle loft(CurveGeometry railA, CurveGeometry railB, int stations, int rows,
            CurveGeometry... profile) {
        MapNodeContext context = new MapNodeContext(new BiRailLoftNode());
        if (profile.length > 0) {
            context.with(BiRailLoftNode.PROFILE, bundle(profile[0]));
        }
        return context
                .with(BiRailLoftNode.RAIL_A, bundle(railA))
                .with(BiRailLoftNode.RAIL_B, bundle(railB))
                .with(BiRailLoftNode.X_RESOLUTION, stations)
                .with(BiRailLoftNode.Y_RESOLUTION, rows)
                .with(BiRailLoftNode.THICKNESS, 0f)
                .eval()
                .output(BiRailLoftNode.GEOMETRY, GeometryBundle.class);
    }

}
