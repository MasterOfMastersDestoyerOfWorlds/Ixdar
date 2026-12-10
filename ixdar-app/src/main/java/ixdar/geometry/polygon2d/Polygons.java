package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import ixdar.geometry.grid2d.PolygonScan;

/**
 * Measures of a simple planar polygon: area, extent, containment, width and tidying. Polygons are packed xy doubles, the last
 * point joined to the first.
 */
public final class Polygons {

    public static final double TOLERANCE = 1e-9;

    private static final int MAX_GRID_CELLS_PER_AXIS = 4096;

    private static final long GRID_ROW_STRIDE = 1L << 32;

    private Polygons() {
    }

    /**
     * The loops of one shape pulled toward the mean corner of its outline.
     *
     * @param loops    the outline first, then its holes, packed xy
     * @param fraction how far each corner moves toward that centre, 0 to 1
     * @return the moved loops
     */
    public static List<double[]> shrunk(List<double[]> loops, double fraction) {
        double[] outline = loops.get(0);
        int corners = size(outline);
        double centreX = 0;
        double centreY = 0;
        for (int corner = 0; corner < corners; corner++) {
            centreX += outline[2 * corner] / corners;
            centreY += outline[2 * corner + 1] / corners;
        }
        List<double[]> pulled = new ArrayList<>();
        for (double[] loop : loops) {
            double[] moved = new double[loop.length];
            for (int value = 0; value < loop.length; value += 2) {
                moved[value] = loop[value] + (centreX - loop[value]) * fraction;
                moved[value + 1] = loop[value + 1] + (centreY - loop[value + 1]) * fraction;
            }
            pulled.add(moved);
        }
        return pulled;
    }

    /**
     * Number of points in a polygon.
     *
     * @param polygon packed xy
     * @return half the array length
     */
    public static int size(double[] polygon) {
        return polygon.length / 2;
    }

    /**
     * Vector from a point of the polygon to the next one, along its edge.
     *
     * @param polygon packed xy
     * @param edge    index of the edge's first point
     * @param axis    0 for x, 1 for y
     * @return that component of the edge vector
     */
    public static double edge(double[] polygon, int edge, int axis) {
        int next = (edge + 1) % size(polygon);
        return polygon[2 * next + axis] - polygon[2 * edge + axis];
    }

    /**
     * An edge as its start and its vector.
     *
     * @param polygon packed xy
     * @param edge    index of the edge's first point
     * @return {start x, start y, vector x, vector y}
     */
    public static double[] segment(double[] polygon, int edge) {
        return new double[] {polygon[2 * edge], polygon[2 * edge + 1], edge(polygon, edge, 0), edge(polygon, edge, 1)};
    }

    /**
     * Every edge of every loop of a region.
     *
     * @param loops the region's loops, packed xy
     * @return the edges, each {start x, start y, vector x, vector y}
     */
    public static List<double[]> sides(List<double[]> loops) {
        List<double[]> sides = new ArrayList<>();
        for (double[] loop : loops) {
            for (int side = 0; side < size(loop); side++) {
                sides.add(segment(loop, side));
            }
        }
        return sides;
    }

    /**
     * Signed area of a polygon.
     *
     * @param polygon packed xy
     * @return the area, positive when counter-clockwise
     */
    public static double area(double[] polygon) {
        double twice = 0;
        for (int point = 0; point < size(polygon); point++) {
            twice += polygon[2 * point] * edge(polygon, point, 1) - polygon[2 * point + 1] * edge(polygon, point, 0);
        }
        return twice / 2;
    }

    /**
     * Axis-aligned extent of a polygon.
     *
     * @param polygon packed xy
     * @return {minX, minY, maxX, maxY}
     */
    public static double[] bounds(double[] polygon) {
        return bounds(List.of(polygon));
    }

