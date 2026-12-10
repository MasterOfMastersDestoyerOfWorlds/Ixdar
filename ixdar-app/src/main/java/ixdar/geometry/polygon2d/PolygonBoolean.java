package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.List;

/**
 * Intersection, union and difference of planar regions, each a list of loops with solids counter-clockwise and holes clockwise:
 * both boundaries are cut where they meet, the pieces the operation wants are kept and chained into loops. Edges that run along
 * each other are kept once.
 */
public final class PolygonBoolean {

    private static final int INTERSECTION = 0;

    private static final int UNION = 1;

    private static final int DIFFERENCE = 2;

    private PolygonBoolean() {
    }

    /**
     * The part of {@code a} that also lies in {@code b}.
     *
     * @param a region, solids counter-clockwise and holes clockwise
     * @param b region, solids counter-clockwise and holes clockwise
     * @return the loops of the overlap, clockwise for a hole; empty when they only touch
     */
    public static List<double[]> intersection(List<double[]> a, List<double[]> b) {
        return combine(a, b, INTERSECTION);
    }

    /**
     * Everything that lies in {@code a} or in {@code b}.
     *
     * @param a region, solids counter-clockwise and holes clockwise
     * @param b region, solids counter-clockwise and holes clockwise
     * @return the loops of the union; the two regions themselves when they do not touch
     */
    public static List<double[]> union(List<double[]> a, List<double[]> b) {
        return combine(a, b, UNION);
    }

    /**
     * The part of {@code a} that does not lie in {@code b}.
     *
     * @param a region, solids counter-clockwise and holes clockwise
     * @param b region, solids counter-clockwise and holes clockwise
     * @return the loops of what is left, clockwise for a hole; {@code a} itself when they do not overlap
     */
    public static List<double[]> difference(List<double[]> a, List<double[]> b) {
        return combine(a, b, DIFFERENCE);
    }

    /**
     * Everything that lies in any of the regions, in one pass over every edge: each edge is cut only by the regions whose box it
     * meets, found through a grid, and kept where no other region covers it, so the cost does not grow with the regions' number
     * squared.
     *
     * @param regions regions, each a list of loops with solids counter-clockwise and holes clockwise
     * @return the loops of the union, clockwise for a hole
     */
    public static List<double[]> unionAll(List<List<double[]>> regions) {
        double[][] boxes = Polygons.regionBounds(regions);
        int[][] neighbours = Polygons.overlapping(boxes, boxes);
        List<double[]> kept = new ArrayList<>();
        for (int own = 0; own < regions.size(); own++) {
            for (double[] loop : regions.get(own)) {
                for (int edge = 0; edge < Polygons.size(loop); edge++) {
                    double dx = Polygons.edge(loop, edge, 0);
                    double dy = Polygons.edge(loop, edge, 1);
                    double[] reach = {Math.min(loop[2 * edge], loop[2 * edge] + dx), Math.min(loop[2 * edge + 1], loop[2 * edge + 1] + dy),
                        Math.max(loop[2 * edge], loop[2 * edge] + dx), Math.max(loop[2 * edge + 1], loop[2 * edge + 1] + dy)};
                    List<Integer> near = new ArrayList<>();
                    List<double[]> nearLoops = new ArrayList<>();
                    for (int other : neighbours[own]) {
                        if (other != own && Polygons.boxesTouch(boxes[other], reach)) {
                            near.add(other);
                            nearLoops.addAll(regions.get(other));
                        }
                    }
                    double[] cuts = near.isEmpty() ? new double[] {0, 1} : PolygonEdges.splitParameters(loop, edge, nearLoops);
                    for (int piece = 0; piece + 1 < cuts.length; piece++) {
                        double startX = loop[2 * edge];
                        double startY = loop[2 * edge + 1];
                        double[] ends = {startX + dx * cuts[piece], startY + dy * cuts[piece], startX + dx * cuts[piece + 1],
                            startY + dy * cuts[piece + 1]};
                        boolean covered = false;
                        for (int other : near) {
                            int relation = PolygonEdges.classify((ends[0] + ends[2]) / 2, (ends[1] + ends[3]) / 2, dx, dy, regions.get(other));
                            covered |= relation == PolygonEdges.INSIDE || relation == PolygonEdges.OPPOSITE_DIRECTION
                                    || relation == PolygonEdges.SAME_DIRECTION && other < own;
                        }
                        if (!covered) {
                            kept.add(ends);
                        }
                    }
                }
            }
        }
        return PolygonEdges.chain(kept);
    }

    private static List<double[]> combine(List<double[]> a, List<double[]> b, int operation) {
        List<double[]> result = new ArrayList<>();
        double[] boxA = Polygons.bounds(a);
        double[] boxB = Polygons.bounds(b);
        boolean apart = boxA[0] > boxB[2] + Polygons.TOLERANCE || boxB[0] > boxA[2] + Polygons.TOLERANCE
                || boxA[1] > boxB[3] + Polygons.TOLERANCE || boxB[1] > boxA[3] + Polygons.TOLERANCE;
        if (apart) {
            if (operation != INTERSECTION) {
                result.addAll(a);
            }
            if (operation == UNION) {
                result.addAll(b);
            }
            return result;
        }
        List<double[]> kept = new ArrayList<>();
        for (int turn = 0; turn < 2; turn++) {
            List<double[]> subject = turn == 0 ? a : b;
            List<double[]> other = turn == 0 ? b : a;
            for (double[] loop : subject) {
                for (int edge = 0; edge < Polygons.size(loop); edge++) {
                    double dx = Polygons.edge(loop, edge, 0);
                    double dy = Polygons.edge(loop, edge, 1);
                    double[] cuts = PolygonEdges.splitParameters(loop, edge, other);
                    for (int piece = 0; piece + 1 < cuts.length; piece++) {
                        double midpoint = (cuts[piece] + cuts[piece + 1]) / 2;
                        int relation = PolygonEdges.classify(loop[2 * edge] + dx * midpoint, loop[2 * edge + 1] + dy * midpoint, dx, dy,
                                other);
                        int wanted = operation == INTERSECTION ? PolygonEdges.INSIDE : PolygonEdges.OUTSIDE;
                        boolean keep = operation == DIFFERENCE
                                ? turn == 0 ? relation == PolygonEdges.OUTSIDE || relation == PolygonEdges.OPPOSITE_DIRECTION
                                        : relation == PolygonEdges.INSIDE
                                : relation == wanted || relation == PolygonEdges.SAME_DIRECTION && turn == 0;
                        if (keep) {
                            double[] from = {loop[2 * edge] + dx * cuts[piece], loop[2 * edge + 1] + dy * cuts[piece]};
                            double[] to = {loop[2 * edge] + dx * cuts[piece + 1], loop[2 * edge + 1] + dy * cuts[piece + 1]};
                            boolean reversed = operation == DIFFERENCE && turn == 1;
                            kept.add(reversed ? new double[] {to[0], to[1], from[0], from[1]}
                                    : new double[] {from[0], from[1], to[0], to[1]});
                        }
                    }
                }
            }
        }
        return PolygonEdges.chain(kept);
    }
}
