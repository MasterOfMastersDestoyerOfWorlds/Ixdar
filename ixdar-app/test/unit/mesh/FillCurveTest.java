package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.nodes.curve.FillCurveNode;

/**
 * fill_curve turns closed curves into faces that face +Z for a counter-clockwise outline, tile the outline's area and leave its
 * holes open.
 */
class FillCurveTest {

    private static final double AREA_TOLERANCE = 1e-4;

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

    private static GeometryBundle fill(List<double[]> loops) {
        FillCurveNode node = new FillCurveNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(FillCurveNode.CURVES.name, PlanarFixtures.curves(loops));
        node.evaluate(context);
        return context.getOutput(FillCurveNode.GEOMETRY.name, GeometryBundle.class);
    }
}
