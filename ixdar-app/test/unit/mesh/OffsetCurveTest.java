package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.OffsetCurveNode;

/**
 * offset_curve moves closed outlines and their holes by a distance, checked against the offsets of rectangles and circles worked
 * out by hand and against the one invariant every round offset has: each point is the offset distance from the original boundary.
 */
class OffsetCurveTest {

    private static final double AREA_TOLERANCE = 1e-6;

    private static final double ROUND_AREA_TOLERANCE = 2e-3;

    private static final double DISTANCE_TOLERANCE = 1e-5;

    private static final int FINE_ARCS = 64;

    private static final double[] RECTANGLE = PlanarFixtures.rectangle(0, 0, 4, 2);

    private static final List<double[]> FRAME = List.of(PlanarFixtures.rectangle(0, 0, 6, 6),
            Polygons.reversed(PlanarFixtures.rectangle(2, 2, 4, 4)));

    private static final double[] ELL = {0, 0, 4, 0, 4, 1, 1, 1, 1, 3, 0, 3};

    @Test
    void mitredGrowthOfARectangleAddsADistanceToEverySide() {
        assertShapes(1, 5.0 * 3.0, run(List.of(RECTANGLE), 0.5f, OffsetCurveNode.MITRE));
    }

    @Test
    void roundGrowthOfARectangleAddsTheStripsAndAQuarterDiscAtEachCorner() {
        double expected = 8 + 12 * 0.5 + Math.PI * 0.25;
        assertEquals(expected, area(run(List.of(RECTANGLE), 0.5f, OffsetCurveNode.ROUND, FINE_ARCS)), ROUND_AREA_TOLERANCE);
    }

    @Test
    void shrinkingARectangleMovesEverySideInward() {
        assertShapes(1, 3.0 * 1.0, run(List.of(RECTANGLE), -0.5f, OffsetCurveNode.ROUND));
    }

    @Test
    void shrinkingPastHalfTheWidthLeavesNothing() {
        assertTrue(run(List.of(RECTANGLE), -1.2f, OffsetCurveNode.ROUND).isEmpty());
    }

    @Test
    void aCircleGrowsAndShrinksByTheDistanceAtEveryPoint() {
        double[] circle = PlanarFixtures.circle(1, 2, 3);
        double outward = distanceFromBoundary(circle, run(List.of(circle), 0.5f, OffsetCurveNode.ROUND, FINE_ARCS).get(0));
        double inward = distanceFromBoundary(circle, run(List.of(circle), -0.5f, OffsetCurveNode.ROUND).get(0));
        assertEquals(0.5, outward, DISTANCE_TOLERANCE);
        assertEquals(0.5, inward, DISTANCE_TOLERANCE);
        assertEquals(Math.PI * 3.5 * 3.5, area(run(List.of(circle), 0.5f, OffsetCurveNode.ROUND, FINE_ARCS)), 0.1);
        assertEquals(Math.PI * 2.5 * 2.5, area(run(List.of(circle), -0.5f, OffsetCurveNode.ROUND)), 0.1);
    }

    @Test
    void aFrameWithAHoleGrowsOutwardAndClosesInTheHole() {
        List<double[]> grown = run(FRAME, 0.5f, OffsetCurveNode.MITRE);
        assertShapes(2, 49.0 - 1.0, grown);
        assertEquals(1, grown.stream().filter(loop -> Polygons.area(loop) < 0).count());
        assertTrue(run(FRAME, 1.2f, OffsetCurveNode.MITRE).stream().allMatch(loop -> Polygons.area(loop) > 0));
    }

    @Test
    void aFrameWithAHoleShrinksTheSolidAndOpensTheHole() {
        assertShapes(2, 25.0 - 9.0, run(FRAME, -0.5f, OffsetCurveNode.MITRE));
    }

    @Test
    void aHoleIsRecognisedByNestingWhicheverWayItWinds() {
        List<double[]> wound = List.of(Polygons.reversed(PlanarFixtures.rectangle(0, 0, 6, 6)), PlanarFixtures.rectangle(2, 2, 4, 4));
        assertShapes(2, 49.0 - 1.0, run(wound, 0.5f, OffsetCurveNode.MITRE));
    }

    @Test
    void anLShapeShrunkAndGrownStaysSimpleAtTheMitreAndRoundJoins() {
        for (String join : List.of(OffsetCurveNode.MITRE, OffsetCurveNode.ROUND)) {
            for (float distance : new float[] {-0.4f, 0.4f, 1.5f}) {
                List<double[]> result = run(List.of(ELL), distance, join);
                assertEquals(1, result.size(), join + " " + distance);
                assertFalse(crosses(result.get(0)), join + " " + distance);
            }
        }
    }

    @Test
    void anLShapeShrunkByMoreThanHalfItsArmWidthLeavesNothing() {
        assertTrue(run(List.of(ELL), -0.6f, OffsetCurveNode.MITRE).isEmpty());
    }

