package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.modifier.ClothDrapeNode;
import unit.mesh.ClothTestMeshes;

/**
 * Times {@code cloth_drape} settling a 80 x 80 quad sheet over a sphere, the case the film's cloak
 * and falling bands are. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=ClothDrapeBenchmark
 * </pre>
 */
public final class ClothDrapeBenchmark {

    private static final int SHEET_CELLS = 80;

    private static final int SPHERE_SEGMENTS = 64;

    private static final int REPEATS = 3;

    /** Drops the sheet on the sphere; the vertex count must be unchanged. */
    @Test
    public void settleSheetOverSphere() {
        GeometryBundle sheet = GeometryBundle.ofMesh(ClothTestMeshes.grid(SHEET_CELLS, 2.4f, 0.8f));
        GeometryBundle body = GeometryBundle.ofMesh(ClothTestMeshes.sphere(0.5f, SPHERE_SEGMENTS));
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            GeometryBundle settled = new MapNodeContext(new ClothDrapeNode())
                    .with(ClothDrapeNode.GEOMETRY, sheet)
                    .with(ClothDrapeNode.BODY, body)
                    .eval()
                    .output(ClothDrapeNode.GEOMETRY_OUT, GeometryBundle.class);
            assertEquals(sheet.mesh().vertexCount(), settled.mesh().vertexCount(), "topology is kept");
        }
    }
}
