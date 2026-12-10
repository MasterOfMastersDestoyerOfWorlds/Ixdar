package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The edge-level steps of a polygon boolean: where one boundary must be cut by another, how a cut piece lies against that other
 * polygon, and how the pieces kept join back into loops.
 */
public final class PolygonEdges {

    public static final int INSIDE = 0;

    public static final int OUTSIDE = 1;

    public static final int SAME_DIRECTION = 2;

    public static final int OPPOSITE_DIRECTION = 3;

    private static final double TOLERANCE = Polygons.TOLERANCE;

    private static final double PARALLEL_SINE = 1e-14;

    private static final double CHAIN_SNAP = 1e-7;

    private static final long CHAIN_ROW_STRIDE = 1_000_003L;

    private PolygonEdges() {
    }

    /**
     * Sorted parameters, from 0 to 1, at which an edge must be cut so that no piece crosses the other polygon's boundary or
     * runs partly along it.
     *
     * @param polygon the polygon whose edge is cut
     * @param edge    index of the edge's first point
     * @param other   the loops of the region whose boundary cuts it
     * @return the parameters, starting at 0 and ending at 1, no two within tolerance of each other
     */
    public static double[] splitParameters(double[] polygon, int edge, List<double[]> other) {
        double dx = Polygons.edge(polygon, edge, 0);
        double dy = Polygons.edge(polygon, edge, 1);
        double edgeLength = Math.hypot(dx, dy);
        double parameterTolerance = TOLERANCE / edgeLength;
        double[] cuts = new double[2 + 3 * other.stream().mapToInt(Polygons::size).sum()];
        int cutCount = 0;
        cuts[cutCount++] = 0;
        double[] own = Polygons.segment(polygon, edge);
        for (double[] cutter : Polygons.sides(other)) {
            double fx = cutter[2];
            double fy = cutter[3];
            double otherLength = Math.hypot(fx, fy);
            double offsetX = cutter[0] - own[0];
            double offsetY = cutter[1] - own[1];
            double denominator = dx * fy - dy * fx;
            if (Math.abs(denominator) > PARALLEL_SINE * edgeLength * otherLength) {
                double along = (offsetX * fy - offsetY * fx) / denominator;
                double across = (offsetX * dy - offsetY * dx) / denominator;
                double acrossTolerance = TOLERANCE / otherLength;
                boolean reaches = across >= -acrossTolerance && across <= 1 + acrossTolerance;
                if (reaches && along > parameterTolerance && along < 1 - parameterTolerance) {
                    cuts[cutCount++] = along;
                }
            } else if (Math.abs(offsetX * dy - offsetY * dx) / edgeLength < TOLERANCE) {
                for (int end = 0; end < 2; end++) {
                    double endX = offsetX + end * fx;
                    double endY = offsetY + end * fy;
                    double along = (endX * dx + endY * dy) / (edgeLength * edgeLength);
                    if (along > parameterTolerance && along < 1 - parameterTolerance) {
                        cuts[cutCount++] = along;
                    }
                }
            }
        }
        cuts[cutCount++] = 1;
        Arrays.sort(cuts, 0, cutCount);
        int distinct = 1;
        for (int cut = 1; cut < cutCount; cut++) {
            if (cuts[cut] - cuts[distinct - 1] > parameterTolerance) {
                cuts[distinct++] = cuts[cut];
            }
        }
        cuts[distinct - 1] = 1;
        return Arrays.copyOf(cuts, distinct);
    }

    /**
     * Where a piece of an edge lies against a polygon, judged at the piece's midpoint.
     *
     * @param x       midpoint x
     * @param y       midpoint y
     * @param dx      the piece's direction, x
     * @param dy      the piece's direction, y
     * @param region  the loops of the region to lie against, solids counter-clockwise and holes clockwise
     * @return {@link #INSIDE}, {@link #OUTSIDE}, or on its boundary {@link #SAME_DIRECTION} or {@link #OPPOSITE_DIRECTION}
     */
    public static int classify(double x, double y, double dx, double dy, List<double[]> region) {
        for (double[] side : Polygons.sides(region)) {
            double fx = side[2];
            double fy = side[3];
            double lengthSquared = fx * fx + fy * fy;
            if (lengthSquared == 0) {
                continue;
            }
            double toX = x - side[0];
            double toY = y - side[1];
            double along = Math.max(0, Math.min(1, (toX * fx + toY * fy) / lengthSquared));
            if (Math.hypot(toX - along * fx, toY - along * fy) < TOLERANCE) {
                return dx * fx + dy * fy > 0 ? SAME_DIRECTION : OPPOSITE_DIRECTION;
            }
        }
        boolean inside = false;
        for (double[] polygon : region) {
            inside ^= Polygons.contains(polygon, x, y);
        }
        return inside ? INSIDE : OUTSIDE;
    }

    /**
     * Joins sub-edges end to start into closed loops; a chain that cannot close is dropped.
     *
     * @param edges sub-edges, each {x0, y0, x1, y1}
     * @return the closed loops with redundant points removed
     */
    public static List<double[]> chain(List<double[]> edges) {
        List<double[]> loops = new ArrayList<>();
        boolean[] used = new boolean[edges.size()];
        Map<Long, List<Integer>> starts = new HashMap<>();
        for (int edge = 0; edge < edges.size(); edge++) {
            long key = (long) Math.floor(edges.get(edge)[0] / CHAIN_SNAP) * CHAIN_ROW_STRIDE + (long) Math.floor(edges.get(edge)[1] / CHAIN_SNAP);
            starts.computeIfAbsent(key, unused -> new ArrayList<>()).add(edge);
        }
        for (int first = 0; first < edges.size(); first++) {
            if (used[first]) {
                continue;
            }
            used[first] = true;
            double[] current = edges.get(first);
            List<double[]> corners = new ArrayList<>();
            corners.add(new double[] {current[0], current[1]});
            boolean closed = Math.hypot(current[2] - current[0], current[3] - current[1]) < CHAIN_SNAP;
            while (!closed) {
                if (Math.hypot(current[2] - corners.get(0)[0], current[3] - corners.get(0)[1]) < CHAIN_SNAP) {
                    closed = true;
                    break;
                }
                int best = -1;
                double bestDistance = CHAIN_SNAP;
                for (int column = -1; column <= 1; column++) {
                    for (int row = -1; row <= 1; row++) {
                        long key = (long) Math.floor((current[2] + column * CHAIN_SNAP) / CHAIN_SNAP) * CHAIN_ROW_STRIDE
                                + (long) Math.floor((current[3] + row * CHAIN_SNAP) / CHAIN_SNAP);
                        for (int candidate : starts.getOrDefault(key, List.of())) {
                            double distance = used[candidate] ? Double.MAX_VALUE
                                    : Math.hypot(edges.get(candidate)[0] - current[2], edges.get(candidate)[1] - current[3]);
                            if (distance < bestDistance || distance == bestDistance && distance < CHAIN_SNAP && candidate < best) {
                                bestDistance = distance;
                                best = candidate;
                            }
                        }
                    }
                }
                if (best < 0) {
                    break;
                }
                used[best] = true;
                current = edges.get(best);
                corners.add(new double[] {current[0], current[1]});
            }
            double[] loop = new double[corners.size() * 2];
            for (int corner = 0; corner < corners.size(); corner++) {
                loop[2 * corner] = corners.get(corner)[0];
                loop[2 * corner + 1] = corners.get(corner)[1];
            }
            double[] clean = Polygons.simplify(loop);
            if (closed && clean.length >= 6) {
                loops.add(clean);
            }
        }
        return loops;
    }
}
