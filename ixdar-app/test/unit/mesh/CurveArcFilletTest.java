package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.bundle.CurveArc;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.curve.CircleCurveNode;
import ixdar.nodegraph.nodes.curve.JoinCurvesNode;

/**
 * {@code circle_curve}'s arc modes and {@code join_curves}' rounded corners on hand-built points:
 * every sampled point on its circle to 1e-6, arcs ending where asked, roundings tangent to both
 * sides, the crown dip as the bottom of a circle, and the full circle as it always was.
 */
class CurveArcFilletTest {

    private static final double TOLERANCE = 1e-6;

    private static final int ARC_SEGMENTS = 32;

    private static final double DIP_RADIUS = 0.12;

    private static final double DIP_APEX_HEIGHT = 0.35;

    private static final double DIP_RISE_RUN = 0.3;

    private static final double DIP_RISE_HEIGHT = 0.6;

    private static final double SHOULDER_HEIGHT = 0.95;

    private static final int FILLET_SEGMENTS = 16;

    private static final double SIDE = 2.0;

    private static final double SQUARE_FILLET = 0.1;

    private static final float[] SQUARE = { 0f, 0f, 2f, 0f, 2f, 2f, 0f, 2f };

    private static final int CIRCLE_RESOLUTION = 48;

    private static final float CIRCLE_RADIUS = 1.25f;

    private static final Vector3d CIRCLE_CENTRE = new Vector3d(0.5, 0.16, -0.25);

    @Test
    void threePointArcLiesOnTheCircleThroughTheThreePoints() {
        Vector3d a = new Vector3d(2.0, 1.0, 0.5);
        Vector3d b = new Vector3d(3.0, 2.5, 0.75);
        Vector3d c = new Vector3d(1.0, 3.0, 1.0);
        CurveGeometry arc = circle(new MapNodeContext(new CircleCurveNode())
                .with(CircleCurveNode.MODE, CircleCurveNode.THREE_POINTS)
                .with(CircleCurveNode.START, vector(a))
                .with(CircleCurveNode.MIDDLE, vector(b))
                .with(CircleCurveNode.END, vector(c)));

        CurveArc exact = CurveArc.throughThreePoints(a, b, c);
        Vector3d normal = new Vector3d(b).sub(a).cross(new Vector3d(c).sub(a)).normalize();
        PackedPoints points = arc.curvePositions(0);
        assertFalse(arc.closed[0]);
        assertEquals(ARC_SEGMENTS + 1, arc.pointCount(0));
        assertEquals(0.0, point(points, 0).distance(a), TOLERANCE);
        assertEquals(0.0, point(points, ARC_SEGMENTS).distance(c), TOLERANCE);
        double nearestToMiddle = Double.MAX_VALUE;
        for (int i = 0; i <= ARC_SEGMENTS; i++) {
            Vector3d p = point(points, i);
            assertEquals(exact.radius, p.distance(exact.centre), TOLERANCE, "point " + i + " on the circle");
            assertEquals(0.0, new Vector3d(p).sub(a).dot(normal), TOLERANCE, "point " + i + " in the plane");
            nearestToMiddle = Math.min(nearestToMiddle, p.distance(b));
        }
        assertTrue(nearestToMiddle < exact.radius * exact.sweep / ARC_SEGMENTS, "the arc passes through the middle");
    }

