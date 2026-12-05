package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.ops.MeshBevel;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh;

/**
 * Times {@link MeshBevel#bevel} on a block of separate unit cubes, the shape a masonry wall hands the {@code bevel} node. Run it
 * explicitly:
 *
 * <pre>
 * mvn test -Dtest=MeshBevelBenchmark
 * </pre>
 */
public final class MeshBevelBenchmark {

    private static final int CUBES_PER_SIDE = 24;

    private static final int CUBE_VERTICES = 8;

    private static final int CUBE_FACES = 6;

    private static final int CUBE_EDGES = 12;

    private static final float WIDTH = 0.1f;

    private static final float ANGLE = 30f;

    private static final int SEGMENTS = 2;

    private static final int REPEATS = 5;

    private static final double NANOS_PER_MILLI = 1e6;

    private static final int[] CUBE_CORNERS = {0, 2, 3, 1, 4, 5, 7, 6, 0, 1, 5, 4, 2, 6, 7, 3, 0, 4, 6, 2, 1, 3, 7, 5};

    /**
     * Bevels the cube block several times and prints the best time; every cube must keep twelve bevelled edges.
     */
    @Test
    public void bevelBlockOfCubes() {
        int cubes = CUBES_PER_SIDE * CUBES_PER_SIDE * CUBES_PER_SIDE;
        PackedPoints positions = new PackedPoints(0);
        int[] sizes = new int[cubes * CUBE_FACES];
        Arrays.fill(sizes, ExtractedQuadMesh.QUAD_CORNERS);
        int[] corners = new int[cubes * CUBE_CORNERS.length];
        for (int cube = 0; cube < cubes; cube++) {
            float x = 3f * (cube % CUBES_PER_SIDE);
            float y = 3f * (cube / CUBES_PER_SIDE % CUBES_PER_SIDE);
            float z = 3f * (cube / (CUBES_PER_SIDE * CUBES_PER_SIDE));
            for (int vertex = 0; vertex < CUBE_VERTICES; vertex++) {
                positions.append(x + ((vertex & 1) == 0 ? -1f : 1f), y + ((vertex & 2) == 0 ? -1f : 1f),
                        z + ((vertex & 4) == 0 ? -1f : 1f));
            }
            for (int corner = 0; corner < CUBE_CORNERS.length; corner++) {
                corners[cube * CUBE_CORNERS.length + corner] = cube * CUBE_VERTICES + CUBE_CORNERS[corner];
            }
        }
        boolean[] selected = new boolean[sizes.length];
        Arrays.fill(selected, true);
        double best = Double.MAX_VALUE;
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            MeshBevel bevel = new MeshBevel();
            long start = System.nanoTime();
            bevel.bevel(positions, sizes, corners, selected, WIDTH, SEGMENTS, ANGLE);
            best = Math.min(best, (System.nanoTime() - start) / NANOS_PER_MILLI);
            assertEquals(cubes * CUBE_EDGES, bevel.bevelledEdges, "every cube edge is bevelled");
        }
        assertTrue(best > 0, "the timed run took measurable time");
    }
}
