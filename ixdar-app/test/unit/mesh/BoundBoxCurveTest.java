package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.data.BoundBoxNode;

/**
 * bound_box measures a geometry that holds only curves, such as the result of curve_boolean, by its curve points.
 */
class BoundBoxCurveTest {

    @Test
    void curveOnlyGeometryHasABox() {
        GeometryBundle curves = GeometryBundle.empty().withSlot(CurveGeometry.SLOT,
                GeometryFixtures.planar(new float[] {-2f, 1f, 3f, 1f, 3f, 4f, -2f, 4f}, true));
        BoundBoxNode node = new BoundBoxNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(BoundBoxNode.GEOMETRY.name, curves);
        node.evaluate(context);
        Vector3Value min = context.getOutput(BoundBoxNode.MIN.name, Vector3Value.class);
        Vector3Value max = context.getOutput(BoundBoxNode.MAX.name, Vector3Value.class);
        assertEquals(-2f, min.x(), 1e-6);
        assertEquals(1f, min.y(), 1e-6);
        assertEquals(3f, max.x(), 1e-6);
        assertEquals(4f, max.y(), 1e-6);
    }
}
