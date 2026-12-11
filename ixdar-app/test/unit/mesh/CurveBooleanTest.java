package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.CurveBooleanNode;

/**
 * curve_boolean clips each closed curve of its first input on its own against the area of the second, and merges on union.
 */
class CurveBooleanTest {

    private static final double AREA_TOLERANCE = 1e-5;

    private static final int OVERLAPPING_GRID = 3;

    private static final List<double[]> TILING = List.of(PlanarFixtures.rectangle(0, 0, 4, 1), PlanarFixtures.rectangle(0, 1, 4, 1.02),
            PlanarFixtures.rectangle(1, 1.02, 3, 2));

    private static final List<double[]> TILING_FRAME = List.of(PlanarFixtures.rectangle(-1, -1, 5, 3));

    private static final double[] CLOCKWISE_HOLE = {4, 4, 4, 6, 6, 6, 6, 4};

    private static final List<double[]> HOLED_TOOL = List.of(PlanarFixtures.rectangle(0, 0, 10, 10), CLOCKWISE_HOLE);

    @Test
    void everyShapeIsClippedOnItsOwn() {
        assertShapes(3, 2.0, run(List.of(PlanarFixtures.rectangle(0, 0, 2, 1), PlanarFixtures.rectangle(2, 0, 4, 1),
                PlanarFixtures.rectangle(4, 0, 6, 1)), List.of(PlanarFixtures.rectangle(1, 0.5, 5, 3)), CurveBooleanNode.INTERSECTION, 0f));
    }

    @Test
    void differenceLeavesAClockwiseHoleWhereTheToolLiesInside() {
        List<double[]> result = run(List.of(PlanarFixtures.rectangle(0, 0, 4, 4)), List.of(PlanarFixtures.rectangle(1, 1, 2, 2)),
                CurveBooleanNode.DIFFERENCE, 0f);
        assertShapes(2, 15.0, result);
        assertEquals(1, result.stream().filter(loop -> Polygons.area(loop) < 0).count());
    }

    @Test
    void aHoleInTheToolIsKeptByIntersection() {
        assertShapes(2, 32.0, run(List.of(PlanarFixtures.rectangle(2, 2, 8, 8)), HOLED_TOOL, CurveBooleanNode.INTERSECTION, 0f));
    }

    @Test
    void aHoleInTheToolIsLeftForDifferenceToKeep() {
        assertShapes(1, 4.0, run(List.of(PlanarFixtures.rectangle(2, 2, 8, 8)), HOLED_TOOL, CurveBooleanNode.DIFFERENCE, 0f));
    }

    @Test
    void aHoleInTheToolIsKeptByUnion() {
        assertShapes(2, 116.0, run(List.of(PlanarFixtures.rectangle(10, 0, 12, 10)), HOLED_TOOL, CurveBooleanNode.UNION, 0f));
    }

    @Test
    void aHoleInTheShapeIsKeptByEveryOperation() {
        List<double[]> frame = List.of(PlanarFixtures.rectangle(-1, -1, 11, 11));
        List<double[]> neighbour = List.of(PlanarFixtures.rectangle(10, 0, 12, 10));
        assertShapes(2, 96.0, run(HOLED_TOOL, frame, CurveBooleanNode.INTERSECTION, 0f));
        assertShapes(2, 116.0, run(HOLED_TOOL, neighbour, CurveBooleanNode.UNION, 0f));
        assertShapes(3, 48.0, run(frame, HOLED_TOOL, CurveBooleanNode.DIFFERENCE, 0f));
        List<double[]> reversed = HOLED_TOOL.stream().map(Polygons::reversed).toList();
        assertShapes(3, 48.0, run(frame, reversed, CurveBooleanNode.DIFFERENCE, 0f));
        assertShapes(2, 96.0, run(reversed, frame, CurveBooleanNode.INTERSECTION, 0f));
    }

    @Test
    void aLoneClockwiseLoopStaysASolid() {
        assertShapes(1, 4.0, run(List.of(CLOCKWISE_HOLE), List.of(PlanarFixtures.rectangle(0, 0, 10, 10)), CurveBooleanNode.INTERSECTION, 0f));
    }

    @Test
    void overlappingToolsCountAsOneArea() {
        List<double[]> tools = List.of(PlanarFixtures.rectangle(0, 0, 2, 2), PlanarFixtures.rectangle(1, 0, 3, 2));
        assertShapes(1, 4.0, run(List.of(PlanarFixtures.rectangle(0, 0, 5, 2)), tools, CurveBooleanNode.DIFFERENCE, 0f));
    }