    @Test
    void anglesAndThreePointsAgreeOnTheSameQuarterCircle() {
        double middle = Math.sqrt(2.0);
        CurveGeometry byAngles = circle(new MapNodeContext(new CircleCurveNode())
                .with(CircleCurveNode.CENTER, new Vector3Value(1f, 1f, 0f))
                .with(CircleCurveNode.RADIUS, 2f)
                .with(CircleCurveNode.START_ANGLE, 0f)
                .with(CircleCurveNode.END_ANGLE, 90f));
        CurveGeometry byPoints = circle(new MapNodeContext(new CircleCurveNode())
                .with(CircleCurveNode.MODE, CircleCurveNode.THREE_POINTS)
                .with(CircleCurveNode.START, new Vector3Value(3f, 1f, 0f))
                .with(CircleCurveNode.MIDDLE, vector(new Vector3d(1.0 + middle, 1.0, middle)))
                .with(CircleCurveNode.END, new Vector3Value(1f, 1f, 2f)));

        assertFalse(byAngles.closed[0], "a quarter is an open arc");
        assertEquals(ARC_SEGMENTS + 1, byAngles.pointCount(0));
        for (int i = 0; i <= ARC_SEGMENTS; i++) {
            Vector3d p = point(byAngles.curvePositions(0), i);
            assertEquals(2.0, p.distance(new Vector3d(1.0, 1.0, 0.0)), TOLERANCE);
            assertEquals(0.0, p.distance(point(byPoints.curvePositions(0), i)), 2 * TOLERANCE);
        }
        assertEquals(0.0, point(byAngles.curvePositions(0), ARC_SEGMENTS).distance(new Vector3d(1.0, 1.0, 2.0)),
                TOLERANCE);
    }

    @Test
    void anEndAngleBelowTheStartTurnsTheOtherWayAndMoreThanAFullTurnClosesTheCircle() {
        CurveGeometry back = unitArc(90f, 0f);
        CurveGeometry beyond = unitArc(0f, 720f);
        CurveGeometry forward = unitArc(0f, 90f);
        assertEquals(0.0, point(forward.curvePositions(0), ARC_SEGMENTS).distance(new Vector3d(0.0, 0.0, 1.0)),
                TOLERANCE, "0 to 90 degrees runs from +X round to +Z");

        PackedPoints points = back.curvePositions(0);
        assertEquals(0.0, point(points, 0).distance(new Vector3d(0.0, 0.0, 1.0)), TOLERANCE, "starts at 90 degrees");
        assertEquals(0.0, point(points, ARC_SEGMENTS).distance(new Vector3d(1.0, 0.0, 0.0)), TOLERANCE);
        assertTrue(point(points, ARC_SEGMENTS / 2).x > 0.0 && point(points, ARC_SEGMENTS / 2).z > 0.0,
                "it goes through the first quadrant, not round the long way");
        assertTrue(beyond.closed[0]);
        assertEquals(ARC_SEGMENTS, beyond.pointCount(0));
    }

    @Test
    void theDefaultCircleIsStillTheClosedXzPolylineItAlwaysWas() {
        CurveGeometry circle = (CurveGeometry) new MapNodeContext(new CircleCurveNode())
                .with(CircleCurveNode.RADIUS, CIRCLE_RADIUS)
                .with(CircleCurveNode.RESOLUTION, CIRCLE_RESOLUTION)
                .with(CircleCurveNode.CENTER, vector(CIRCLE_CENTRE))
                .eval().output(CircleCurveNode.GEOMETRY, GeometryBundle.class).slots().get(CurveGeometry.SLOT);

        assertTrue(circle.closed[0]);
        assertEquals(CIRCLE_RESOLUTION, circle.pointCount(0), "the first point is not repeated");
        PackedPoints points = circle.curvePositions(0);
        float centreX = (float) CIRCLE_CENTRE.x;
        float centreZ = (float) CIRCLE_CENTRE.z;
        for (int i = 0; i < CIRCLE_RESOLUTION; i++) {
            float theta = (i / (float) CIRCLE_RESOLUTION) * 2.0f * (float) Math.PI;
            assertEquals(centreX + CIRCLE_RADIUS * (float) Math.cos(theta), points.get(i, 0), TOLERANCE, "x " + i);
            assertEquals((float) CIRCLE_CENTRE.y, points.get(i, 1), TOLERANCE, "y " + i);
            assertEquals(centreZ + CIRCLE_RADIUS * (float) Math.sin(theta), points.get(i, 2), TOLERANCE, "z " + i);
        }
    }

    @Test
    void collinearThreePointsAreRefused() {
        Vector3d origin = new Vector3d(0.0, 0.0, 0.0);
        assertThrows(IllegalArgumentException.class, () -> CurveArc.throughThreePoints(origin,
                new Vector3d(1.0, 1.0, 1.0), new Vector3d(2.0, 2.0, 2.0)));
    }

