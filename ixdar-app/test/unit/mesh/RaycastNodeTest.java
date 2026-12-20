package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.data.RaycastNode;
import ixdar.nodegraph.nodes.modifier.ShrinkwrapMeshNode;

class RaycastNodeTest {
    @Test
    void preservesTheSourceWhileProjectingBackwards() {
        GeometryBundle source = sheets(0f);
        new MapNodeContext(new ShrinkwrapMeshNode())
                .with(ShrinkwrapMeshNode.GEOMETRY, source)
                .with(ShrinkwrapMeshNode.TARGET, sheets(-1f)).eval();
        assertEquals(0f, source.mesh().packedPositions(null).get(0, 2), 1e-5f);
    }

    private static GeometryBundle sheets(float... heights) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        for (float height : heights) {
            int start = mesh.vertexCount();
            float radius = height == 0f ? 0.25f : 1f;
            mesh.addVertex(-radius, -radius, height);
            mesh.addVertex(radius, -radius, height);
            mesh.addVertex(0f, radius, height);
            mesh.addFace(start, start + 1, start + 2);
        }
        mesh.computeNormals();
        return GeometryBundle.ofMesh(mesh);
    }

    @Test
    void nearestEitherWayCannotRecoverTheForwardHit() {
        GeometryBundle result = new MapNodeContext(new ShrinkwrapMeshNode())
                .with(ShrinkwrapMeshNode.GEOMETRY, sheets(0f))
                .with(ShrinkwrapMeshNode.TARGET, sheets(-1f, 2f, 3f)).eval()
                .output(ShrinkwrapMeshNode.GEOMETRY_OUT, GeometryBundle.class);
        assertEquals(-1f, result.mesh().packedPositions(null).get(0, 2), 1e-5f);
    }

    @Test
    void returnsNearestForwardHitAndMissDefaults() {
        GeometryBundle source = sheets(0f);
        for (int sign = -1; sign <= 1; sign++) {
            MapNodeContext query = new MapNodeContext(new RaycastNode())
                    .with(RaycastNode.GEOMETRY, source)
                    .with(RaycastNode.TARGET, sheets(-1f, 2f, 3f))
                    .with(RaycastNode.DIRECTION, new Vector3Value(0f, 0f, sign * 4f)).eval();
            float height = sign > 0 ? 2f : sign;
            assertEquals(sign != 0, query.output(RaycastNode.HIT, BoolField.class).data()[0]);
            assertEquals(height, query.output(RaycastNode.POSITION, Vector3Field.class).getZ(0), 1e-5f);
            assertEquals(Math.abs(height), query.output(RaycastNode.DISTANCE, FloatField.class).data()[0], 1e-5f);
            assertEquals(Math.abs(sign), query.output(RaycastNode.NORMAL, Vector3Field.class).getZ(0), 1e-5f);
            assertEquals(0f, source.mesh().packedPositions(null).get(0, 2), 1e-5f);
        }
    }
}