    @Test
    void aGridOfOverlappingToolsCountsAsOneArea() {
        List<double[]> tools = new ArrayList<>();
        for (int column = 0; column < OVERLAPPING_GRID; column++) {
            for (int row = 0; row < OVERLAPPING_GRID; row++) {
                tools.add(PlanarFixtures.rectangle(column, row, column + 1.5, row + 1.5));
            }
        }
        List<double[]> frame = List.of(PlanarFixtures.rectangle(-1, -1, 5, 5));
        assertArea(36.0 - 12.25, frame, tools, CurveBooleanNode.DIFFERENCE);
        assertArea(4.0, List.of(PlanarFixtures.rectangle(0.5, 0.5, 2.5, 2.5)), tools, CurveBooleanNode.INTERSECTION);
        assertArea(36.0, frame, tools, CurveBooleanNode.UNION);
    }

    @Test
    void unionMergesOverlappingOutlinesIntoOne() {
        assertShapes(1, 7.0, run(List.of(PlanarFixtures.rectangle(0, 0, 2, 2)), List.of(PlanarFixtures.rectangle(1, 1, 3, 3)),
                CurveBooleanNode.UNION, 0f));
    }

    @Test
    void aWallRegionWithItsOpeningsCutOutKeepsTheRestOfTheWall() {
        List<double[]> wall = List.of(PlanarFixtures.gable(1));
        List<double[]> openings = PlanarFixtures.gableOpenings(1);
        double expected = Polygons.area(wall.get(0)) - openings.stream().mapToDouble(Polygons::area).sum();
        List<double[]> stones = List.of(PlanarFixtures.rectangle(-6, -1, 6, 4.5), PlanarFixtures.rectangle(-6, 4.5, 6, 9));
        List<double[]> clipped = run(run(stones, wall, CurveBooleanNode.INTERSECTION, 0f), openings, CurveBooleanNode.DIFFERENCE, 0f);
        assertEquals(expected, clipped.stream().mapToDouble(Polygons::area).sum(), AREA_TOLERANCE);
    }

    @Test
    void aThinPieceJoinsTheNeighbourItSharesTheLongestBoundaryWith() {
        List<double[]> result = run(TILING, TILING_FRAME, CurveBooleanNode.INTERSECTION, 0.05f);
        assertEquals(2, result.size());
        assertEquals(List.of(1.96, 4.08), result.stream().map(Polygons::area).map(area -> Math.round(area * 100) / 100.0).sorted().toList());
    }

    @Test
    void aThinPieceNoOtherPieceTouchesStays() {
        assertShapes(1, 0.08, run(List.of(TILING.get(1)), TILING_FRAME, CurveBooleanNode.INTERSECTION, 0.05f));
    }

    @Test
    void zeroMinWidthLeavesEveryPieceAlone() {
        assertEquals(3, run(TILING, TILING_FRAME, CurveBooleanNode.INTERSECTION, 0f).size());
    }

    @Test
    void noCurvesGiveNoCurves() {
        MapNodeContext context = new MapNodeContext(new CurveBooleanNode());
        new CurveBooleanNode().evaluate(context);
        assertTrue(context.getOutput(CurveBooleanNode.GEOMETRY.name, GeometryBundle.class).slots().isEmpty());
    }

    /**
     * Runs the node on two sets of polygons.
     *
     * @param shapes    the first input
     * @param tools     the second input
     * @param operation the operation
     * @param minWidth  the node's min_width
     * @return the loops of the output
     */
    private static List<double[]> run(List<double[]> shapes, List<double[]> tools, String operation, float minWidth) {
        CurveBooleanNode node = new CurveBooleanNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(CurveBooleanNode.A.name, PlanarFixtures.curves(shapes));
        context.setInput(CurveBooleanNode.B.name, PlanarFixtures.curves(tools));
        context.setInput(CurveBooleanNode.OPERATION.name, operation);
        context.setInput(CurveBooleanNode.MIN_WIDTH.name, minWidth);
        node.evaluate(context);
        return PlanarFixtures.loops(context.getOutput(CurveBooleanNode.GEOMETRY.name, GeometryBundle.class));
    }

    private static void assertArea(double area, List<double[]> shapes, List<double[]> tools, String operation) {
        assertEquals(area, run(shapes, tools, operation, 0f).stream().mapToDouble(Polygons::area).sum(), AREA_TOLERANCE);
    }

    private static void assertShapes(int loops, double area, List<double[]> result) {
        assertEquals(loops, result.size());
        assertEquals(area, result.stream().mapToDouble(Polygons::area).sum(), AREA_TOLERANCE);
    }
}
