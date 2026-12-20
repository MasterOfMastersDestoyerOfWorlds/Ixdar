package benchmark;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshProjection;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.primitives.QuadSphereMeshNode;

public final class RaycastBenchmark {
    /** Measures one dense field query with every origin inside the projected disc. */
    @Test
    public void castParallelGridOntoSphere() {
        GeometryBundle ball = new MapNodeContext(new QuadSphereMeshNode())
                .with(QuadSphereMeshNode.RESOLUTION, 64).with(QuadSphereMeshNode.SIZE, 2f).eval()
                .output(QuadSphereMeshNode.MESH, GeometryBundle.class);
        int side = 256;
        PackedPoints origins = new PackedPoints(side * side);
        PackedPoints directions = new PackedPoints(side * side);
        for (int index = 0; index < origins.size(); index++) {
            origins.set(index, (index % side + 0.5f) / side - 0.5f, (index / side + 0.5f) / side - 0.5f, -2f);
            directions.set(index, 0f, 0f, 1f);
        }
        MeshProjection projection = MeshProjection.cast(origins, directions, ball.mesh(), false);
        for (float distance : projection.offset) {
            assertTrue(distance > 0f && distance < 2f);
        }
    }
}
