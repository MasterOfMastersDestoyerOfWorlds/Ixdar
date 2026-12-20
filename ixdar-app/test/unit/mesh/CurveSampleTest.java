package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.curve.ResampleCurveNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

class CurveSampleTest {
    private static final String FACTOR = ResampleCurveNode.AT_FACTOR;

    @Test
    void sampleNormal() throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource("""
                path = circle_curve(radius=2)
                sample = resample_curve(curve=path.geometry, mode=AT_FACTOR, at=0.25)
                """);
        Vector3Value normal = (Vector3Value) runtime.executeGraphResult("sample", "normal");
        assertEquals(1f, normal.x() * normal.x() + normal.y() * normal.y() + normal.z() * normal.z(), 1e-5);
    }

    @Test
    void unevenOpenSplineClampsAndSkipsRepeatedPoints() {
        assertEquals(2f, sample(0, FACTOR, 0.5f).x());
        assertEquals(3f, sample(0, ResampleCurveNode.AT_DISTANCE, 3f).x());
        assertEquals(4f, sample(0, FACTOR, 2f).x());
    }

    @Test
    void closedSeamAndInvalidIndex() {
        assertEquals(sample(1, FACTOR, 0f), sample(1, FACTOR, 1f));
        assertEquals(5f, sample(1, FACTOR, 1f).y());
        assertThrows(IllegalArgumentException.class, () -> sample(2, FACTOR, 0f));
    }

    private static Vector3Value sample(int spline, String mode, float at) {
        PackedPoints open = PackedPoints.view(new float[] {0,0,0, 1,0,0, 1,0,0, 4,0,0}, 0, 3);
        PackedPoints loop = PackedPoints.view(new float[] {0,5,0, 1,5,0, 1,6,0, 0,6,0}, 0, 3);
        CurveGeometry curves = CurveGeometry.of(List.of(open, loop), new boolean[] {false, true});
        ResampleCurveNode node = new ResampleCurveNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(ResampleCurveNode.CURVE.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curves));
        context.setInput(ResampleCurveNode.SPLINE.name, spline);
        context.setInput(ResampleCurveNode.MODE.name, mode);
        context.setInput(ResampleCurveNode.AT.name, at);
        node.evaluate(context);
        Vector3Value tangent = context.getOutput(ResampleCurveNode.TANGENT.name, Vector3Value.class);
        Vector3Value normal = context.getOutput(ResampleCurveNode.NORMAL.name, Vector3Value.class);
        assertEquals(0f, tangent.x() * normal.x() + tangent.y() * normal.y() + tangent.z() * normal.z(), 1e-5);
        return context.getOutput(ResampleCurveNode.POSITION.name, Vector3Value.class);
    }
}
