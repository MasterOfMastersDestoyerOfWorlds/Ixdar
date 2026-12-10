package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3d;

import ixdar.geometry.mesh.data.bundle.CurveArc;

/**
 * Offsets of planar regions by a distance, holes included: edges moved sideways, joined round or mitred, folds removed by keeping
 * the positive winding area. After Clipper (https://www.angusj.com/clipper2, Boost Software License 1.0), written from its description.
 */
public final class PolygonOffset {

    private static final double SAMPLE_STEP_RATIO = 1e-6;

    private static final double REVERSAL_SINE = 1e-9;

    private static final Vector3d PLANE_NORMAL = new Vector3d(0.0, 0.0, 1.0);

    private static final double MITRE_DENOMINATOR_FLOOR = 1e-12;

    private PolygonOffset() {
    }

    /**
     * The region with every edge moved a distance sideways, the corners joined and the loops that folds leave removed.
     *
     * @param loops           the region's loops, packed xy, in either winding: a loop nested inside an odd number of others is a
     *                        hole, any other a solid
     * @param distance        how far the boundary moves: positive grows the solids and shrinks the holes, negative the reverse
     * @param round           true to join corners with arcs about the corner, false to mitre them
     * @param miterLimit      longest mitre point, as a multiple of the distance, that is kept; a sharper corner is bevelled
     * @param quarterSegments straight segments an arc of a quarter turn is cut into
     * @return the offset region's loops, counter-clockwise solids and clockwise holes; empty when nothing is left
     */
    public static List<double[]> offset(List<double[]> loops, double distance, boolean round, double miterLimit, int quarterSegments) {
        List<double[]> region = new ArrayList<>();
        for (double[] loop : loops) {
            int depth = 0;
            for (double[] other : loops) {
                depth += other != loop && Polygons.contains(other, loop[0], loop[1]) ? 1 : 0;
            }
            double[] tidy = Polygons.simplify(loop);
            boolean solid = depth % 2 == 0;
            if (tidy.length > 0) {
                region.add(solid == Polygons.area(tidy) > 0 ? tidy : Polygons.reversed(tidy));
            }
        }
        if (distance == 0) {
            return region;
        }
        double leftSign = distance < 0 ? 1 : -1;
        List<double[]> raw = new ArrayList<>();
        for (double[] loop : region) {
            raw.add(rawOffset(loop, leftSign * Math.abs(distance), round, miterLimit, quarterSegments));
        }
        return positiveBoundary(raw);
    }

    /**
     * One loop with every edge moved sideways and the corners joined, folds and all.
     *
     * @param loop            packed xy with no repeated or collinear points
     * @param leftDistance    how far to move each edge to its left; negative moves it to the right
     * @param round           true for arc joins, false for mitres
     * @param miterLimit      longest mitre point, as a multiple of the distance, that is kept
     * @param quarterSegments straight segments an arc of a quarter turn is cut into
     * @return the raw offset loop, which may cross itself; a corner on the inside of the move is passed through
     */
    public static double[] rawOffset(double[] loop, double leftDistance, boolean round, double miterLimit, int quarterSegments) {
        int count = Polygons.size(loop);
        double leftSign = Math.signum(leftDistance);
        double distance = Math.abs(leftDistance);
        List<double[]> points = new ArrayList<>();
        for (int corner = 0; corner < count; corner++) {
            double[] in = unitEdge(loop, (corner + count - 1) % count);
            double[] out = unitEdge(loop, corner);
            double[] inNormal = {-leftSign * in[1] * distance, leftSign * in[0] * distance};
            double[] outNormal = {-leftSign * out[1] * distance, leftSign * out[0] * distance};
            double cross = in[0] * out[1] - in[1] * out[0];
            double dot = in[0] * out[0] + in[1] * out[1];
            boolean reversal = Math.abs(cross) < REVERSAL_SINE && dot < 0;
            double x = loop[2 * corner];
            double y = loop[2 * corner + 1];
            if (cross * leftSign >= 0 && !reversal) {
                points.add(shifted(x, y, inNormal[0], inNormal[1]));
                points.add(shifted(x, y, 0, 0));
                points.add(shifted(x, y, outNormal[0], outNormal[1]));
            } else if (round) {
                double sweep = reversal ? -leftSign * Math.PI : Math.atan2(cross, dot);
                int steps = (int) Math.ceil(Math.abs(sweep) / (Math.PI / 2 / quarterSegments));
                CurveArc arc = CurveArc.fromAngles(new Vector3d(x, y, 0.0), distance, Math.atan2(inNormal[1], inNormal[0]),
                        sweep, PLANE_NORMAL);
                Vector3d onArc = new Vector3d();
                for (int step = 0; step <= steps; step++) {
                    arc.pointAt(sweep * step / steps, onArc);
                    points.add(new double[] {onArc.x, onArc.y});
                }
            } else if (1 + dot > MITRE_DENOMINATOR_FLOOR && 2 / (1 + dot) <= miterLimit * miterLimit) {
                points.add(shifted(x, y, (inNormal[0] + outNormal[0]) / (1 + dot), (inNormal[1] + outNormal[1]) / (1 + dot)));
            } else {
                points.add(shifted(x, y, inNormal[0], inNormal[1]));
                points.add(shifted(x, y, outNormal[0], outNormal[1]));
            }
        }
        double[] packed = new double[2 * points.size()];
        for (int point = 0; point < points.size(); point++) {
            packed[2 * point] = points.get(point)[0];
            packed[2 * point + 1] = points.get(point)[1];
        }
        return packed;
    }

