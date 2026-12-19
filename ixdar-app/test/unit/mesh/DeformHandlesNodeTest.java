package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.nodes.modifier.DeformHandlesNode;
import ixdar.nodegraph.nodes.primitives.GridMeshNode;

class DeformHandlesNodeTest {
    private static final String CENTERS = "0,0,0;1,0,0";
    private static final String MOVE = "0,1,0;0,0,0";
    private static final String ORIGIN = "0,0,0";
    private static final float EPSILON = 1e-6f;

    private final DeformHandlesNode node = new DeformHandlesNode();
    private final GeometryBundle base = GeometryBundle.ofMesh(GridMeshNode.build(2, 2, 1f, 1f, false));

    @Test
    void honorsPinAndNewTargetsWithoutChangingTheSource() {
        for (int step = 1; step <= 2; step++) {
            var result = deform(CENTERS, "0," + step + ",0;0,0,0", 2f).mesh();
            assertEquals(base.mesh().faceCount(), result.faceCount());
            assertEquals(base.mesh().vertexCount(), result.vertexCount());
            for (int index = 0; index < result.vertexCount(); index++) {
                int vertexId = result.vertexIdAt(index);
                var before = base.mesh().vertexPosition(vertexId);
                var after = result.vertexPosition(vertexId);
                assertEquals(0f, before.y);
                assertEquals(before.x, after.x);
                assertEquals(before.z, after.z);
                if (before.z == 0 && before.x >= 0) {
                    assertEquals(before.x == 0 ? step : 0, after.y, EPSILON);
                }
            }
        }
    }

    @Test
    void changingTheRadiusRebuildsTheSystemAndLeavesTheExteriorFixed() {
        deform(CENTERS, MOVE, 2f);
        var result = deform(CENTERS, MOVE, 1f).mesh();
        for (int index = 0; index < result.vertexCount(); index++) {
            var point = result.vertexPosition(result.vertexIdAt(index));
            assertEquals(point.x == 0 && point.z == 0 ? 1 : 0, point.y, EPSILON);
        }
    }

    @Test
    void rejectsAmbiguousOrInvalidConstraints() {
        assertThrows(IllegalArgumentException.class, () -> deform(CENTERS, ORIGIN, 1f));
        assertThrows(IllegalArgumentException.class, () -> deform("0,0,0;0,0,0", MOVE, 1f));
        assertThrows(IllegalArgumentException.class, () -> deform(CENTERS, MOVE, 0f));
        assertThrows(IllegalArgumentException.class, () -> deform(ORIGIN, "NaN,0,0", 1f));
    }

    @Test
    void masksIndividualVerticesAndReordersCenters() {
        var original = deform(CENTERS, MOVE, 2f).mesh();
        var reversed = deform("1,0,0;0,0,0", "0,0,0;0,1,0", 2f).mesh();
        float[] mask = new float[original.vertexCount()];
        for (int index = 0; index < mask.length; index++) {
            mask[index] = index % 2;
        }
        var masked = new MapNodeContext(node)
                .with(DeformHandlesNode.GEOMETRY, base)
                .with(DeformHandlesNode.HANDLES, CENTERS)
                .with(DeformHandlesNode.OFFSETS, MOVE)
                .with(DeformHandlesNode.RADIUS, 2f)
                .with(DeformHandlesNode.STRENGTH, new FloatField(mask))
                .eval().output(DeformHandlesNode.RESULT, GeometryBundle.class).mesh();
        for (int index = 0; index < mask.length; index++) {
            int vertexId = original.vertexIdAt(index);
            float height = original.vertexPosition(vertexId).y;
            assertEquals(height, reversed.vertexPosition(vertexId).y, EPSILON);
            assertEquals(height * mask[index], masked.vertexPosition(vertexId).y, EPSILON);
        }
    }

    @Test
    void acceptsTheLimitAndRejectsOneMore() {
        StringBuilder handles = new StringBuilder();
        StringBuilder offsets = new StringBuilder();
        for (int index = 0; index < DeformHandlesNode.MAX_HANDLES; index++) {
            handles.append(index).append(",0,0;");
            offsets.append("0,1,0;");
        }
        var mesh = deform(handles.toString(), offsets.toString(), 1f).mesh();
        assertEquals(base.mesh().vertexCount(), mesh.vertexCount());
        handles.append("-1,0,0");
        offsets.append(ORIGIN);
        assertThrows(IllegalArgumentException.class, () -> deform(handles.toString(), offsets.toString(), 1f));
    }

    private GeometryBundle deform(String handles, String offsets, float radius) {
        return new MapNodeContext(node)
                .with(DeformHandlesNode.GEOMETRY, base)
                .with(DeformHandlesNode.HANDLES, handles)
                .with(DeformHandlesNode.OFFSETS, offsets)
                .with(DeformHandlesNode.RADIUS, radius)
                .eval()
                .output(DeformHandlesNode.RESULT, GeometryBundle.class);
    }
}