    @Test
    void filletIsTangentToBothSidesAndOnItsCircle() {
        Vector3d previous = new Vector3d(0.0, 0.0, 0.0);
        Vector3d corner = new Vector3d(3.0, 0.5, 0.2);
        Vector3d next = new Vector3d(4.0, 3.0, -1.0);
        CurveArc fillet = CurveArc.fillet(previous, corner, next, 0.4);

        PackedPoints points = fillet.sample(ARC_SEGMENTS);
        Vector3d start = point(points, 0);
        Vector3d end = point(points, ARC_SEGMENTS);
        Vector3d sideIn = new Vector3d(corner).sub(previous).normalize();
        Vector3d sideOut = new Vector3d(next).sub(corner).normalize();
        assertEquals(fillet.tangentLength, start.distance(corner), TOLERANCE);
        assertEquals(fillet.tangentLength, end.distance(corner), TOLERANCE);
        assertEquals(0.0, new Vector3d(start).sub(fillet.centre).dot(sideIn), TOLERANCE,
                "the radius to the first tangent point is perpendicular to the incoming side");
        assertEquals(0.0, new Vector3d(end).sub(fillet.centre).dot(sideOut), TOLERANCE,
                "the radius to the second tangent point is perpendicular to the outgoing side");
        assertEquals(0.0, new Vector3d(start).sub(corner).cross(sideIn).length(), TOLERANCE, "start on the side");
        assertEquals(0.0, new Vector3d(end).sub(corner).cross(sideOut).length(), TOLERANCE, "end on the side");
        for (int i = 0; i <= ARC_SEGMENTS; i++) {
            assertEquals(0.4, point(points, i).distance(fillet.centre), TOLERANCE);
        }
    }

    @Test
    void straightCornersHaveNoFilletAndFoldedOnesAreRefused() {
        Vector3d origin = new Vector3d(0.0, 0.0, 0.0);
        Vector3d along = new Vector3d(1.0, 0.0, 0.0);
        assertNull(CurveArc.fillet(origin, along, new Vector3d(2.0, 0.0, 0.0), 0.1));
        assertThrows(IllegalArgumentException.class, () -> CurveArc.fillet(origin, along, origin, 0.1));
    }

    @Test
    void crownDipJoinedWithARadiusIsTheBottomOfACircleTangentIntoTwoRisingSides() {
        CurveGeometry rising = CurveGeometry.planar(new float[] { 0.3f, 0.95f, 0f, 0.35f }, false);
        CurveGeometry falling = CurveGeometry.planar(new float[] { 0f, 0.35f, -0.3f, 0.95f }, false);
        CurveGeometry rounded = join(rising, falling, DIP_RADIUS, false, 0.0);

        double halfInterior = Math.atan(DIP_RISE_RUN / DIP_RISE_HEIGHT);
        Vector3d circleCentre = new Vector3d(0.0, DIP_APEX_HEIGHT + DIP_RADIUS / Math.sin(halfInterior), 0.0);
        PackedPoints points = rounded.curvePositions(0);
        assertEquals(FILLET_SEGMENTS + 3, points.size(), "the corner point becomes the arc's points");
        double lowest = Double.MAX_VALUE;
        for (int i = 1; i <= FILLET_SEGMENTS + 1; i++) {
            assertEquals(DIP_RADIUS, point(points, i).distance(circleCentre), TOLERANCE, "dip point " + i);
            lowest = Math.min(lowest, points.get(i, 1));
        }
        assertEquals(circleCentre.y - DIP_RADIUS, lowest, TOLERANCE, "the dip bottoms out one radius under the centre");
        Vector3d firstTangent = point(points, 1);
        Vector3d side = point(points, 0).sub(firstTangent).normalize();
        assertEquals(0.0, side.dot(new Vector3d(firstTangent).sub(circleCentre).normalize()), TOLERANCE,
                "the rising side meets the circle at right angles to its radius");
        assertEquals(firstTangent.y, point(points, FILLET_SEGMENTS + 1).y, TOLERANCE, "the tangent points are level");
        assertEquals(-firstTangent.x, point(points, FILLET_SEGMENTS + 1).x, TOLERANCE);
        assertEquals(SHOULDER_HEIGHT, points.get(0, 1), TOLERANCE, "the far ends are kept");
        assertEquals(-DIP_RISE_RUN, points.get(points.size() - 1, 0), TOLERANCE);
    }

