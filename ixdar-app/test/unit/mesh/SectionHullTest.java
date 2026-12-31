package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.geometry.ConvexHullNode;

class SectionHullTest {
    private static final PackedPoints TETRAHEDRON = GeometryFixtures.points(0,0,0, 1,0,0, 0,1,0, 0,0,1);

    @Test
    void pointCannotBoundAnArea() {
        rejectedOutline(GeometryFixtures.points(0, 0, 0));
    }

    @Test
    void lineCannotBoundAnArea() {
        var points = GeometryFixtures.points(1,1,1, 2,2,2, 3,3,3);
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
        CurveGeometry input = CurveGeometry.of(GeometryFixtures.geometry("section_outlines.dsl"));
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
