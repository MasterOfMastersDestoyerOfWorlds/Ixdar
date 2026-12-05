package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;

import ixdar.numeric.graph.Buckets;

/**
 * Chains the open ends of bevel strips that meet at one input vertex into the closed polygon that caps them.
 */
public final class BevelCaps {
    public static final int MIN_FACE_CORNERS = 3;

    private BevelCaps() {
    }

    /**
     * One cap ring per input vertex whose strip ends close up.
     *
     * @param pathOrigin input vertex each strip end belongs to
     * @param pathData strip ends' output vertices, stride entries each, running around the vertex
     * @param paths number of strip ends
     * @param stride output vertices per strip end, one more than the bevel's segments
     * @param vertexCount number of input vertices
     * @return per input vertex, its cap ring as output vertices or null when its ends do not close into a simple polygon
     */
    public static int[][] rings(int[] pathOrigin, int[] pathData, int paths, int stride, int vertexCount) {
        int segments = stride - 1;
        int[] bucket = Buckets.starts(pathOrigin, paths, vertexCount);
        int[] order = Buckets.items(pathOrigin, paths, bucket);
        boolean[] used = new boolean[paths];
        int[][] rings = new int[vertexCount][];
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            int from = bucket[vertex];
            int to = bucket[vertex + 1];
            int[] ring = new int[(to - from) * segments];
            int ringLength = 0;
            int current = from < to ? order[from] : -1;
            int begin = from < to ? pathData[current * stride] : -1;
            boolean closed = false;
            while (current >= 0 && !used[current]) {
                used[current] = true;
                for (int step = 0; step < segments; step++) {
                    ring[ringLength++] = pathData[current * stride + step];
                }
                int tail = pathData[current * stride + segments];
                closed = tail == begin;
                int following = -1;
                for (int slot = from; slot < to && !closed; slot++) {
                    if (!used[order[slot]] && pathData[order[slot] * stride] == tail) {
                        following = order[slot];
                    }
                }
                current = following;
            }
            if (closed && ringLength >= MIN_FACE_CORNERS && Arrays.stream(ring, 0, ringLength).distinct().count() == ringLength) {
                rings[vertex] = Arrays.copyOf(ring, ringLength);
            }
        }
        return rings;
    }
}
