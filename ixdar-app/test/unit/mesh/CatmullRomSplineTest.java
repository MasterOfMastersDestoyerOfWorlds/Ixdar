package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import ixdar.geometry.curve.CatmullRomSpline;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * The centripetal Catmull-Rom spline behind {@code curve_through_points}: it passes through every
 * input point, its tangent direction is continuous at every joint of open and closed curves, and
 * two-point and coincident-point inputs work.
 */
class CatmullRomSplineTest {


    private static final String SPLINE_RESOLUTION = "spline.resolution";
    private static final double TOLERANCE = 1e-6;

    private static final int RESOLUTION = 8;

    private static final float[] SIX_POINTS = {0f, 0f, 0f, 1f, 2f, 0.5f, 3f, 2.5f, 2f, 4.5f, 1f, 3f, 5f, -1f, 1f,
            3.5f, -2f, 0f};

    private static PackedPoints packed(float... coordinates) {
        PackedPoints points = new PackedPoints(coordinates.length / PackedPoints.XYZ);
        for (int point = 0; point < points.size(); point++) {
            points.set(point, coordinates[PackedPoints.XYZ * point], coordinates[PackedPoints.XYZ * point + 1],
                    coordinates[PackedPoints.XYZ * point + 2]);
        }
        return points;
    }

    @Test
    void openAndClosedCurvesPassThroughEveryPointWithContinuousTangents() {
        PackedPoints inputs = packed(SIX_POINTS);
        for (boolean closed : new boolean[] {false, true}) {
            CatmullRomSpline spline = new CatmullRomSpline(inputs, closed);
            assertEquals(closed ? 6 : 5, spline.spanCount());
            for (int span = 0; span < spline.spanCount(); span++) {
                Vector3d[] bezier = spline.bezier(span);
                Vector3d end = bezier[CatmullRomSpline.POINTS_PER_BEZIER - 1];
                int next = (span + 1) % inputs.size();
                for (int axis = 0; axis < PackedPoints.XYZ; axis++) {
                    assertEquals(inputs.get(span, axis), bezier[0].get(axis), TOLERANCE);
                    assertEquals(inputs.get(next, axis), end.get(axis), TOLERANCE);
                }
                if (span > 0 || closed) {
                    Vector3d[] incoming = spline.bezier(Math.floorMod(span - 1, spline.spanCount()));
                    Vector3d arriving = incoming[3].sub(incoming[2], new Vector3d()).normalize();
                    Vector3d leaving = bezier[1].sub(bezier[0], new Vector3d()).normalize();
                    assertEquals(0.0, arriving.sub(leaving, new Vector3d()).length(), TOLERANCE,
                            "closed " + closed + " joint " + span);
                }
            }
        }
    }

    @Test
    void sampledPolylineContainsEveryInputPointExactly() {
        PackedPoints inputs = packed(SIX_POINTS);
        PackedPoints sampled = new CatmullRomSpline(inputs, false).sample(RESOLUTION);
        assertEquals(5 * RESOLUTION + 1, sampled.size());
        for (int point = 0; point < inputs.size(); point++) {
            int at = point * RESOLUTION;
            assertEquals(inputs.get(point, 0), sampled.get(at, 0), TOLERANCE);
            assertEquals(inputs.get(point, 1), sampled.get(at, 1), TOLERANCE);
            assertEquals(inputs.get(point, 2), sampled.get(at, 2), TOLERANCE);
        }
    }

    @Test
    void twoPointsGiveTheStraightSegment() {
        PackedPoints inputs = packed(0f, 0f, 0f, 2f, 4f, 6f);
        PackedPoints sampled = new CatmullRomSpline(inputs, false).sample(RESOLUTION);
        assertEquals(RESOLUTION + 1, sampled.size());
        assertEquals(1.0, sampled.get(RESOLUTION / 2, 0), TOLERANCE);
        assertEquals(2.0, sampled.get(RESOLUTION / 2, 1), TOLERANCE);
        assertEquals(3.0, sampled.get(RESOLUTION / 2, 2), TOLERANCE);
    }

    @Test
    void coincidentPointsAreDroppedAndNeverProduceNaN() {
        PackedPoints inputs = packed(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 1f, 1f, 0f, 2f, 0f, 1f, 0f, 0f, 0f);
        CatmullRomSpline open = new CatmullRomSpline(inputs, false);
        assertEquals(4, open.pointCount());
        CatmullRomSpline closed = new CatmullRomSpline(inputs, true);
        assertEquals(3, closed.pointCount());
        for (CatmullRomSpline spline : new CatmullRomSpline[] {open, closed}) {
            PackedPoints sampled = spline.sample(RESOLUTION);
            for (int point = 0; point < sampled.size(); point++) {
                assertTrue(Float.isFinite(sampled.get(point, 0) + sampled.get(point, 1) + sampled.get(point, 2)));
            }
        }
        assertEquals(1, new CatmullRomSpline(packed(1f, 1f, 1f, 1f, 1f, 1f), false).sample(RESOLUTION).size());
    }

    @Test
    void nodeSweepsLiteralPointsIntoAnOpenAndAClosedCurve() {
        for (boolean closed : new boolean[] {false, true}) {
            GeometryBundle bundle = GeometryFixtures.geometry("spline.dsl", Map.of("spline.closed", closed,
                SPLINE_RESOLUTION, RESOLUTION));
            CurveGeometry curve = CurveGeometry.of(bundle);
            assertNotNull(curve);
            assertEquals(closed, curve.closed[0]);
            assertEquals(closed ? 6 * RESOLUTION : 5 * RESOLUTION + 1, curve.pointCount());
        }
    }

    @Test
    void nodeTakesThePointsOfAnExistingCurveInOrder() {
        CurveGeometry curve = CurveGeometry.of(GeometryFixtures.geometry("spline_from_curve.dsl", Map.of(SPLINE_RESOLUTION, RESOLUTION)));
        assertEquals(5 * RESOLUTION + 1, curve.pointCount());
        for (int index = 0; index < SIX_POINTS.length; index++) {
            assertEquals(SIX_POINTS[index], curve.positions.get(index / 3 * RESOLUTION, index % 3), TOLERANCE);
        }
        assertEquals(SIX_POINTS[SIX_POINTS.length - 1], curve.positions.get(curve.pointCount() - 1, 2), TOLERANCE);
    }
}