    @Test
    void appendingTheSidesOfASquareWithRadiiAndClosingGivesFourQuarterCircles() {
        CurveGeometry outline = CurveGeometry.planar(new float[] { 0f, 0f, 2f, 0f }, false);
        for (int side = 1; side < SQUARE.length / 2; side++) {
            int next = (side + 1) % (SQUARE.length / 2);
            CurveGeometry edge = CurveGeometry.planar(new float[] { SQUARE[2 * side], SQUARE[2 * side + 1],
                SQUARE[2 * next], SQUARE[2 * next + 1] }, false);
            boolean last = next == 0;
            outline = join(outline, edge, SQUARE_FILLET, last, last ? SQUARE_FILLET : 0.0);
        }

        assertTrue(outline.closed[0]);
        assertEquals(SQUARE.length / 2 * (FILLET_SEGMENTS + 1), outline.pointCount(0));
        for (int i = 0; i < outline.pointCount(0); i++) {
            Vector3d p = point(outline.curvePositions(0), i);
            double centreX = p.x < SIDE / 2 ? SQUARE_FILLET : SIDE - SQUARE_FILLET;
            double centreY = p.y < SIDE / 2 ? SQUARE_FILLET : SIDE - SQUARE_FILLET;
            assertEquals(SQUARE_FILLET, p.distance(new Vector3d(centreX, centreY, 0.0)), TOLERANCE,
                    "point " + i + " on one of the four corner circles");
        }
    }

    @Test
    void roundingsThatDoNotFitOrJoinsThatDoNotMeetAreRefused() {
        CurveGeometry step = CurveGeometry.planar(new float[] { 0f, 0f, 1f, 0f, 1f, 0.1f }, false);
        CurveGeometry onward = CurveGeometry.planar(new float[] { 1f, 0.1f, 2f, 0.1f }, false);
        CurveGeometry apart = CurveGeometry.planar(new float[] { 1.5f, 0.1f, 2f, 0.1f }, false);

        assertThrows(IllegalArgumentException.class, () -> join(step, onward, 0.2, false, 0.0),
                "a 0.2 rounding needs 0.2 of a side only 0.1 long");
        assertThrows(IllegalArgumentException.class, () -> join(step, apart, 0.05, false, 0.0),
                "a radius needs b to start where a ends");
    }

    private static CurveGeometry join(CurveGeometry a, CurveGeometry b, double radius, boolean close,
            double closeRadius) {
        GeometryBundle joined = new MapNodeContext(new JoinCurvesNode())
                .with(JoinCurvesNode.CURVE_A, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, a))
                .with(JoinCurvesNode.CURVE_B, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, b))
                .with(JoinCurvesNode.RADIUS, (float) radius)
                .with(JoinCurvesNode.RESOLUTION, FILLET_SEGMENTS)
                .with(JoinCurvesNode.CLOSE, close)
                .with(JoinCurvesNode.CLOSE_RADIUS, (float) closeRadius)
                .eval().output(JoinCurvesNode.GEOMETRY, GeometryBundle.class);
        return (CurveGeometry) joined.slots().get(CurveGeometry.SLOT);
    }

    private static CurveGeometry unitArc(float startAngle, float endAngle) {
        return circle(new MapNodeContext(new CircleCurveNode())
                .with(CircleCurveNode.RADIUS, 1f)
                .with(CircleCurveNode.START_ANGLE, startAngle)
                .with(CircleCurveNode.END_ANGLE, endAngle));
    }

    private static CurveGeometry circle(MapNodeContext context) {
        return (CurveGeometry) context.with(CircleCurveNode.RESOLUTION, ARC_SEGMENTS).eval()
                .output(CircleCurveNode.GEOMETRY, GeometryBundle.class).slots().get(CurveGeometry.SLOT);
    }

    private static Vector3Value vector(Vector3d value) {
        return new Vector3Value((float) value.x, (float) value.y, (float) value.z);
    }

    private static Vector3d point(PackedPoints points, int index) {
        return new Vector3d(points.get(index, 0), points.get(index, 1), points.get(index, 2));
    }
}
