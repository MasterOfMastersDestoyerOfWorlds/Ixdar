package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a simple counter-clockwise polygon into convex parts: {@link EarClipping} triangles merged across shared diagonals while
 * the result stays convex (Hertel and Mehlhorn), so no more than four times the optimal count remain.
 */
public final class ConvexParts {

    private ConvexParts() {
    }

    /**
     * Splits a polygon with holes into convex polygons that tile it, the holes left empty.
     *
     * @param solid counter-clockwise packed xy without repeated or collinear points
     * @param holes clockwise packed xy loops inside it
     * @return the convex parts, each counter-clockwise
     */
    public static List<double[]> ofRegion(double[] solid, List<double[]> holes) {
        return of(holes.isEmpty() ? solid : PolygonRegions.bridge(solid, holes));
    }

    /**
     * Splits a polygon into convex polygons that tile it.
     *
     * @param polygon counter-clockwise packed xy without repeated or collinear points
     * @return the convex parts, each counter-clockwise; a convex polygon comes back whole
     */
    public static List<double[]> of(double[] polygon) {
        List<int[]> parts = new ArrayList<>(EarClipping.ofPoints(polygon).build().triangles);
        boolean merged = parts.size() > 1;
        while (merged) {
            merged = false;
            for (int first = 0; first < parts.size() && !merged; first++) {
                for (int second = first + 1; second < parts.size() && !merged; second++) {
                    int[] union = Polygons.joinAcrossDiagonal(parts.get(first), parts.get(second));
                    if (union != null && Polygons.convexLoop(polygon, union)) {
                        parts.set(first, union);
                        parts.remove(second);
                        merged = true;
                    }
                }
            }
        }
        List<double[]> result = new ArrayList<>();
        for (int[] part : parts) {
            double[] points = new double[2 * part.length];
            for (int corner = 0; corner < part.length; corner++) {
                points[2 * corner] = polygon[2 * part[corner]];
                points[2 * corner + 1] = polygon[2 * part[corner] + 1];
            }
            result.add(Polygons.simplify(points));
        }
        return result;
    }
}
