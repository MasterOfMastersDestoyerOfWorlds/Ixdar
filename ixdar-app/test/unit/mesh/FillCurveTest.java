package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.nodes.curve.FillCurveNode;

/**
 * fill_curve turns closed curves into faces that face +Z for a counter-clockwise outline, tile the outline's area and leave its
 * holes open.
 */
class FillCurveTest {

    private static final double AREA_TOLERANCE = 1e-4;

    private static final double REGION_AREA_TOLERANCE = 1e-3;

    @Test
    void aConvexOutlineIsOneFace() {
        MeshTopology mesh = fill(List.of(PlanarFixtures.rectangle(0, 0, 3, 2))).mesh();
        assertEquals(1, mesh.faceCount());
        assertEquals(6.0, PlanarFixtures.faceAreas(mesh)[0], AREA_TOLERANCE);
    }

    @Test
    void aNotchedOutlineTilesItsAreaWithFacesFacingOutward() {
        double[] lShape = {0, 0, 4, 0, 4, 1, 1, 1, 1, 4, 0, 4};
        double[] areas = PlanarFixtures.faceAreas(fill(List.of(lShape)).mesh());
        assertEquals(7.0, Arrays.stream(areas).sum(), AREA_TOLERANCE);
        assertTrue(Arrays.stream(areas).allMatch(area -> area > 0));
    }

    @Test
    void aNotchedOutlineIsOneConnectedPatch() {
        double[] uShape = {0, 0, 5, 0, 5, 3, 3, 3, 3, 1, 2, 1, 2, 3, 0, 3};
        MeshTopology mesh = fill(List.of(uShape)).mesh();
        assertTrue(mesh.faceCount() > 1);
        assertEquals(uShape.length / 2, mesh.vertexCount());
    }

    @Test
    void insetPullsAShapeTowardItsCentreAsOneGap() {
        FillCurveNode node = new FillCurveNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(FillCurveNode.CURVES.name, PlanarFixtures.curves(List.of(PlanarFixtures.rectangle(0, 0, 4, 2))));
        context.setInput(FillCurveNode.INSET.name, 0.25f);
        node.evaluate(context);
        MeshTopology mesh = context.getOutput(FillCurveNode.GEOMETRY.name, GeometryBundle.class).mesh();
        assertEquals(4.5, PlanarFixtures.faceAreas(mesh)[0], AREA_TOLERANCE);
    }

    @Test
    void aHoleStaysOpen() {
        double[] hole = {1, 1, 1, 3, 3, 3, 3, 1};
        MeshTopology mesh = fill(List.of(PlanarFixtures.rectangle(0, 0, 4, 4), hole)).mesh();
        double[] areas = PlanarFixtures.faceAreas(mesh);
        assertEquals(12.0, Arrays.stream(areas).sum(), AREA_TOLERANCE);
        assertTrue(Arrays.stream(areas).allMatch(area -> area > 0));
        assertTrue(mesh.faceCount() > 1);
    }

    @Test
    void faceKnowsTheShapeItFills() {
        MapNodeContext context = new MapNodeContext(new FillCurveNode());
        context.setInput(FillCurveNode.CURVES.name, PlanarFixtures.curves(List.of(PlanarFixtures.rectangle(0, 0, 1, 1), PlanarFixtures.rectangle(5, 0, 6, 1))));
        new FillCurveNode().evaluate(context);
        FloatField shape = context.getOutput(FillCurveNode.RESULT.name, FloatField.class);
        assertEquals(List.of(0f, 1f), List.of(shape.get(0), shape.get(1)));
    }

    @Test
    void aHoleLevelWithACornerOfTheOutlineFillsAroundIt() {
        assertFillsRegion("7.945 7.831 7.923 8.994 5.43 7.72 2.008 11.077 -2.305 9.761 -3.592 0.768 | 0.59 5.23 -1.9 7.67 0.54 10.16 3.03 7.72");
    }

    @Test
    void twoHolesLevelWithEachOthersCornersFill() {
        assertFillsRegion("10.378 0.719 20.672 6.711 10.897 13.432 0.579 6.99 | 7.93 3.55 10.37 6.03 12.85 3.59 10.41 1.11 | 15.21 8.51 17.7 6.07 15.26 3.59 12.77 6.03");
    }

    @Test
    void aHoleLevelWithAReflexCornerTouchingItsRayFills() {
        assertFillsRegion("9.19 10.22 8.93 10.66 4.34 10.32 0.03 7.85 2.83 0.87 8.91 5.91 11.88 5.64 11.09 5.97 | 5.98 5.91 5.3 3.57 3.95 3.57 3.28 5.91 3.95 8.25 5.3 8.25");
    }

    @Test
    void aSecondHoleBridgesToTheFirstHolesBridgeCorner() {
        assertFillsRegion("18.31 13.7 0.65 5.5 6.72 0.23 15.74 2.09 | 14.66 6.98 12.75 5.21 10.84 6.98 12.75 8.76 | 13.98 10.46 13.45 9.84 12.91 10.46 13.45 11.09");
    }

    /** The loops are separated by bars, packed xy: the counter-clockwise outline first, then its clockwise holes. */
    private static void assertFillsRegion(String packedLoops) {
        List<double[]> loops = Arrays.stream(packedLoops.split("\\|")).map(loop -> Arrays.stream(loop.trim().split(" ")).mapToDouble(Double::parseDouble).toArray()).toList();
        double expected = loops.stream().mapToDouble(Polygons::area).sum();
        MeshTopology mesh = fill(loops).mesh();
        assertEquals(expected, Arrays.stream(PlanarFixtures.faceAreas(mesh)).map(Math::abs).sum(), REGION_AREA_TOLERANCE);
        assertTrue(mesh.faceCount() > 1);
    }

    private static GeometryBundle fill(List<double[]> loops) {
        FillCurveNode node = new FillCurveNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(FillCurveNode.CURVES.name, PlanarFixtures.curves(loops));
        node.evaluate(context);
        return context.getOutput(FillCurveNode.GEOMETRY.name, GeometryBundle.class);
    }
}