    @Test
    void aFilletedOutlineGrowsByTheDistanceAtEveryPoint() {
        double[] filleted = run(List.of(RECTANGLE), 0.5f, OffsetCurveNode.ROUND, FINE_ARCS).get(0);
        List<double[]> grown = run(List.of(filleted), 0.25f, OffsetCurveNode.ROUND, FINE_ARCS);
        assertEquals(1, grown.size());
        assertFalse(crosses(grown.get(0)));
        assertEquals(0.25, distanceFromBoundary(filleted, grown.get(0)), 1e-6);
        List<double[]> shrunk = run(List.of(filleted), -0.25f, OffsetCurveNode.ROUND, FINE_ARCS);
        assertEquals(1, shrunk.size());
        assertFalse(crosses(shrunk.get(0)));
        assertEquals(0.25, distanceFromBoundary(filleted, shrunk.get(0)), 1e-6);
    }

    @Test
    void growingThenShrinkingByTheSameDistanceRoundsOnlyTheConcaveCorners() {
        List<double[]> closed = run(run(List.of(ELL), 0.5f, OffsetCurveNode.ROUND, FINE_ARCS), -0.5f, OffsetCurveNode.ROUND, FINE_ARCS);
        assertEquals(Polygons.area(ELL) + 0.25 * (1 - Math.PI / 4), area(closed), ROUND_AREA_TOLERANCE);
    }

    @Test
    void aSharpCornerPastTheMitreLimitIsBevelled() {
        double[] spike = {0, 0, 10, 0.5, 0, 1};
        double[] bevelled = run(List.of(spike), 0.2f, OffsetCurveNode.MITRE).get(0);
        double farthest = 0;
        for (int point = 0; point < Polygons.size(bevelled); point++) {
            farthest = Math.max(farthest, bevelled[2 * point]);
        }
        assertTrue(farthest < 10 + 2 * 0.2 + 1e-9, "tip at " + farthest);
    }

    @Test
    void zeroDistanceGivesTheCurvesBack() {
        assertShapes(1, 8.0, run(List.of(RECTANGLE), 0f, OffsetCurveNode.ROUND));
    }

    @Test
    void noCurvesGiveNoCurves() {
        MapNodeContext context = new MapNodeContext(new OffsetCurveNode());
        new OffsetCurveNode().evaluate(context);
        assertTrue(context.getOutput(OffsetCurveNode.GEOMETRY.name, GeometryBundle.class).slots().isEmpty());
    }

    private static List<double[]> run(List<double[]> loops, float distance, String join) {
        return run(loops, distance, join, 8);
    }

    private static List<double[]> run(List<double[]> loops, float distance, String join, int arcResolution) {
        OffsetCurveNode node = new OffsetCurveNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(OffsetCurveNode.CURVES.name, PlanarFixtures.curves(loops));
        context.setInput(OffsetCurveNode.DISTANCE.name, distance);
        context.setInput(OffsetCurveNode.JOIN.name, join);
        context.setInput(OffsetCurveNode.ARC_RESOLUTION.name, arcResolution);
        node.evaluate(context);
        CurveGeometry result = CurveGeometry.of(context.getOutput(OffsetCurveNode.GEOMETRY.name, GeometryBundle.class));
        return PlanarFixtures.plane(loops).loops(result);
    }

    private static void assertShapes(int loops, double area, List<double[]> result) {
        assertEquals(loops, result.size());
        assertEquals(area, area(result), AREA_TOLERANCE);
    }

    private static double area(List<double[]> loops) {
        return loops.stream().mapToDouble(Polygons::area).sum();
    }

    private static double distanceFromBoundary(double[] original, double[] offset) {
        double nearest = Double.MAX_VALUE;
        double farthest = 0;
        for (int point = 0; point < Polygons.size(offset); point++) {
            double distance = Polygons.distanceToBoundary(original, offset[2 * point], offset[2 * point + 1]);
            nearest = Math.min(nearest, distance);
            farthest = Math.max(farthest, distance);
        }
        assertEquals(nearest, farthest, 1e-6, "every point of the offset is one distance from the boundary");
        return farthest;
    }

    private static boolean crosses(double[] loop) {
        int count = Polygons.size(loop);
        for (int first = 0; first < count; first++) {
            for (int second = first + 2; second < count; second++) {
                if (first == 0 && second == count - 1) {
                    continue;
                }
                double[] a = Polygons.segment(loop, first);
                double[] b = Polygons.segment(loop, second);
                double denominator = a[2] * b[3] - a[3] * b[2];
                double along = ((b[0] - a[0]) * b[3] - (b[1] - a[1]) * b[2]) / denominator;
                double across = ((b[0] - a[0]) * a[3] - (b[1] - a[1]) * a[2]) / denominator;
                if (denominator != 0 && along > 1e-9 && along < 1 - 1e-9 && across > 1e-9 && across < 1 - 1e-9) {
                    return true;
                }
            }
        }
        return false;
    }
}
