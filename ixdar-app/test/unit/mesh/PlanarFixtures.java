package unit.mesh;

import java.util.Map;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.polygon2d.CurvePlane;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.api.MeshNode;

/**
 * Hand-authored planar shapes for the curve and face tests: counter-clockwise polygons, packed xy, and the curve bundles that
 * carry them.
 */
public final class PlanarFixtures {

    private static final String MERGE_CURVES = "merge_curves.dsl";
    private static final int ARC_SEGMENTS = 8;

    private static final int CIRCLE_SEGMENTS = 48;

    private PlanarFixtures() {
    }

    /**
     * Closed curves in the z = 0 plane, one per polygon.
     *
     * @param polygons packed xy polygons
     * @return a bundle holding them as closed curves
     */
    public static GeometryBundle curves(List<double[]> polygons) {
        GeometryBundle result = GeometryFixtures.geometry(MERGE_CURVES);
        for (double[] polygon : polygons) {
            GeometryBundle loop = GeometryFixtures.geometry("polyline.dsl", Map.of(
                    "path.points", GeometryFixtures.planarPointsText(polygon), "path.closed", true));
            result = GeometryFixtures.geometry(MERGE_CURVES, Map.of("joined.a", result, "joined.b", loop));
        }
        return result;
    }

    /**
     * The loops of a curve bundle, read in the frame the nodes fit to it: its outlines come out counter-clockwise (positive
     * area) and its holes clockwise, whichever way round the z = 0 plane the bundle's curves wind.
     *
     * @param bundle a bundle of curves in that plane
     * @return the curves as packed xy loops, none for a bundle without curves
     */
    public static List<double[]> loops(GeometryBundle bundle) {
        CurveGeometry curves = CurveGeometry.of(bundle);
        CurvePlane plane = CurvePlane.of(curves);
        return plane == null ? List.of() : plane.loops(curves);
    }

    /**
     * A mesh of faces that share no vertices, in the z = 0 plane.
     *
     * @param corners   the x and y of every corner, face after face
     * @param faceSizes the corner count of each face
     * @return the mesh
     */
    public static HalfEdgeMesh islands(float[][] corners, int[] faceSizes) {
        PackedPoints points = GeometryFixtures.planarPoints(corners);
        int[] indices = new int[corners.length];
        for (int corner = 0; corner < corners.length; corner++) {
            indices[corner] = corner;
        }
        return HalfEdgeMeshOps.bulkAllocateMixed(points, faceSizes, indices);
    }

    /**
     * Evaluates a node whose geometry input is a mesh of islands.
     *
     * @param node        the node under test
     * @param port        the node's geometry input
     * @param corners     the x and y of every corner, face after face
     * @param faceSizes   the corner count of each face
     * @param namedInputs further inputs as port name, value, port name, value
     * @return the context after evaluation
     */
    public static MapNodeContext evaluateOnIslands(MeshNode node, String port, float[][] corners, int[] faceSizes,
            Object... namedInputs) {
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(port, GeometryBundle.ofMesh(islands(corners, faceSizes)));
        for (int input = 0; input < namedInputs.length; input += 2) {
            context.setInput((String) namedInputs[input], namedInputs[input + 1]);
        }
        node.evaluate(context);
        return context;
    }

    /**
     * The signed areas of a mesh's faces seen from +Z, positive for a face that faces +Z.
     *
     * @param mesh a mesh of faces parallel to the z = const planes
     * @return one area per face
     */
    public static double[] faceAreas(MeshTopology mesh) {
        double[] areas = new double[mesh.faceCount()];
        for (int face = 0; face < areas.length; face++) {
            areas[face] = Polygons.area(CurvePlane.of(CurveGeometry.planar(new float[] {0, 0, 1, 0, 0, 1}, true)).flatten(
                    CurvePlane.faceCorners(mesh, mesh.faceIdAt(face)), 0, mesh.faceVertexCount(mesh.faceIdAt(face))));
        }
        return areas;
    }

    /**
     * The demo gable: a 10 m wide wall, 5 m to the eaves and 8 m to the ridge, standing on y = 0, centred on x = 0.
     *
     * @param scale factor applied to every dimension
     * @return counter-clockwise outline
     */
    public static double[] gable(double scale) {
        double[] outline = {-5, 0, 5, 0, 5, 5, 0, 8, -5, 5};
        return Arrays.stream(outline).map(value -> value * scale).toArray();
    }

    /**
     * The demo gable's openings: a door, a rose and two pointed windows.
     *
     * @param scale factor applied to every dimension
     * @return counter-clockwise openings
     */
    public static List<double[]> gableOpenings(double scale) {
        return List.of(rectangle(-0.8 * scale, 0, 0.8 * scale, 2.8 * scale), circle(0, 5.8 * scale, 0.9 * scale),
                lancet(-2.7 * scale, 1.9 * scale, 0.5 * scale, 1.7 * scale), lancet(2.7 * scale, 1.9 * scale, 0.5 * scale, 1.7 * scale));
    }

    /**
     * An axis-aligned rectangle.
     *
     * @param x0 left
     * @param y0 bottom
     * @param x1 right
     * @param y1 top
     * @return counter-clockwise polygon
     */
    public static double[] rectangle(double x0, double y0, double x1, double y1) {
        return new double[] {x0, y0, x1, y0, x1, y1, x0, y1};
    }

    /**
     * A regular polygon close to a circle.
     *
     * @param centreX centre x
     * @param centreY centre y
     * @param radius  distance from the centre to each point
     * @return counter-clockwise polygon
     */
    public static double[] circle(double centreX, double centreY, double radius) {
        double[] points = new double[CIRCLE_SEGMENTS * 2];
        for (int point = 0; point < CIRCLE_SEGMENTS; point++) {
            double angle = 2 * Math.PI * point / CIRCLE_SEGMENTS;
            points[2 * point] = centreX + radius * Math.cos(angle);
            points[2 * point + 1] = centreY + radius * Math.sin(angle);
        }
        return points;
    }

    /**
     * An equilateral pointed-arch opening: vertical sides to the spring line, then two arcs of radius twice the half width.
     *
     * @param centre     x of the axis
     * @param sill       height of the flat bottom
     * @param halfWidth  half the width between the jambs
     * @param springRise height of the spring line above the sill
     * @return counter-clockwise polygon
     */
    public static double[] lancet(double centre, double sill, double halfWidth, double springRise) {
        double spring = sill + springRise;
        List<Double> points = new ArrayList<>(List.of(centre - halfWidth, sill, centre + halfWidth, sill));
        for (int step = 0; step <= ARC_SEGMENTS; step++) {
            double angle = Math.PI / 3 * step / ARC_SEGMENTS;
            points.add(centre - halfWidth + 2 * halfWidth * Math.cos(angle));
            points.add(spring + 2 * halfWidth * Math.sin(angle));
        }
        for (int step = ARC_SEGMENTS - 1; step >= 0; step--) {
            double angle = Math.PI / 3 * step / ARC_SEGMENTS;
            points.add(centre + halfWidth - 2 * halfWidth * Math.cos(angle));
            points.add(spring + 2 * halfWidth * Math.sin(angle));
        }
        return points.stream().mapToDouble(Double::doubleValue).toArray();
    }
}
