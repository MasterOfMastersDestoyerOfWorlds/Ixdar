package benchmark;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.primitives.GridMeshNode;
import ixdar.nodegraph.nodes.transform.TransformGeometryNode;

/**
 * Compares transforms on the same grid built incrementally (requiring a rebuild) and in bulk.
 * Alternate the order so neither path always runs first. Check geometry outside the timed region.
 */
public final class TransformGeometryBenchmark {

    private static final int SIDE = 320;
    private static final int PAIRS = 8;
    private static final Path REPORT = Path.of("../tmp/transform-geometry.csv");

    /**
     * Times each transform and checks every position, normal and face corner.
     *
     * @throws IOException when the timing report cannot be written
     */
    @Test
    public void transformTriangulatedGrid() throws IOException {
        HalfEdgeMesh grid = GridMeshNode.triangulated(SIDE, SIDE);
        int[] dense = new int[grid.vertexCount()];
        PackedPoints positions = grid.packedPositions(dense);
        HalfEdgeMesh packed = HalfEdgeMeshOps.bulkAllocate(positions, grid.faceCornerBuffers(dense)[1], 3);
        packed.computeNormals();
        Vector3Value rotation = new Vector3Value(-1f, 0f, 1f);
        StringBuilder report = new StringBuilder("pair,rebuild_ns,bulk_ns\n");
        Vector3f expected = new Vector3f();
        Vector3f actual = new Vector3f();
        for (int pair = 0; pair < PAIRS; pair++) {
            HalfEdgeMesh[] results = new HalfEdgeMesh[2];
            long[] times = new long[2];
            for (int step = 0; step < 2; step++) {
                int index = (pair + step) % 2;
                MapNodeContext context = new MapNodeContext(new TransformGeometryNode())
                        .with(TransformGeometryNode.GEOMETRY, GeometryBundle.ofMesh(index == 0 ? grid : packed))
                        .with(TransformGeometryNode.ROTATION, rotation);
                long start = System.nanoTime();
                results[index] = (HalfEdgeMesh) context.eval()
                        .output(TransformGeometryNode.GEOMETRY_OUT, GeometryBundle.class).mesh();
                times[index] = System.nanoTime() - start;
            }
            report.append(pair).append(',').append(times[0]).append(',').append(times[1]).append('\n');
            assertArrayEquals(results[0].faceVertices.packedValues, results[1].faceVertices.packedValues);
            assertArrayEquals(results[0].halfEdgeTwin, results[1].halfEdgeTwin);
            assertArrayEquals(results[0].halfEdgeNext, results[1].halfEdgeNext);
            for (int vertex = 0; vertex < grid.vertexCount(); vertex++) {
                assertEquals(results[0].vertexPosition(vertex, expected), results[1].vertexPosition(vertex, actual));
                assertEquals(results[0].vertexNormal(vertex, expected), results[1].vertexNormal(vertex, actual));
            }
            for (int face = 0; face < grid.faceCount(); face++) {
                assertEquals(results[0].faceNormal(face, expected), results[1].faceNormal(face, actual));
            }
        }
        Files.writeString(REPORT, report);
    }
}
