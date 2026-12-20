package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.geometry.ConvexHullNode;

class SectionHullTest {
    private static final PackedPoints TETRAHEDRON = PackedPoints.view(new float[] {0,0,0, 1,0,0, 0,1,0, 0,0,1}, 0, 3);

    @Test
    void pointCannotBoundAnArea() {
        rejectedOutline(new PackedPoints(1));
    }

    @Test
    void lineCannotBoundAnArea() {
        var points = PackedPoints.view(new float[] {1,1,1, 2,2,2, 3,3,3}, 0, 3);
        rejectedOutline(points);
    }

    @Test
    void spatialSplineRequiresExplicitSolid() {
        rejectedOutline(TETRAHEDRON);
        var context = hull(CurveGeometry.singlePolyline(TETRAHEDRON, false)).with(ConvexHullNode.SOLID, true);
        var solid = context.eval().output(ConvexHullNode.MESH, GeometryBundle.class).mesh();
        assertEquals(4, solid.vertexCount());
        assertTrue(solid.signedVolume() > 0);
    }

    @Test
    void independentPlanesKeepCornersAndOrientation() {
        PackedPoints flat = PackedPoints.view(new float[] {0,0,0, 2,0,0, 1,1,0, 2,2,0, 0,2,0, 0,0,0}, 0, 3);
        PackedPoints inclined = PackedPoints.view(new float[] {0,0,5, 0,2,5, 1,2,6, 1,0,6}, 0, 3);
        CurveGeometry input = CurveGeometry.of(List.of(flat, inclined), new boolean[] {true, false});
        CurveGeometry result = CurveGeometry.of(hull(input).eval().output(ConvexHullNode.CURVES, GeometryBundle.class));
        assertEquals(2, result.curveCount());
        for (int curve = 0; curve < 2; curve++) {
            assertTrue(result.closed[curve]);
            assertEquals(4, result.pointCount(curve));
            double[] before = input.windingVector(curve);
            double[] after = result.windingVector(curve);
            assertTrue(before[0] * after[0] + before[1] * after[1] + before[2] * after[2] > 0);
        }
    }

    private static void rejectedOutline(PackedPoints points) {
        var context = hull(CurveGeometry.singlePolyline(points, false));
        assertThrows(IllegalArgumentException.class, context::eval);
    }

    private static MapNodeContext hull(CurveGeometry input) {
        return new MapNodeContext(new ConvexHullNode()).with(ConvexHullNode.GEOMETRY,
                GeometryBundle.empty().withSlot(CurveGeometry.SLOT, input));
    }
}
