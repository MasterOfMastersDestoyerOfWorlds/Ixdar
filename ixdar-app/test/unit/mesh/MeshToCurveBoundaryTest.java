package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.MeshToCurveNode;

/**
 * mesh_to_curve in BOUNDARY mode gives one closed curve for every separate boundary, not only the first it finds, each running with the
 * faces' winding: outlines counter-clockwise and holes clockwise.
 */
class MeshToCurveBoundaryTest {

    private static final String BOUNDARY = "BOUNDARY";

    private static final float[][] THREE_SQUARES = {{0, 0}, {1, 0}, {1, 1}, {0, 1}, {1, 0}, {2, 0}, {2, 1}, {1, 1}, {5, 0}, {6, 0},
            {6, 1}, {5, 1}};

    private static final int[] THREE_SQUARES_CORNERS = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};

    private static final float[][] TOUCHING_SQUARES = {{0, 0}, {1, 0}, {1, 1}, {0, 1}, {2, 1}, {2, 2}, {1, 2}};

    private static final int[] TOUCHING_SQUARES_CORNERS = {0, 1, 2, 3, 2, 4, 5, 6};

    private static final float[][] FRAME = {{0, 0}, {4, 0}, {4, 4}, {0, 4}, {1, 1}, {3, 1}, {3, 3}, {1, 3}};

    private static final int[] FRAME_CORNERS = {0, 1, 5, 4, 1, 2, 6, 5, 2, 3, 7, 6, 3, 0, 4, 7};

    @Test
    void everyIslandGetsItsOwnClosedLoop() {
        CurveGeometry curves = boundaryOf(THREE_SQUARES, new int[] {4, 4, 4}, THREE_SQUARES_CORNERS);
        assertEquals(List.of(1.0, 1.0, 1.0), areas(curves));
        for (int curve = 0; curve < 3; curve++) {
            assertEquals(4, curves.pointCount(curve));
            assertTrue(curves.closed[curve]);
        }
    }

    @Test
    void squaresTouchingAtACornerGiveTwoCounterClockwiseLoops() {
        assertEquals(List.of(1.0, 1.0), areas(boundaryOf(TOUCHING_SQUARES, new int[] {4, 4}, TOUCHING_SQUARES_CORNERS)));
    }

    @Test
    void aHoleRunsClockwiseAndItsOutlineCounterClockwise() {
        assertEquals(List.of(-4.0, 16.0), areas(boundaryOf(FRAME, new int[] {4, 4, 4, 4}, FRAME_CORNERS)));
    }

    private static CurveGeometry boundaryOf(float[][] corners, int[] faceSizes, int[] indices) {
        PackedPoints points = new PackedPoints(corners.length);
        for (int corner = 0; corner < corners.length; corner++) {
            points.set(corner, corners[corner][0], corners[corner][1], 0f);
        }
        MapNodeContext context = new MapNodeContext(new MeshToCurveNode());
        context.setInput(MeshToCurveNode.GEOMETRY.name, GeometryBundle.ofMesh(HalfEdgeMeshOps.bulkAllocateMixed(points, faceSizes, indices)));
        context.setInput(MeshToCurveNode.SOURCE.name, BOUNDARY);
        new MeshToCurveNode().evaluate(context);
        return CurveGeometry.of(context.getOutput(MeshToCurveNode.GEOMETRY_OUT.name, GeometryBundle.class));
    }

    private static List<Double> areas(CurveGeometry curves) {
        return IntStream.range(0, curves.curveCount()).mapToObj(curve -> {
            double[] flat = new double[2 * curves.pointCount(curve)];
            for (int point = 0; point < curves.pointCount(curve); point++) {
                flat[2 * point] = curves.curvePositions(curve).get(point, 0);
                flat[2 * point + 1] = curves.curvePositions(curve).get(point, 1);
            }
            return Math.round(Polygons.area(flat) * 1e6) / 1e6;
        }).sorted().toList();
    }
}
