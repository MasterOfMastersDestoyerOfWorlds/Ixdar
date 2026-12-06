package ixdar.geometry.mesh.data.representation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ixdar.geometry.polygon2d.ConvexParts;
import ixdar.geometry.polygon2d.CurvePlane;
import ixdar.geometry.polygon2d.Polygons;

/**
 * Flat faces for planar regions, each one island: a region one corner sees whole is one face, any other is cut into convex faces
 * that share their corners.
 */
public final class PlanarFaces {

    /** The faces, wound counter-clockwise seen from the plane's normal. */
    public final HalfEdgeMesh mesh;

    /** For each face, the index of the region it fills. */
    public final int[] region;

    /**
     * Builds the faces of the regions.
     *
     * @param plane   the plane the regions lie in
     * @param regions one list per region, its counter-clockwise solid first and its clockwise holes after
     */
    public PlanarFaces(CurvePlane plane, List<List<double[]>> regions) {
        List<double[]> points = new ArrayList<>();
        List<Integer> faceSizes = new ArrayList<>();
        List<Integer> corners = new ArrayList<>();
        List<Integer> sources = new ArrayList<>();
        for (int index = 0; index < regions.size(); index++) {
            List<double[]> loops = regions.get(index);
            double[] solid = loops.get(0);
            boolean whole = loops.size() == 1 && Polygons.fanStart(solid) >= 0;
            Map<List<Double>, Integer> shared = new HashMap<>();
            for (double[] part : whole ? List.of(solid) : ConvexParts.ofRegion(solid, loops.subList(1, loops.size()))) {
                int size = Polygons.size(part);
                int first = Math.max(0, Polygons.fanStart(part));
                for (int step = 0; step < size; step++) {
                    int corner = (first + step) % size;
                    double[] point = {part[2 * corner], part[2 * corner + 1]};
                    corners.add(shared.computeIfAbsent(List.of(point[0], point[1]), key -> {
                        points.add(point);
                        return points.size() - 1;
                    }));
                }
                faceSizes.add(size);
                sources.add(index);
            }
        }
        PackedPoints positions = new PackedPoints(points.size());
        for (int point = 0; point < points.size(); point++) {
            plane.place(positions, point, points.get(point)[0], points.get(point)[1]);
        }
        mesh = HalfEdgeMeshOps.bulkAllocateMixed(positions, faceSizes.stream().mapToInt(Integer::intValue).toArray(),
                corners.stream().mapToInt(Integer::intValue).toArray());
        mesh.computeNormals();
        region = sources.stream().mapToInt(Integer::intValue).toArray();
    }
}
