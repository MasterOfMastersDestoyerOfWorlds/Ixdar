package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.modifier.ShrinkwrapMeshNode;
import ixdar.nodegraph.nodes.primitives.QuadSphereMeshNode;

/**
 * Times {@code shrinkwrap} along normals: a fine sphere wrapped onto a larger fine sphere, the size of a plate's form
 * pressed onto a body. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=ShrinkwrapBenchmark
 * </pre>
 */
public final class ShrinkwrapBenchmark {

    private static final int RESOLUTION = 128;

    private static final int REPEATS = 10;

    /**
     * Wraps the sphere several times; every run keeps every vertex.
     */
    @Test
    public void wrapSphereOntoLargerSphere() {
        MapNodeContext ball = new MapNodeContext(new QuadSphereMeshNode())
                .with(QuadSphereMeshNode.RESOLUTION, RESOLUTION);
        GeometryBundle inner = ball.with(QuadSphereMeshNode.SIZE, 1f).eval()
                .output(QuadSphereMeshNode.MESH, GeometryBundle.class);
        GeometryBundle outer = ball.with(QuadSphereMeshNode.SIZE, 3f).eval()
                .output(QuadSphereMeshNode.MESH, GeometryBundle.class);
        MapNodeContext context = new MapNodeContext(new ShrinkwrapMeshNode())
                .with(ShrinkwrapMeshNode.GEOMETRY, inner)
                .with(ShrinkwrapMeshNode.TARGET, outer)
                .with(ShrinkwrapMeshNode.OFFSET, 0.1f);
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            GeometryBundle wrapped = context.eval().output(ShrinkwrapMeshNode.GEOMETRY_OUT, GeometryBundle.class);
            assertEquals(inner.mesh().vertexCount(), wrapped.mesh().vertexCount(), "shrinkwrap moves vertices only");
        }
    }
}
