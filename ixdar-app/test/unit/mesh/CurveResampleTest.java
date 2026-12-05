package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.ResampleCurveNode;

/**
 * {@code resample_curve} by exact count and by exact spacing: points are removed where the curve
 * has more than asked for, open curves keep both ends, closed ones close evenly.
 */
class CurveResampleTest {

    private static final float EPSILON = 1e-4f;

    private static final int DENSE_POINTS = 101;

    private static final int CIRCLE_POINTS = 360;

    /** A straight open curve along +X of length 1 with {@code DENSE_POINTS} points. */
    private static CurveGeometry denseLine() {
        PackedPoints line = new PackedPoints(DENSE_POINTS);
        for (int point = 0; point < DENSE_POINTS; point++) {
            line.set(point, point / (float) (DENSE_POINTS - 1), 0f, 0f);
        }
        return CurveGeometry.singlePolyline(line, false);
    }

    private static CurveGeometry circle() {
        PackedPoints ring = new PackedPoints(CIRCLE_POINTS);
        for (int point = 0; point < CIRCLE_POINTS; point++) {
            double angle = 2.0 * Math.PI * point / CIRCLE_POINTS;
            ring.set(point, (float) Math.cos(angle), 0f, (float) Math.sin(angle));
        }
        return CurveGeometry.singlePolyline(ring, true);
    }

    private static CurveGeometry resample(CurveGeometry curve, String mode, float length, int count) {
        GeometryBundle out = new MapNodeContext(new ResampleCurveNode())
                .with(ResampleCurveNode.CURVE, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curve))
                .with(ResampleCurveNode.MODE, mode)
                .with(ResampleCurveNode.LENGTH, length)
                .with(ResampleCurveNode.COUNT, count)
                .eval().output(ResampleCurveNode.GEOMETRY_OUT, GeometryBundle.class);
        return (CurveGeometry) out.slots().get(CurveGeometry.SLOT);
    }

    @Test
    void countRemovesPointsAndKeepsBothEnds() {
        CurveGeometry ten = resample(denseLine(), ResampleCurveNode.COUNT_MODE, 0.1f, 10);

        assertEquals(10, ten.pointCount(), "exactly ten points from a hundred and one");
        assertEquals(0f, ten.positions.at(0).x, EPSILON, "first end kept");
        assertEquals(1f, ten.positions.at(9).x, EPSILON, "last end kept");
        for (int point = 1; point < 10; point++) {
            assertEquals(1f / 9f, ten.positions.at(point).x - ten.positions.at(point - 1).x, EPSILON, "even gaps");
        }
    }

    @Test
    void countCanAlsoAddPoints() {
        CurveGeometry many = resample(denseLine(), ResampleCurveNode.COUNT_MODE, 0.1f, 400);

        assertEquals(400, many.pointCount(), "exactly the count asked for");
        assertEquals(1f, many.positions.at(399).x, EPSILON, "end kept");
    }

    @Test
    void spacingPlacesPointsExactlyApartAndEndsOnTheLastPoint() {
        CurveGeometry spaced = resample(denseLine(), ResampleCurveNode.SPACING, 0.3f, 0);

        assertEquals(5, spaced.pointCount(), "0, 0.3, 0.6, 0.9 and the end at 1");
        for (int point = 0; point < 4; point++) {
            assertEquals(0.3f * point, spaced.positions.at(point).x, EPSILON, "point " + point + " is 0.3 from the last");
        }
        assertEquals(1f, spaced.positions.at(4).x, EPSILON, "the open curve keeps its last point");
    }

    @Test
    void spacingThatDividesTheLengthAddsNoShortFinalGap() {
        CurveGeometry spaced = resample(denseLine(), ResampleCurveNode.SPACING, 0.25f, 0);

        assertEquals(5, spaced.pointCount(), "0, 0.25, 0.5, 0.75, 1");
        assertEquals(1f, spaced.positions.at(4).x, EPSILON);
    }

    @Test
    void closedCurveRoundsToWholeEqualGapsSoTheRowCloses() {
        CurveGeometry spaced = resample(circle(), ResampleCurveNode.SPACING, 0.5f, 0);
        int expected = (int) Math.round(2.0 * Math.PI / 0.5);

        assertEquals(expected, spaced.pointCount(), "the nearest whole number of 0.5 gaps round the circle");
        assertTrue(spaced.closed[0], "still closed");
        Vector3f gap = new Vector3f();
        float first = 0f;
        for (int point = 0; point < expected; point++) {
            gap.set(spaced.positions.at((point + 1) % expected)).sub(spaced.positions.at(point));
            first = point == 0 ? gap.length() : first;
            assertEquals(first, gap.length(), EPSILON, "gap " + point + " equals the first, wrapping included");
        }
    }

    @Test
    void closedCountDoesNotRepeatTheFirstPoint() {
        CurveGeometry twelve = resample(circle(), ResampleCurveNode.COUNT_MODE, 0.1f, 12);

        assertEquals(12, twelve.pointCount(), "twelve points round the loop");
        assertTrue(twelve.positions.at(0).distance(twelve.positions.at(11)) > 0.1f, "last is not the first again");
    }

    @Test
    void subdivideStillOnlyAddsPoints() {
        CurveGeometry sparse = circle();
        CurveGeometry finer = resample(sparse, ResampleCurveNode.SUBDIVIDE, 0.5f, 0);

        assertTrue(finer.pointCount() >= sparse.pointCount(), "the default mode never removes points");
        assertEquals(Map.of(), finer.pointAttributes, "no attributes appear");
    }
}
