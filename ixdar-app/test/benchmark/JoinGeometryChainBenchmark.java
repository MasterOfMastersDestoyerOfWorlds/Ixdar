package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.geometry.JoinGeometryNode;
import ixdar.nodegraph.nodes.primitives.GridMeshNode;

/**
 * Times a chain of {@code join_geometry} calls, each adding one grid to the accumulated result,
 * the way the Westminster parts assemble their walls, then reads the final mesh. Run it
 * explicitly:
 *
 * <pre>
 * mvn test -Dtest=JoinGeometryChainBenchmark
 * </pre>
 */
public final class JoinGeometryChainBenchmark {

    private static final int PARTS = 60;

    private static final int TILES = 100;

    private static final int REPEATS = 3;

    /** Joins the grid onto the chain PARTS times and checks the final mesh holds every face. */
    @Test
    public void joinChainOfGrids() {
        GeometryBundle grid = new MapNodeContext(new GridMeshNode())
                .with(GridMeshNode.U_TILES, TILES)
                .with(GridMeshNode.V_TILES, TILES)
                .eval()
                .output(GridMeshNode.MESH, GeometryBundle.class);
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            GeometryBundle chain = joinChain(Collections.nCopies(PARTS, grid));
            assertEquals(PARTS * TILES * TILES, chain.mesh().faceCount(), "every grid's faces");
        }
    }

    /**
     * Joins the parts left to right through {@code join_geometry}, each call taking the chain so far
     * as {@code a} and the next part as {@code b}.
     *
     * @param parts the bundles, at least one
     * @return the last join's output
     */
    public static GeometryBundle joinChain(List<GeometryBundle> parts) {
        GeometryBundle chain = parts.get(0);
        for (GeometryBundle part : parts.subList(1, parts.size())) {
            chain = new MapNodeContext(new JoinGeometryNode())
                    .with(JoinGeometryNode.A, chain)
                    .with(JoinGeometryNode.B, part)
                    .eval()
                    .output(JoinGeometryNode.GEOMETRY, GeometryBundle.class);
        }
        return chain;
    }
}
