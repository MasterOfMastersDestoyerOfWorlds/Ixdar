package ixdar.geometry.mesh.data.representation;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.stream.IntStream;

import ixdar.platform.Platforms;

/**
 * Adjacency read off a packed triangle index list, three vertex indices per triangle, for passes
 * that work on a mesh's triangles rather than its half-edges.
 */
public final class TriangleSoup {

    public static final int NEIGHBOUR_SET_ORDER_FIXING_CAPACITY = 6;

    public static final int NEIGHBOUR_SET_FIRST_TABLE = 8;

    public static final int NEIGHBOUR_SET_LONG_BIN = 7;

    public static final int HASH_SPREAD_SHIFT = 16;

    public static final int VERTICES_PER_TASK = 4096;

    private TriangleSoup() {
    }

    /**
     * Each edge's first two incident triangles, keyed by {@link EdgeKey#undirected}.
     *
     * @param triangles packed vertex indices, three per triangle
     * @return triangle indices per edge key, the second -1 on a boundary
     */
    public static Map<Long, int[]> edgeFaces(int[] triangles) {
        Map<Long, int[]> edgeFaces = new HashMap<>();
        for (int corner = 0; corner < triangles.length; corner++) {
            int triangle = corner / 3;
            int next = triangle * 3 + (corner + 1) % 3;
            long key = EdgeKey.undirected(triangles[corner], triangles[next]);
            int[] pair = edgeFaces.get(key);
            if (pair == null) {
                edgeFaces.put(key, new int[] { triangle, -1 });
            } else if (pair[1] == -1) {
                pair[1] = triangle;
            }
        }
        return edgeFaces;
    }

    /**
     * Each vertex's neighbours across the triangles' edges, each once, in the order a
     * {@code HashSet<Integer>} filled corner by corner iterates them, which callers' sums and
     * walks follow.
     *
     * @param triangles   packed vertex indices, three per triangle
     * @param vertexBound one past the largest vertex index
     * @return neighbour indices per vertex index, empty for one no triangle uses
     */
    public static int[][] oneRings(int[] triangles, int vertexBound) {
        int[] start = new int[vertexBound + 1];
        for (int vertex : triangles) {
            start[vertex + 1] += 2;
        }
        for (int vertex = 0; vertex < vertexBound; vertex++) {
            start[vertex + 1] += start[vertex];
        }
        int[] fill = Arrays.copyOf(start, vertexBound);
        int[] offered = new int[start[vertexBound]];
        for (int triangle = 0; triangle < triangles.length; triangle += 3) {
            int first = triangles[triangle];
            int second = triangles[triangle + 1];
            int third = triangles[triangle + 2];
            offered[fill[first]++] = second;
            offered[fill[first]++] = third;
            offered[fill[second]++] = first;
            offered[fill[second]++] = third;
            offered[fill[third]++] = first;
            offered[fill[third]++] = second;
        }
        int[][] rings = new int[vertexBound][];
        Platforms.get().parallel(IntStream.range(0, (vertexBound + VERTICES_PER_TASK - 1) / VERTICES_PER_TASK))
                .forEach(task -> {
            int[] ring = new int[0];
            for (int vertex = task * VERTICES_PER_TASK;
                    vertex < Math.min(vertexBound, (task + 1) * VERTICES_PER_TASK); vertex++) {
                if (ring.length < start[vertex + 1] - start[vertex]) {
                    ring = new int[start[vertex + 1] - start[vertex]];
                }
                int size = orderedNeighbours(offered, start[vertex], start[vertex + 1], ring);
                rings[vertex] = Arrays.copyOf(ring, size);
            }
        });
        return rings;
    }

    /**
     * Deduplicate one vertex's neighbours in the same iteration order as a corner-by-corner
     * hash set, so curvature sums remain identical when reusing a row buffer.
     *
     * @param offered neighbours in triangle corner order
     * @param first first entry to read
     * @param end exclusive end of the input row
     * @param ring separate destination with room for the input row
     * @return number of unique neighbours written
     */
    public static int orderedNeighbours(int[] offered, int first, int end, int[] ring) {
        int size = 0;
        int table = NEIGHBOUR_SET_FIRST_TABLE;
        boolean longBin = false;
        for (int slot = first; slot < end && !longBin; slot++) {
            int neighbour = offered[slot];
            int bucket = bucket(neighbour, table);
            int sameBucket = 0;
            boolean seen = false;
            for (int kept = 0; kept < size && !seen; kept++) {
                seen = ring[kept] == neighbour;
                sameBucket += bucket(ring[kept], table) == bucket ? 1 : 0;
            }
            if (seen) {
                continue;
            }
            longBin = sameBucket >= NEIGHBOUR_SET_LONG_BIN;
            ring[size++] = neighbour;
            if (size > table / 4 * 3) {
                table *= 2;
            }
        }
        if (longBin) {
            HashSet<Integer> set = new HashSet<>(NEIGHBOUR_SET_ORDER_FIXING_CAPACITY);
            for (int slot = first; slot < end; slot++) {
                set.add(offered[slot]);
            }
            size = 0;
            for (int neighbour : set) {
                ring[size++] = neighbour;
            }
            return size;
        }
        for (int sorted = 1; sorted < size; sorted++) {
            int neighbour = ring[sorted];
            int bucket = bucket(neighbour, table);
            int insert = sorted;
            while (insert > 0 && bucket(ring[insert - 1], table) > bucket) {
                ring[insert] = ring[insert - 1];
                insert--;
            }
            ring[insert] = neighbour;
        }
        return size;
    }

    /**
     * The bucket a {@code HashSet<Integer>} files a value in: its hash, the value, with the high
     * half folded onto the low, masked to the table.
     *
     * @param value an entry
     * @param table the table's bucket count, a power of two
     * @return the bucket index
     */
    private static int bucket(int value, int table) {
        return (value ^ (value >>> HASH_SPREAD_SHIFT)) & (table - 1);
    }
}