    /**
     * The boundary of the area that loops wind round counter-clockwise more times than clockwise.
     *
     * @param loops packed xy loops that may cross each other and themselves
     * @return closed loops, counter-clockwise around positive area and clockwise around holes in it
     */
    public static List<double[]> positiveBoundary(List<double[]> loops) {
        double[] box = Polygons.bounds(loops);
        double step = SAMPLE_STEP_RATIO * Math.max(box[2] - box[0], box[3] - box[1]);
        List<double[]> kept = new ArrayList<>();
        for (double[] loop : loops) {
            for (int edge = 0; edge < Polygons.size(loop); edge++) {
                double[] side = Polygons.segment(loop, edge);
                double[] unit = unitEdge(loop, edge);
                double[] cuts = Double.isNaN(unit[0]) ? new double[0] : PolygonEdges.splitParameters(loop, edge, loops);
                for (int piece = 0; piece + 1 < cuts.length; piece++) {
                    double middle = (cuts[piece] + cuts[piece + 1]) / 2;
                    double[] left = shifted(side[0] + side[2] * middle, side[1] + side[3] * middle, -unit[1] * step, unit[0] * step);
                    double[] right = shifted(side[0] + side[2] * middle, side[1] + side[3] * middle, unit[1] * step, -unit[0] * step);
                    if (winding(loops, left[0], left[1]) > 0 && winding(loops, right[0], right[1]) <= 0) {
                        kept.add(new double[] {side[0] + side[2] * cuts[piece], side[1] + side[3] * cuts[piece],
                            side[0] + side[2] * cuts[piece + 1], side[1] + side[3] * cuts[piece + 1]});
                    }
                }
            }
        }
        return PolygonEdges.chain(kept);
    }

    /**
     * How many times loops wind counter-clockwise round a point, less the clockwise turns.
     *
     * @param loops packed xy loops
     * @param x     point x
     * @param y     point y
     * @return the winding number; a point on a loop may read either side of it
     */
    public static int winding(List<double[]> loops, double x, double y) {
        int turns = 0;
        for (double[] side : Polygons.sides(loops)) {
            double toward = side[2] * (y - side[1]) - side[3] * (x - side[0]);
            boolean up = side[1] <= y && side[1] + side[3] > y;
            boolean down = side[1] > y && side[1] + side[3] <= y;
            turns += up && toward > 0 ? 1 : down && toward < 0 ? -1 : 0;
        }
        return turns;
    }

    private static double[] unitEdge(double[] loop, int edge) {
        double length = Math.hypot(Polygons.edge(loop, edge, 0), Polygons.edge(loop, edge, 1));
        return new double[] {Polygons.edge(loop, edge, 0) / length, Polygons.edge(loop, edge, 1) / length};
    }

    private static double[] shifted(double x, double y, double shiftX, double shiftY) {
        return new double[] {x + shiftX, y + shiftY};
    }
}