    /**
     * Axis-aligned extent of a region.
     *
     * @param loops the region's loops, packed xy
     * @return {minX, minY, maxX, maxY}
     */
    public static double[] bounds(List<double[]> loops) {
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double[] polygon : loops) {
            for (int point = 0; point < size(polygon); point++) {
                box[0] = Math.min(box[0], polygon[2 * point]);
                box[1] = Math.min(box[1], polygon[2 * point + 1]);
                box[2] = Math.max(box[2], polygon[2 * point]);
                box[3] = Math.max(box[3], polygon[2 * point + 1]);
            }
        }
        return box;
    }

    /**
     * Whether a point lies strictly inside a polygon, by the even-odd rule.
     *
     * @param polygon packed xy
     * @param x       point x
     * @param y       point y
     * @return true when the point is inside; a point on the boundary may read either way
     */
    public static boolean contains(double[] polygon, double x, double y) {
        boolean inside = false;
        for (int point = 0; point < size(polygon); point++) {
            double yFrom = polygon[2 * point + 1];
            double yTo = yFrom + edge(polygon, point, 1);
            if ((yFrom > y) != (yTo > y)) {
                double crossing = polygon[2 * point] + (y - yFrom) / (yTo - yFrom) * edge(polygon, point, 0);
                inside ^= x < crossing;
            }
        }
        return inside;
    }

    /**
     * Distance from a point to the nearest edge of a polygon.
     *
     * @param polygon packed xy
     * @param x       point x
     * @param y       point y
     * @return the distance to the boundary, 0 on it
     */
    public static double distanceToBoundary(double[] polygon, double x, double y) {
        double nearest = Double.MAX_VALUE;
        for (double[] side : sides(List.of(polygon))) {
            double length = Math.hypot(side[2], side[3]);
            double reach = Math.min(length, Math.max(0, ((x - side[0]) * side[2] + (y - side[1]) * side[3]) / length));
            nearest = Math.min(nearest, Math.hypot(x - side[0] - side[2] / length * reach, y - side[1] - side[3] / length * reach));
        }
        return nearest;
    }

    /**
     * Width of a polygon's convex hull across its narrowest direction: the thinnest slab of parallel lines that holds it.
     *
     * @param polygon packed xy
     * @return the narrowest width, 0 for fewer than three distinct points
     */
    public static double minimumWidth(double[] polygon) {
        double narrowest = Double.MAX_VALUE;
        float[] single = new float[polygon.length];
        for (int value = 0; value < polygon.length; value++) {
            single[value] = (float) polygon[value];
        }
        int[] hull = PolygonScan.convexHull(single);
        for (int corner = 0; corner < hull.length && hull.length >= 3; corner++) {
            double[] side = {polygon[2 * hull[corner]], polygon[2 * hull[corner] + 1],
                polygon[2 * hull[(corner + 1) % hull.length]] - polygon[2 * hull[corner]],
                polygon[2 * hull[(corner + 1) % hull.length] + 1] - polygon[2 * hull[corner] + 1]};
            double length = Math.hypot(side[2], side[3]);
            if (length < TOLERANCE) {
                continue;
            }
            double low = Double.MAX_VALUE;
            double high = -Double.MAX_VALUE;
            for (int point = 0; point < size(polygon); point++) {
                double across = ((polygon[2 * point] - side[0]) * -side[3] + (polygon[2 * point + 1] - side[1]) * side[2]) / length;
                low = Math.min(low, across);
                high = Math.max(high, across);
            }
            narrowest = Math.min(narrowest, high - low);
        }
        return narrowest == Double.MAX_VALUE ? 0 : narrowest;
    }

    /**
     * The polygon wound counter-clockwise.
     *
     * @param polygon packed xy, in either winding
     * @return the polygon itself when it already runs counter-clockwise, else a reversed copy
     */
    public static double[] counterClockwise(double[] polygon) {
        return area(polygon) >= 0 ? polygon : reversed(polygon);
    }

    /**
     * The polygon with its points in the opposite order.
     *
     * @param polygon packed xy
     * @return a reversed copy, which winds the other way
     */
    public static double[] reversed(double[] polygon) {
        double[] flipped = new double[polygon.length];
        for (int point = 0; point < size(polygon); point++) {
            flipped[2 * point] = polygon[polygon.length - 2 - 2 * point];
            flipped[2 * point + 1] = polygon[polygon.length - 1 - 2 * point];
        }
        return flipped;
    }

    /**
     * Axis-aligned extent of each region.
     *
     * @param regions regions, each a list of loops packed xy
     * @return per region {minX, minY, maxX, maxY}
     */
    public static double[][] regionBounds(List<List<double[]>> regions) {
        double[][] boxes = new double[regions.size()][];
        Arrays.setAll(boxes, region -> bounds(regions.get(region)));
        return boxes;
    }

    /**
     * Whether two boxes overlap or touch, within tolerance.
     *
     * @param first  a box {minX, minY, maxX, maxY}
     * @param second another box, same layout
     * @return true when they share a point, or lie within tolerance of doing so
     */
    public static boolean boxesTouch(double[] first, double[] second) {
        return first[0] <= second[2] + TOLERANCE && second[0] <= first[2] + TOLERANCE && first[1] <= second[3] + TOLERANCE
                && second[1] <= first[3] + TOLERANCE;
    }

    /**
     * For each query box, the boxes it overlaps, found through a uniform grid whose cell is the mean extent of the boxes, so a
     * lookup meets only the boxes near it however many there are.
     *
     * @param boxes   the boxes to look in, each {minX, minY, maxX, maxY}
     * @param queries the boxes to look for, same layout
     * @return per query, the indices into {@code boxes} of the boxes it overlaps or touches within tolerance, ascending
     */
    public static int[][] overlapping(double[][] boxes, double[][] queries) {
        double lowX = Double.MAX_VALUE;
        double lowY = Double.MAX_VALUE;
        double highX = -Double.MAX_VALUE;
        double highY = -Double.MAX_VALUE;
        double extent = 0;
        for (double[] box : boxes) {
            lowX = Math.min(lowX, box[0]);
            lowY = Math.min(lowY, box[1]);
            highX = Math.max(highX, box[2]);
            highY = Math.max(highY, box[3]);
            extent += Math.max(box[2] - box[0], box[3] - box[1]) / boxes.length;
        }
        double cell = Math.max(extent, Math.max(highX - lowX, highY - lowY) / MAX_GRID_CELLS_PER_AXIS);
        cell = cell > 0 ? cell : 1;
        Map<Long, List<Integer>> grid = new HashMap<>();
        int[][] found = new int[queries.length][];
        for (int pass = 0; pass < 2; pass++) {
            for (int item = 0; item < (pass == 0 ? boxes.length : queries.length); item++) {
                double[] box = pass == 0 ? boxes[item] : queries[item];
                Set<Integer> hits = new TreeSet<>();
                long lastColumn = (long) Math.floor((box[2] + TOLERANCE) / cell);
                long lastRow = (long) Math.floor((box[3] + TOLERANCE) / cell);
                for (long column = (long) Math.floor((box[0] - TOLERANCE) / cell); column <= lastColumn; column++) {
                    for (long row = (long) Math.floor((box[1] - TOLERANCE) / cell); row <= lastRow; row++) {
                        long key = column * GRID_ROW_STRIDE + row;
                        if (pass == 0) {
                            grid.computeIfAbsent(key, unused -> new ArrayList<>()).add(item);
                        }
                        for (int index : pass == 0 ? List.<Integer>of() : grid.getOrDefault(key, List.of())) {
                            if (boxesTouch(boxes[index], box)) {
                                hits.add(index);
                            }
                        }
                    }
                }
                if (pass == 1) {
                    found[item] = hits.stream().mapToInt(Integer::intValue).toArray();
                }
            }
        }
        return found;
    }

    /**
     * Groups loops into shapes by winding: each counter-clockwise loop is a solid, and a clockwise loop lying inside a solid is a hole
     * of the smallest solid around it. A clockwise loop inside no solid is a solid itself, wound the other way.
     *
     * @param loops packed xy loops in either winding
     * @return one region per solid, its outline first and its holes after, solids counter-clockwise and holes clockwise
     */
    public static List<List<double[]>> regions(List<double[]> loops) {
        List<double[]> solids = new ArrayList<>();
        List<double[]> clockwise = new ArrayList<>();
        for (double[] loop : loops) {
            (area(loop) >= 0 ? solids : clockwise).add(loop);
        }
        List<List<double[]>> regions = new ArrayList<>();
        for (double[] solid : solids) {
            regions.add(new ArrayList<>(List.of(solid)));
        }
        double[][] holeStarts = new double[clockwise.size()][];
        for (int hole = 0; hole < holeStarts.length; hole++) {
            holeStarts[hole] = new double[] {clockwise.get(hole)[0], clockwise.get(hole)[1], clockwise.get(hole)[0], clockwise.get(hole)[1]};
        }
        int[][] nearby = overlapping(regionBounds(regions), holeStarts);
        for (int hole = 0; hole < clockwise.size(); hole++) {
            double[] loop = clockwise.get(hole);
            List<double[]> home = null;
            for (int solid : nearby[hole]) {
                List<double[]> region = regions.get(solid);
                boolean around = contains(region.get(0), loop[0], loop[1]);
                if (around && (home == null || area(region.get(0)) < area(home.get(0)))) {
                    home = region;
                }
            }
            if (home == null) {
                regions.add(new ArrayList<>(List.of(counterClockwise(loop))));
            } else {
                home.add(loop);
            }
        }
        return regions;
    }

    /**
     * Length two edges share when they lie on one line and run in opposite directions, as the edges of two neighbouring stones do.
     *
     * @param first      a polygon, packed xy
     * @param firstEdge  index of the first point of the edge of {@code first}
     * @param second     another polygon, packed xy
     * @param secondEdge index of the first point of the edge of {@code second}
     * @param tolerance  how far from the line, relative to the edge lengths, still counts as on it
     * @return the length of the stretch both edges cover, 0 when they are not facing along one line
     */
    public static double facingOverlap(double[] first, int firstEdge, double[] second, int secondEdge, double tolerance) {
        double[] along = {edge(first, firstEdge, 0), edge(first, firstEdge, 1)};
        double[] other = {edge(second, secondEdge, 0), edge(second, secondEdge, 1)};
        double length = Math.hypot(along[0], along[1]);
        double otherLength = Math.hypot(other[0], other[1]);
        double offsetX = second[2 * secondEdge] - first[2 * firstEdge];
        double offsetY = second[2 * secondEdge + 1] - first[2 * firstEdge + 1];
        boolean facing = length > tolerance && otherLength > tolerance && along[0] * other[0] + along[1] * other[1] < 0
                && Math.abs(along[0] * other[1] - along[1] * other[0]) <= tolerance * length * otherLength
                && Math.abs(offsetX * along[1] - offsetY * along[0]) <= tolerance * length;
        double start = (offsetX * along[0] + offsetY * along[1]) / Math.max(length, tolerance);
        double end = start + (other[0] * along[0] + other[1] * along[1]) / Math.max(length, tolerance);
        double low = Math.max(0, Math.min(start, end));
        double high = Math.min(length, Math.max(start, end));
        return facing ? Math.max(0, high - low) : 0;
    }

    /**
     * Drops repeated points and points that lie on the straight line between their neighbours.
     *
     * @param polygon packed xy
     * @return the polygon with no redundant points, or an empty array when fewer than three remain
     */
    public static double[] simplify(double[] polygon) {
        double[] kept = Arrays.copyOf(polygon, polygon.length);
        boolean changed = true;
        while (changed && size(kept) >= 3) {
            changed = false;
            for (int point = 0; point < size(kept) && size(kept) >= 3; point++) {
                int previous = (point + size(kept) - 1) % size(kept);
                double inX = edge(kept, previous, 0);
                double inY = edge(kept, previous, 1);
                double outX = edge(kept, point, 0);
                double outY = edge(kept, point, 1);
                boolean repeated = Math.hypot(inX, inY) < TOLERANCE;
                boolean straight = Math.abs(inX * outY - inY * outX) <= TOLERANCE * Math.max(Math.hypot(inX + outX, inY + outY), 1)
                        && inX * outX + inY * outY >= 0;
                if (repeated || straight) {
                    System.arraycopy(kept, 2 * point + 2, kept, 2 * point, (size(kept) - point - 1) * 2);
                    kept = Arrays.copyOf(kept, kept.length - 2);
                    changed = true;
                    point--;
                }
            }
        }
        return size(kept) < 3 ? new double[0] : kept;
    }

    /**
     * The cross product of the edge into a point and the edge out of it: positive when the path turns left there.
     *
     * @param polygon packed xy
     * @param from    index of the point before
     * @param through index of the point turned at
     * @param to      index of the point after
     * @return twice the signed area of the triangle the three points make
     */
    public static double turn(double[] polygon, int from, int through, int to) {
        return (polygon[2 * through] - polygon[2 * from]) * (polygon[2 * to + 1] - polygon[2 * through + 1])
                - (polygon[2 * through + 1] - polygon[2 * from + 1]) * (polygon[2 * to] - polygon[2 * through]);
    }

    /**
     * Whether the polygon's inside, at one of its points, lies in the direction of another point: the wedge between the edge out
     * of the point and the edge into it, which for a point where a bridge repeats a corner is the one copy that faces the bridge.
     *
     * @param polygon counter-clockwise packed xy
     * @param corner  index of the point
     * @param x       x of the point looked towards
     * @param y       y of the point looked towards
     * @return true when the direction lies strictly inside the interior wedge
     */
    public static boolean opensToward(double[] polygon, int corner, double x, double y) {
        int count = size(polygon);
        int before = (corner + count - 1) % count;
        int after = (corner + 1) % count;
        double[] out = {polygon[2 * after] - polygon[2 * corner], polygon[2 * after + 1] - polygon[2 * corner + 1]};
        double[] back = {polygon[2 * before] - polygon[2 * corner], polygon[2 * before + 1] - polygon[2 * corner + 1]};
        double[] to = {x - polygon[2 * corner], y - polygon[2 * corner + 1]};
        boolean leftOfOut = out[0] * to[1] - out[1] * to[0] > 0;
        boolean rightOfBack = to[0] * back[1] - to[1] * back[0] > 0;
        return out[0] * back[1] - out[1] * back[0] > 0 ? leftOfOut && rightOfBack : leftOfOut || rightOfBack;
    }

    /**
     * Whether a loop of points through a polygon's points turns left, or runs straight, at every one.
     *
     * @param polygon packed xy
     * @param loop    indices of the points, in order
     * @return true when the loop is convex
     */
    public static boolean convexLoop(double[] polygon, int[] loop) {
        for (int corner = 0; corner < loop.length; corner++) {
            if (turn(polygon, loop[corner], loop[(corner + 1) % loop.length], loop[(corner + 2) % loop.length]) < -TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    /**
     * Joins two loops of point indices that share a diagonal traversed in opposite directions.
     *
     * @param first  indices of one loop, counter-clockwise
     * @param second indices of another loop, counter-clockwise
     * @return the joined loop, or null when the loops share no such edge
     */
    public static int[] joinAcrossDiagonal(int[] first, int[] second) {
        for (int edge = 0; edge < first.length; edge++) {
            for (int other = 0; other < second.length; other++) {
                if (second[other] == first[(edge + 1) % first.length] && second[(other + 1) % second.length] == first[edge]) {
                    int[] joined = new int[first.length + second.length - 2];
                    for (int step = 1; step <= first.length; step++) {
                        joined[step - 1] = first[(edge + step) % first.length];
                    }
                    for (int step = 2; step < second.length; step++) {
                        joined[first.length + step - 2] = second[(other + step) % second.length];
                    }
                    return joined;
                }
            }
        }
        return null;
    }

    /**
     * The first point from which every triangle of a fan over the polygon winds counter-clockwise, so a consumer that takes a
     * face's normal from its first three corners or triangulates it as a fan from its first corner gets it right.
     *
     * @param polygon counter-clockwise packed xy
     * @return the point's index, or -1 when no point sees the whole polygon
     */
    public static int fanStart(double[] polygon) {
        int count = size(polygon);
        for (int start = 0; start < count; start++) {
            boolean fans = true;
            for (int step = 1; step + 1 < count && fans; step++) {
                int second = (start + step) % count;
                int third = (start + step + 1) % count;
                fans = turn(polygon, start, second, third) > TOLERANCE;
            }
            if (fans) {
                return start;
            }
        }
        return -1;
    }
}
