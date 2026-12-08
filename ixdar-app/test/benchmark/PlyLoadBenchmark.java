package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.MeshTopology;

/**
 * Times {@link MeshLoader#load} on an ASCII PLY grid of triangles without normals. Run it
 * explicitly:
 *
 * <pre>
 * mvn test -Dtest=PlyLoadBenchmark
 * </pre>
 */
public final class PlyLoadBenchmark {

    private static final int GRID = 300;

    private static final int REPEATS = 5;

    private static final double NANOS_PER_MILLI = 1e6;

    /**
     * Loads the grid several times, timed by the benchmark runner; every vertex and triangle must arrive.
     *
     * @param directory scratch directory the grid file is written to
     * @throws IOException if the file cannot be written or read
     */
    @Test
    public void loadGrid(@TempDir Path directory) throws IOException {
        int vertices = (GRID + 1) * (GRID + 1);
        int triangles = GRID * GRID * 2;
        StringBuilder text = new StringBuilder("ply\nformat ascii 1.0\nelement vertex " + vertices
                + "\nproperty float x\nproperty float y\nproperty float z\nelement face " + triangles
                + "\nproperty list uchar int vertex_indices\nend_header\n");
        for (int row = 0; row <= GRID; row++) {
            for (int column = 0; column <= GRID; column++) {
                text.append(column).append(' ').append(row).append(' ')
                        .append((float) Math.sin(row * 0.1) * column * 0.01f).append('\n');
            }
        }
        for (int row = 0; row < GRID; row++) {
            for (int column = 0; column < GRID; column++) {
                int corner = row * (GRID + 1) + column;
                int above = corner + GRID + 1;
                text.append("3 ").append(corner).append(' ').append(corner + 1).append(' ').append(above + 1)
                        .append('\n');
                text.append("3 ").append(corner).append(' ').append(above + 1).append(' ').append(above)
                        .append('\n');
            }
        }
        Path file = directory.resolve("grid.ply");
        Files.write(file, text.toString().getBytes(StandardCharsets.US_ASCII));

        double best = Double.MAX_VALUE;
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            long start = System.nanoTime();
            MeshTopology mesh = MeshLoader.load(file.toString());
            best = Math.min(best, (System.nanoTime() - start) / NANOS_PER_MILLI);
            assertEquals(vertices, mesh.vertexCount());
            assertEquals(triangles, mesh.faceCount());
        }
        assertTrue(best > 0, "the load takes measurable time");
    }
}
