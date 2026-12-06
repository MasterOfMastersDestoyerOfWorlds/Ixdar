package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.polygon2d.PolygonBoolean;
import ixdar.geometry.polygon2d.Polygons;

/**
 * The polygon boolean curve_boolean is built on: areas add up, edges that lie along each other do not break a result, a polygon
 * inside another leaves a hole, and a region with a hole can be an operand.
 */
class PolygonBooleanTest {

    private static final double AREA_TOLERANCE = 1e-9;

    @Test
    void overlappingSquaresIntersectInTheirOverlap() {
        assertEquals(1.0, totalArea(PolygonBoolean.intersection(List.of(square(0, 0, 2, 2)), List.of(square(1, 1, 3, 3)))), AREA_TOLERANCE);
    }

    @Test
    void differenceAndIntersectionPartitionTheSubject() {
        double[] stone = square(0, 0, 4, 1);
        double[] diamond = {2, -0.25, 2.75, 0.5, 2, 1.25, 1.25, 0.5};
        double kept = totalArea(PolygonBoolean.difference(List.of(stone), List.of(diamond)));
        double cut = totalArea(PolygonBoolean.intersection(List.of(stone), List.of(diamond)));
        assertEquals(Polygons.area(stone), kept + cut, AREA_TOLERANCE);
        assertTrue(cut > 0 && kept > 0);
    }

    @Test
    void differenceThatSplitsASquareGivesTwoPieces() {
        List<double[]> pieces = PolygonBoolean.difference(List.of(square(0, 0, 3, 1)), List.of(square(1, -1, 2, 2)));
        assertEquals(2.0, totalArea(pieces), AREA_TOLERANCE);
        assertEquals(2, pieces.size());
    }

    @Test
    void differenceAgainstANeighbourSharingAnEdgeKeepsTheSubject() {
        assertEquals(1.0, totalArea(PolygonBoolean.difference(List.of(square(0, 0, 1, 1)), List.of(square(1, 0, 2, 1)))), AREA_TOLERANCE);
    }

    @Test
    void differenceAgainstASameSizedPolygonIsEmpty() {
        assertTrue(PolygonBoolean.difference(List.of(square(0, 0, 1, 1)), List.of(square(0, 0, 1, 1))).isEmpty());
    }

    @Test
    void differenceAlongAPartlySharedEdgeRemovesTheOverlap() {
        assertEquals(1.0, totalArea(PolygonBoolean.difference(List.of(square(0, 0, 2, 1)), List.of(square(0, 0, 1, 1)))), AREA_TOLERANCE);
    }

    @Test
    void unionOfNeighboursSharingAnEdgeIsOneLoop() {
        List<double[]> joined = PolygonBoolean.union(List.of(square(0, 0, 1, 1)), List.of(square(1, 0, 2, 1)));
        assertEquals(List.of(2.0, 4.0), List.of(totalArea(joined), (double) Polygons.size(joined.get(0))));
        assertEquals(1, joined.size());
    }

    @Test
    void polygonInsideAnotherLeavesAClockwiseHole() {
        List<double[]> ring = PolygonBoolean.difference(List.of(square(0, 0, 4, 4)), List.of(square(1, 1, 2, 2)));
        assertEquals(List.of(2, 15.0), List.of(ring.size(), totalArea(ring)));
    }

    @Test
    void aRegionWithAHoleIsAnOperand() {
        List<double[]> ring = PolygonBoolean.difference(List.of(square(0, 0, 4, 4)), List.of(square(1, 1, 3, 3)));
        assertEquals(5.0, totalArea(PolygonBoolean.intersection(List.of(square(0, 0, 4, 1.5)), ring)), AREA_TOLERANCE);
        assertEquals(24.0, totalArea(PolygonBoolean.difference(List.of(square(-1, -1, 5, 5)), ring)), AREA_TOLERANCE);
    }

    @Test
    void minimumWidthOfARectangleIsItsShortSide() {
        assertEquals(0.25, Polygons.minimumWidth(square(0, 0, 3, 0.25)), AREA_TOLERANCE);
    }

    /**
     * A counter-clockwise axis-aligned rectangle.
     *
     * @param x0 left
     * @param y0 bottom
     * @param x1 right
     * @param y1 top
     * @return packed xy
     */
    private static double[] square(double x0, double y0, double x1, double y1) {
        return PlanarFixtures.rectangle(x0, y0, x1, y1);
    }

    /**
     * Sum of the signed areas of loops, so a hole subtracts.
     *
     * @param loops the loops
     * @return the net area
     */
    private static double totalArea(List<double[]> loops) {
        return loops.stream().mapToDouble(Polygons::area).sum();
    }
}
