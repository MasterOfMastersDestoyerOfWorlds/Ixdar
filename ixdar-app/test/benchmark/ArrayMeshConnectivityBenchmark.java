package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.management.ManagementFactory;
import java.lang.ref.Reference;

import org.junit.jupiter.api.Test;

import com.sun.management.ThreadMXBean;

import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * Compare identical decoded grid buffers with border and interior edges. Phase timings exclude
 * forced collection. Allocation covers the caller thread, while retained heap includes workers.
 */
public final class ArrayMeshConnectivityBenchmark {
    private static final int SIDE = 384;
    private static final int PASSES = 3;

    /** Time first edge access separately from repeated lookups on both representations. */
    @Test
    public void compareDecodedGrid() {
        PackedPoints points = new PackedPoints(SIDE * SIDE);
        int[] corners = new int[2 * 3 * (SIDE - 1) * (SIDE - 1)];
        int cursor = 0;
        for (int row = 0; row < SIDE; row++) {
            for (int col = 0; col < SIDE; col++) {
                int v = row * SIDE + col;
                points.set(v, col, row, 0);
                if (col + 1 < SIDE && row + 1 < SIDE) {
                    corners[cursor++] = v;
                    corners[cursor++] = v + 1;
                    corners[cursor++] = v + SIDE;
                    corners[cursor++] = v + SIDE;
                    corners[cursor++] = v + 1;
                    corners[cursor++] = v + SIDE + 1;
                }
            }
        }
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        var heap = ManagementFactory.getMemoryMXBean();
        long baseline = 0;
        for (int run = 0; run < 2 * PASSES; run++) {
            System.gc();
            long heapStart = heap.getHeapMemoryUsage().getUsed();
            long allocated = threads.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            MeshTopology mesh = run % 2 == 0 ? MeshLoader.indexedMesh(points, null, corners, 3)
                    : ArrayMesh.fromDecoded(points, null, corners, 3);
            long built = System.nanoTime();
            int edges = mesh.edgeCount();
            long connected = System.nanoTime();
            long sum = mesh.edgeBetween(0, 1);
            long indexed = System.nanoTime();
            for (int pass = 0; pass < PASSES; pass++) {
                for (int edge = 0; edge < edges; edge++) {
                    int half = mesh.edgeHalfEdge(edge);
                    sum += mesh.edgeBetween(mesh.halfEdgeVertex(half), mesh.halfEdgeEndVertex(half));
                    sum += mesh.edgeFace(edge, 0) + mesh.edgeFace(edge, 1);
                }
            }
            long queried = System.nanoTime();
            for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
                for (int index = 0; index < mesh.vertexFaceCount(vertex); index++) {
                    sum += mesh.vertexFaceAt(vertex, index);
                }
            }
            long walked = System.nanoTime();
            long bytes = threads.getCurrentThreadAllocatedBytes() - allocated;
            System.gc();
            long retained = heap.getHeapMemoryUsage().getUsed() - heapStart;
            System.out.printf("%s buildNs=%d topologyNs=%d incidenceNs=%d lookupNs=%d traversalNs=%d "
                    + "callerBytes=%d retainedBytes=%d%n", mesh.getClass().getSimpleName(), built - start,
                    connected - built, indexed - connected, queried - indexed, walked - queried, bytes, retained);
            Reference.reachabilityFence(mesh);
            if (run == 0) {
                baseline = sum;
            }
            assertEquals(baseline, sum);
        }
    }
}
