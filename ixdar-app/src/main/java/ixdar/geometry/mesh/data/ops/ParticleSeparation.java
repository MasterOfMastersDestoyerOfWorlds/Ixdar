package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * Keeps points of a sheet a distance apart through a spatial hash (Teschner et al. 2003), so a
 * fold does not pass through its own layers. One instance reuses its tables across calls.
 */
public final class ParticleSeparation {

    private static final int CELLS_PER_AXIS = 3;

    private static final int NEIGHBOR_CELLS = CELLS_PER_AXIS * CELLS_PER_AXIS * CELLS_PER_AXIS;

    private static final int PRIME_X = 73856093;

    private static final int PRIME_Y = 19349663;

    private static final int PRIME_Z = 83492791;

    /** One pair of points nearer than the radius, with {@code point} minus {@code other}. */
    private interface NearPair {
        void visit(int point, int other, Vector3f difference, float lengthSquared);
    }

    private final int[] cellX;
    private final int[] cellY;
    private final int[] cellZ;
    private final int[] bucketStart;
    private final int[] bucketFill;
    private final int[] bucketPoints;
    private final int mask;
    private final Vector3f difference = new Vector3f();

    /**
     * Tables for {@code count} points.
     *
     * @param count how many points every later call passes
     */
    public ParticleSeparation(int count) {
        cellX = new int[count];
        cellY = new int[count];
        cellZ = new int[count];
        int buckets = Integer.highestOneBit(Math.max(1, 2 * count - 1)) << 1;
        bucketStart = new int[buckets + 1];
        bucketFill = new int[buckets + 1];
        bucketPoints = new int[count];
        mask = buckets - 1;
    }

    private int bucket(int x, int y, int z) {
        return ((x * PRIME_X) ^ (y * PRIME_Y) ^ (z * PRIME_Z)) & mask;
    }

    /**
     * Calls {@code pairs} once for every ordered pair of distinct points nearer than
     * {@code radius}, after sorting the points into cells of that side by bucket.
     */
    private void forEachNear(PackedPoints positions, float radius, NearPair pairs) {
        Arrays.fill(bucketStart, 0);
        for (int point = 0; point < cellX.length; point++) {
            cellX[point] = (int) Math.floor(positions.get(point, 0) / radius);
            cellY[point] = (int) Math.floor(positions.get(point, 1) / radius);
            cellZ[point] = (int) Math.floor(positions.get(point, 2) / radius);
            bucketStart[bucket(cellX[point], cellY[point], cellZ[point]) + 1]++;
        }
        for (int bucket = 1; bucket < bucketStart.length; bucket++) {
            bucketStart[bucket] += bucketStart[bucket - 1];
        }
        System.arraycopy(bucketStart, 0, bucketFill, 0, bucketStart.length);
        for (int point = 0; point < cellX.length; point++) {
            bucketPoints[bucketFill[bucket(cellX[point], cellY[point], cellZ[point])]++] = point;
        }
        float squared = radius * radius;
        for (int point = 0; point < cellX.length; point++) {
            for (int cell = 0; cell < NEIGHBOR_CELLS; cell++) {
                int x = cellX[point] + cell % CELLS_PER_AXIS - 1;
                int y = cellY[point] + cell / CELLS_PER_AXIS % CELLS_PER_AXIS - 1;
                int z = cellZ[point] + cell / (CELLS_PER_AXIS * CELLS_PER_AXIS) - 1;
                int bucket = bucket(x, y, z);
                for (int entry = bucketStart[bucket]; entry < bucketStart[bucket + 1]; entry++) {
                    int other = bucketPoints[entry];
                    if (other == point || cellX[other] != x || cellY[other] != y || cellZ[other] != z) {
                        continue;
                    }
                    float lengthSquared = positions.difference(other, point, difference);
                    if (lengthSquared < squared) {
                        pairs.visit(point, other, difference, lengthSquared);
                    }
                }
            }
        }
    }

    /**
     * Pushes every pair of unrelated points closer than {@code distance} apart, half each; a
     * pinned point stays and its partner takes all of it.
     *
     * @param positions the points, moved in place; as many as this instance was made for
     * @param related   per point, the ascending points it is never pushed from, itself included
     * @param pinned    per point, whether it must not move
     * @param distance  least distance kept between unrelated points
     */
    public void push(PackedPoints positions, int[][] related, boolean[] pinned, float distance) {
        forEachNear(positions, distance, (point, other, offset, lengthSquared) -> {
            if (other < point || lengthSquared == 0f || pinned[point] && pinned[other]
                    || Arrays.binarySearch(related[point], other) >= 0) {
                return;
            }
            float length = (float) Math.sqrt(lengthSquared);
            float scale = (distance - length) / length * (pinned[point] || pinned[other] ? 1f : 0.5f);
            if (!pinned[point]) {
                positions.add(point, offset, scale);
            }
            if (!pinned[other]) {
                positions.add(other, offset, -scale);
            }
        });
    }

    /**
     * Every point within {@code radius} of each point, found through the hash instead of measuring
     * every pair.
     *
     * @param positions the points; as many as this instance was made for
     * @param radius    how near counts
     * @return per point, the ascending points within the radius, itself excluded
     */
    public int[][] within(PackedPoints positions, float radius) {
        int[] counts = new int[cellX.length];
        forEachNear(positions, radius, (point, other, offset, lengthSquared) -> counts[point]++);
        int[][] near = new int[cellX.length][];
        for (int point = 0; point < near.length; point++) {
            near[point] = new int[counts[point]];
        }
        Arrays.fill(counts, 0);
        forEachNear(positions, radius, (point, other, offset, lengthSquared) -> near[point][counts[point]++] = other);
        for (int[] points : near) {
            Arrays.sort(points);
        }
        return near;
    }
}
