package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Compares binary and list joins inside a group with intermediates released after their last reader.
 * Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=JoinChainBenchmark
 * </pre>
 */
public final class JoinChainBenchmark {

    private static final int TILES_PER_SIDE = 224;

    private static final int JOINS = 12;

    private static final int REPEATS = 3;

    private static final String RESULT = "out";

    private static final String GEOMETRY = "geometry";

    /**
     * Joins the grid to itself in a chain; the result must hold the grid's faces once per input of
     * the chain, whatever the run released along the way.
     *
     * @throws Exception when a node fails
     */
    @Test
    public void joinChainInsideGroup() throws Exception {
        StringBuilder source = new StringBuilder("def chain() -> GEOMETRY_BUNDLE:\n");
        source.append("    g = mesh_grid(u_tiles=").append(TILES_PER_SIDE).append(", v_tiles=").append(TILES_PER_SIDE)
                .append(", u_total_size=10.0, v_total_size=10.0)\n");
        String list = source + "    combined = join_geometry(items=[" + "g.mesh,".repeat(JOINS + 1)
                + "])\n    return(geometry=combined.geometry)\n";
        source.append("    w1 = join_geometry(a=g.mesh, b=g.mesh)\n");
        for (int join = 2; join <= JOINS; join++) {
            source.append("    w").append(join).append(" = join_geometry(a=w").append(join - 1)
                    .append(".geometry, b=g.mesh)\n");
        }
        source.append("    return(geometry=w").append(JOINS).append(".geometry)\n");
        String tail = "end\nc = chain()\nout = transform_geometry(geometry=c.geometry)\n";
        String[] programs = {source + tail, list + tail};
        long[][] samples = new long[programs.length][REPEATS];
        for (int repeat = -1; repeat < REPEATS; repeat++) {
            for (int i = 0; i < programs.length; i++) {
                int form = (repeat + 1 + i) % programs.length;
                long start = System.nanoTime();
                NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(programs[form]);
                runtime.releaseAfterLastReader(List.of(RESULT + NodeGraphRuntime.PORT_SEPARATOR + GEOMETRY));
                GeometryBundle joined = (GeometryBundle) runtime.executeGraphResult(RESULT, GEOMETRY);
                assertEquals((JOINS + 1) * TILES_PER_SIDE * TILES_PER_SIDE, joined.mesh().faceCount());
                if (repeat >= 0) samples[form][repeat] = System.nanoTime() - start;
            }
        }
        for (int form = 0; form < programs.length; form++) {
            Arrays.sort(samples[form]);
            System.out.printf("%s median %.1f ms%n", form == 0 ? "binary" : "list",
                    samples[form][REPEATS / 2] / 1e6);
        }
    }
}
