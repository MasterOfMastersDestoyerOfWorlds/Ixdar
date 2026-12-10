package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Regions with holes made of loops: which hole belongs to which solid, and one solid with its holes joined into a single simple
 * polygon by bridges (Eberly, "Triangulation by Ear Clipping"), so a routine for simple polygons can handle it.
 */
public final class PolygonRegions {

    private PolygonRegions() {
    }

    /**
     * Sorts loops into solids and the holes inside them: a counter-clockwise loop is a solid, a clockwise loop a hole of the
     * smallest solid that contains it.
     *
     * @param loops packed xy loops
     * @return one list per solid, the solid first and its holes after it
     */
    public static List<List<double[]>> group(List<double[]> loops) {
        List<List<double[]>> regions = new ArrayList<>();
        for (double[] loop : loops) {
            if (Polygons.area(loop) > 0) {
                List<double[]> region = new ArrayList<>();
                region.add(loop);
                regions.add(region);
            }
        }
        for (double[] loop : loops) {
            if (Polygons.area(loop) < 0) {
                regions.stream().filter(region -> Polygons.contains(region.get(0), loop[0], loop[1]))
                        .min(Comparator.comparingDouble(region -> Polygons.area(region.get(0)))).ifPresent(region -> region.add(loop));
            }
        }
        return regions;
    }

    /**
     * Joins a solid and its holes into one polygon: each hole, rightmost first, is bridged from its rightmost point to a corner it
     * sees, the bridge's two ends repeated. A corner level with that point is the one seen; of repeated copies, the one facing it.
     *
     * @param solid counter-clockwise packed xy
     * @param holes clockwise packed xy loops inside the solid
     * @return the joined polygon, counter-clockwise, with each bridge's two corners appearing twice
     */
    public static double[] bridge(double[] solid, List<double[]> holes) {
        double[] polygon = solid;
        List<double[]> ordered = new ArrayList<>(holes);
        ordered.sort(Comparator.comparingDouble((double[] hole) -> -Polygons.bounds(hole)[2]));
        for (double[] hole : ordered) {
            int start = 0;
            for (int corner = 1; corner < Polygons.size(hole); corner++) {
                start = hole[2 * corner] > hole[2 * start] ? corner : start;
            }
            double x = hole[2 * start];
            double y = hole[2 * start + 1];
            double nearest = Double.MAX_VALUE;
            int hit = 0;
            for (int edge = 0; edge < Polygons.size(polygon); edge++) {
                double[] side = Polygons.segment(polygon, edge);
                int end = (edge + 1) % Polygons.size(polygon);
                boolean crosses = side[1] <= y && side[1] + side[3] > y || side[1] > y && side[1] + side[3] <= y;
                boolean atStart = polygon[2 * edge + 1] == y;
                boolean atEnd = polygon[2 * end + 1] == y;
                double at = !crosses ? Double.MAX_VALUE : atStart ? polygon[2 * edge] : atEnd ? polygon[2 * end]
                        : side[0] + (y - side[1]) / side[3] * side[2];
                if (crosses && at >= x - Polygons.TOLERANCE && at < nearest) {
                    nearest = at;
                    hit = atStart ? edge : atEnd ? end : side[2] > 0 ? end : edge;
                }
            }
            double[] triangle = {x, y, nearest, y, polygon[2 * hit], polygon[2 * hit + 1]};
            int meet = hit;
            double bestAngle = Double.MAX_VALUE;
            double bestReach = Double.MAX_VALUE;
            for (int corner = 0; corner < Polygons.size(polygon); corner++) {
                int before = (corner + Polygons.size(polygon) - 1) % Polygons.size(polygon);
                int after = (corner + 1) % Polygons.size(polygon);
                boolean reflex = Polygons.turn(polygon, before, corner, after) < 0;
                double angle = Math.abs(Math.atan2(polygon[2 * corner + 1] - y, polygon[2 * corner] - x));
                double reach = Math.hypot(polygon[2 * corner] - x, polygon[2 * corner + 1] - y);
                boolean touchesRay = polygon[2 * corner + 1] == y && polygon[2 * corner] >= x && polygon[2 * corner] < nearest;
                if (reflex && corner != hit && (touchesRay || Polygons.contains(triangle, polygon[2 * corner], polygon[2 * corner + 1]))
                        && (angle < bestAngle || angle == bestAngle && reach < bestReach)) {
                    meet = corner;
                    bestAngle = angle;
                    bestReach = reach;
                }
            }
            for (int copy = 0; copy < Polygons.size(polygon); copy++) {
                if (polygon[2 * copy] == polygon[2 * meet] && polygon[2 * copy + 1] == polygon[2 * meet + 1]
                        && Polygons.opensToward(polygon, copy, x, y)) {
                    meet = copy;
                    break;
                }
            }
            double[] joined = new double[polygon.length + 2 * Polygons.size(hole) + 4];
            System.arraycopy(polygon, 0, joined, 0, 2 * (meet + 1));
            int next = 2 * (meet + 1);
            for (int step = 0; step <= Polygons.size(hole); step++) {
                int corner = (start + step) % Polygons.size(hole);
                joined[next++] = hole[2 * corner];
                joined[next++] = hole[2 * corner + 1];
            }
            joined[next++] = polygon[2 * meet];
            joined[next++] = polygon[2 * meet + 1];
            System.arraycopy(polygon, 2 * (meet + 1), joined, next, polygon.length - 2 * (meet + 1));
            polygon = joined;
        }
        return polygon;
    }
}
