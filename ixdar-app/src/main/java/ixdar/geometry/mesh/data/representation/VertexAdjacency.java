package ixdar.geometry.mesh.data.representation;

import java.util.Arrays;
import java.util.HashSet;
import java.util.stream.IntStream;

import ixdar.platform.Platforms;

/**
 * Immutable, packed vertex neighbourhoods indexed by original vertex ID. A row is
 * empty for a removed vertex. Fan and polygon adjacency can differ on diagonals.
 */
public final class VertexAdjacency {

    public static final int NEIGHBOUR_SET_ORDER_FIXING_CAPACITY = 6;

    public static final int NEIGHBOUR_SET_FIRST_TABLE = 8;

    public static final int NEIGHBOUR_SET_LONG_BIN = 7;

    public static final int HASH_SPREAD_SHIFT = 16;

    public static final int VERTICES_PER_TASK = 4096;

    /** Start and exclusive end of vertex v are offsets[v] and offsets[v + 1]. */
    private final int[] offsets;

    /** Neighbour IDs in the summation order of each fan triangle one-ring. */
    private final int[] neighbours;

    VertexAdjacency(MeshTopology mesh) {
        this(null, mesh.vertexIdBound(), mesh);
    }

    VertexAdjacency(int[] triangles, int vertexBound) {
        this(triangles, vertexBound, null);
    }

    private VertexAdjacency(int[] triangles, int vertexBound, MeshTopology mesh) {
        int[] start = new int[vertexBound + 1];
        if (mesh == null) {
            for (int vertex : triangles) {
                start[vertex + 1] += 2;
            }
        } else {
            for (int row = 0; row < mesh.vertexCount(); row++) {
                int id = mesh.vertexIdAt(row);
                start[id + 1] = mesh.vertexEdgeCount(id);
            }
        }
        for (int vertex = 0; vertex < vertexBound; vertex++) {
            start[vertex + 1] += start[vertex];
        }
        int[] fill = Arrays.copyOf(start, vertexBound + 1);
        int[] offered = new int[start[vertexBound]];
        if (mesh == null) {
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
        } else {
            for (int row = 0; row < mesh.vertexCount(); row++) {
                int id = mesh.vertexIdAt(row);
                for (int index = 0; index < mesh.vertexEdgeCount(id); index++) {
                    offered[fill[id]++] = mesh.edgeOtherVertex(mesh.vertexEdgeAt(id, index), id);
                }
            }
        }
        int tasks = (vertexBound + VERTICES_PER_TASK - 1) / VERTICES_PER_TASK;
        Platforms.get().parallel(IntStream.range(0, tasks)).forEach(task -> {
            int firstVertex = task * VERTICES_PER_TASK;
            int cursor = start[firstVertex];
            int[] ring = new int[0];
            for (int vertex = firstVertex;
                    vertex < Math.min(vertexBound, (task + 1) * VERTICES_PER_TASK); vertex++) {
                if (ring.length < start[vertex + 1] - start[vertex]) {
                    ring = new int[start[vertex + 1] - start[vertex]];
                }
                int size = orderedNeighbours(offered, start[vertex], start[vertex + 1], ring);
                System.arraycopy(ring, 0, offered, cursor, size);
                cursor += size;
                fill[vertex] = size;
            }
        });
        int total = 0;
        for (int vertex = 0; vertex < vertexBound; vertex++) {
            int size = fill[vertex];
            fill[vertex] = total;
            total += size;
        }
        fill[vertexBound] = total;
        int[] neighbours = new int[total];
        Platforms.get().parallel(IntStream.range(0, tasks)).forEach(task -> {
            int first = task * VERTICES_PER_TASK;
            int end = Math.min(vertexBound, first + VERTICES_PER_TASK);
            System.arraycopy(offered, start[first], neighbours, fill[first], fill[end] - fill[first]);
        });
        this.offsets = fill;
        this.neighbours = neighbours;
    }

    /**
     * First slot of a vertex row.
     * @param vertex original vertex ID
     * @return inclusive row start
     */
    public int start(int vertex) {
        return offsets[vertex];
    }

    /**
     * Limit of a vertex row.
     * @param vertex original vertex ID
     * @return exclusive row end
     */
    public int end(int vertex) {
        return offsets[vertex + 1];
    }

    /**
     * Resolve a neighbour slot.
     * @param slot index from start inclusive to end exclusive
     * @return original vertex ID
     */
    public int vertexAt(int slot) {
        return neighbours[slot];
    }

    /**
     * Iterated 1-ring Laplacian smoothing of a per-vertex scalar field.
     * Each iteration replaces {@code scalar[v]} with the simple mean of
     * {@code v} and its 1-ring neighbours. Used as a noise filter before
     * critical-point classification — real anatomical extrema survive,
     * triangulation-noise bumps merge into the surrounding field.
     *
     * @param scalar input per-vertex scalar
     * @param iterations number of smoothing passes
     * @return smoothed scalar (new array)
     */
    public float[] smoothScalar(float[] scalar, int iterations) {
        int nv = scalar.length;
        float[] cur = scalar.clone();
        float[] next = new float[nv];
        for (int it = 0; it < iterations; it++) {
            for (int v = 0; v < nv; v++) {
                float sum = cur[v];
                int end = offsets[v + 1];
                for (int slot = offsets[v]; slot < end; slot++) {
                    sum += cur[neighbours[slot]];
                }
                next[v] = sum / (end - offsets[v] + 1);
            }
            float[] tmp = cur;
            cur = next;
            next = tmp;
        }
        return cur;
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
