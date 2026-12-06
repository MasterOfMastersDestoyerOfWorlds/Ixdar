package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.MeshToCurveNode;

/**
 * mesh_to_curve in BOUNDARY mode gives one closed curve for every separate boundary, not only the first it finds.
 */
class MeshToCurveBoundaryTest {

    private static final float[][] THREE_SQUARES = {{0, 0}, {1, 0}, {1, 1}, {0, 1}, {1, 0}, {2, 0}, {2, 1}, {1, 1}, {5, 0}, {6, 0},
            {6, 1}, {5, 1}};

    @Test
    void everyIslandGetsItsOwnClosedLoop() {
        MapNodeContext context = PlanarFixtures.evaluateOnIslands(new MeshToCurveNode(), MeshToCurveNode.GEOMETRY.name, THREE_SQUARES,
                new int[] {4, 4, 4},MeshToCurveNode.SOURCE.name, "BOUNDARY");
        CurveGeometry curves = CurveGeometry.of(context.getOutput(MeshToCurveNode.GEOMETRY_OUT.name, GeometryBundle.class));
        assertEquals(3, curves.curveCount());
        for (int curve = 0; curve < 3; curve++) {
            assertEquals(4, curves.pointCount(curve));
            assertTrue(curves.closed[curve]);
        }
    }
}
