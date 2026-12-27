package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.graphics.render.model.HalfEdgeCompiledMeshData;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.graphics.render.model.MeshShadows;

class MeshShadowsTest {
    private static final int SIDE = 65;
    private static final int CENTRE = SIDE * SIDE / 2 * 4;
    private static final int MAX_DEPTH = 65535;
    private static final int STRIDE = HalfEdgeMeshRuntime.VERTEX_STRIDE;

    private HalfEdgeCompiledMeshData planes(int... indices) {
        float[] vertices = new float[6 * STRIDE];
        for (int layer = 0; layer < 2; layer++) {
            int start = layer * 3 * STRIDE;
            for (int corner = 0; corner < 3; corner++) {
                int offset = start + corner * STRIDE;
                vertices[offset] = corner - 1;
                vertices[offset + 1] = layer * 0.25f;
                vertices[offset + 2] = corner == 1 ? 1 : -1;
            }
        }
        return new HalfEdgeCompiledMeshData(vertices, indices, new int[6], 6, indices.length / 3,
                new Vector3f(-1), new Vector3f(1), new Vector3f(), 2);
    }

    @Test
    void overheadSlabShadowsBothRaysRegardlessOfOrderAndWinding() {
        MeshShadows floor = new MeshShadows(planes(0, 1, 2), SIDE);
        MeshShadows roof = new MeshShadows(planes(0, 1, 2, 3, 4, 5), SIDE);
        MeshShadows reversed = new MeshShadows(planes(5, 4, 3, 2, 1, 0), SIDE);
        for (int channel : new int[] {0, 2}) {
            int index = CENTRE + channel;
            int flat = Byte.toUnsignedInt(floor.image.rgba[index]) * 256 + Byte.toUnsignedInt(floor.image.rgba[index + 1]);
            int raised = Byte.toUnsignedInt(roof.image.rgba[index]) * 256 + Byte.toUnsignedInt(roof.image.rgba[index + 1]);
            assertEquals(MAX_DEPTH * 0.5, flat, 1);
            assertTrue(raised > flat);
            assertEquals(0, roof.image.rgba[channel]);
            assertEquals(roof.image.rgba[index], reversed.image.rgba[index]);
            assertEquals(roof.image.rgba[index + 1], reversed.image.rgba[index + 1]);
        }
    }

    @Test
    void degenerateTrianglesLeaveMapEmpty() {
        assertArrayEquals(new byte[SIDE * SIDE * 4], new MeshShadows(planes(1, 1, 1), SIDE).image.rgba);
        assertThrows(IllegalArgumentException.class, () -> new MeshShadows(planes(), 0));
    }
}
