package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * The frame of the plane a set of closed curves lies in: across as the horizontal direction in the plane, up as near world +Y as
 * the plane allows, and a normal. Curves are read into the frame as packed xy loops and written back out of it.
 */
public final class CurvePlane {

    private static final double FACING_TOLERANCE = 1e-6;

    private static final double CLOSING_POINT_GAP = 1e-5;

    /** Unit direction along the plane's horizontal. */
    public final double[] across = new double[3];

    /** Unit direction up the plane. */
    public final double[] up = new double[3];

    /** Unit direction out of the plane. */
    public final double[] normal = new double[3];

    /** Distance of the plane from the world origin along {@link #normal}. */
    public final double offset;

    /**
     * Fits the frame to a closed curve: its normal by Newell's method, signed toward +Z, then +X, then +Y.
     *
     * @param outline curve geometry whose first curve fixes the plane
     */
    public CurvePlane(CurveGeometry outline) {
        this(outline.positions, outline.firstPoint(0), outline.pointCount(0));
    }

    /**
     * Fits the frame to a closed loop of points, as {@link #CurvePlane(CurveGeometry)} does.
     *
     * @param points the points holding the loop
     * @param first  index of the loop's first point
     * @param count  number of points in the loop
     */
    public CurvePlane(PackedPoints points, int first, int count) {
        for (int point = 0; point < count; point++) {
            int next = (point + 1) % count;
            double[] from = {points.get(first + point, 0), points.get(first + point, 1), points.get(first + point, 2)};
            double[] to = {points.get(first + next, 0), points.get(first + next, 1), points.get(first + next, 2)};
            normal[0] += (from[1] - to[1]) * (from[2] + to[2]);
            normal[1] += (from[2] - to[2]) * (from[0] + to[0]);
            normal[2] += (from[0] - to[0]) * (from[1] + to[1]);
        }
        double length = Math.sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2]);
        int axis = 2;
        for (int candidate : new int[] {2, 0, 1}) {
            if (Math.abs(normal[candidate]) > FACING_TOLERANCE * length) {
                axis = candidate;
                break;
            }
        }
        double sign = normal[axis] < 0 ? -1 : 1;
        for (int component = 0; component < 3; component++) {
            normal[component] *= sign / length;
        }
        double[] reference = Math.abs(normal[1]) > 1 - FACING_TOLERANCE ? new double[] {1, 0, 0} : new double[] {0, 1, 0};
        double along = reference[0] * normal[0] + reference[1] * normal[1] + reference[2] * normal[2];
        double upLength = 0;
        for (int component = 0; component < 3; component++) {
            up[component] = reference[component] - along * normal[component];
            upLength += up[component] * up[component];
        }
        for (int component = 0; component < 3; component++) {
            up[component] /= Math.sqrt(upLength);
        }
        across[0] = up[1] * normal[2] - up[2] * normal[1];
        across[1] = up[2] * normal[0] - up[0] * normal[2];
        across[2] = up[0] * normal[1] - up[1] * normal[0];
        offset = normal[0] * points.get(first, 0) + normal[1] * points.get(first, 1) + normal[2] * points.get(first, 2);
    }

    private CurvePlane(CurvePlane front) {
        for (int component = 0; component < 3; component++) {
            across[component] = -front.across[component];
            up[component] = front.up[component];
            normal[component] = -front.normal[component];
        }
        offset = -front.offset;
    }

    /**
     * The same plane seen from behind: its normal and its horizontal reversed, so a loop that runs clockwise in this frame runs
     * counter-clockwise in the other.
     *
     * @return the mirrored frame
     */
    public CurvePlane fromBehind() {
        return new CurvePlane(this);
    }

    /**
     * The plane of a curve set, when it has a curve to fit.
     *
     * @param curves curve geometry, or null
     * @return the plane fitted to its first curve, or null when there is none
     */
    public static CurvePlane of(CurveGeometry curves) {
        return curves == null || curves.curveCount() == 0 || curves.pointCount(0) < 3 ? null : new CurvePlane(curves);
    }

    /**
     * The corners of one face of a mesh, in the face's winding.
     *
     * @param mesh   the mesh
     * @param faceId id of the face
     * @return its corner positions
     */
    public static PackedPoints faceCorners(MeshTopology mesh, int faceId) {
        PackedPoints corners = new PackedPoints(mesh.faceVertexCount(faceId));
        Vector3f position = new Vector3f();
        for (int corner = 0; corner < corners.size(); corner++) {
            mesh.vertexPosition(mesh.faceVertexAt(faceId, corner), position);
            corners.set(corner, position.x, position.y, position.z);
        }
        return corners;
    }

    /**
     * Every curve of a geometry with at least three points, in the plane's frame.
     *
     * @param curves curve geometry
     * @return the curves as packed (across, up) pairs, the out-of-plane distance dropped and a repeated closing point removed
     */
    public List<double[]> loops(CurveGeometry curves) {
        List<double[]> loops = new ArrayList<>();
        for (int curve = 0; curve < curves.curveCount(); curve++) {
            if (curves.pointCount(curve) < 3) {
                continue;
            }
            loops.add(flatten(curves.positions, curves.firstPoint(curve), curves.pointCount(curve)));
        }
        return loops;
    }

    /**
     * One loop of points in the plane's frame.
     *
     * @param points the points holding the loop
     * @param first  index of the loop's first point
     * @param count  number of points in the loop
     * @return packed (across, up) pairs, the out-of-plane distance dropped and a repeated closing point removed
     */
    public double[] flatten(PackedPoints points, int first, int count) {
        double gap = 0;
        for (int axis = 0; axis < 3; axis++) {
            gap += Math.abs(points.get(first, axis) - points.get(first + count - 1, axis));
        }
        int kept = count - (count > 3 && gap < CLOSING_POINT_GAP ? 1 : 0);
        double[] flat = new double[kept * 2];
        for (int point = 0; point < kept; point++) {
            for (int axis = 0; axis < 2; axis++) {
                double[] direction = axis == 0 ? across : up;
                flat[2 * point + axis] = direction[0] * points.get(first + point, 0) + direction[1] * points.get(first + point, 1)
                        + direction[2] * points.get(first + point, 2);
            }
        }
        return flat;
    }

    /**
     * A point of the plane in world space.
     *
     * @param acrossCoordinate position along the plane's horizontal
     * @param upCoordinate     position up the plane
     * @param axis             0, 1 or 2 for x, y or z
     * @return that world coordinate
     */
    public float world(double acrossCoordinate, double upCoordinate, int axis) {
        return (float) (normal[axis] * offset + across[axis] * acrossCoordinate + up[axis] * upCoordinate);
    }

    /**
     * Sets a point of a list to a point of the plane.
     *
     * @param points           the list to write
     * @param index            which point to set
     * @param acrossCoordinate position along the plane's horizontal
     * @param upCoordinate     position up the plane
     */
    public void place(PackedPoints points, int index, double acrossCoordinate, double upCoordinate) {
        points.set(index, world(acrossCoordinate, upCoordinate, 0), world(acrossCoordinate, upCoordinate, 1),
                world(acrossCoordinate, upCoordinate, 2));
    }

    /**
     * Loops written back as closed curves in the plane.
     *
     * @param loops packed (across, up) pairs
     * @return a bundle holding one closed curve per loop and no mesh
     */
    public GeometryBundle bundle(List<double[]> loops) {
        if (loops.isEmpty()) {
            return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.singlePolyline(new PackedPoints(), false));
        }
        List<PackedPoints> curves = new ArrayList<>();
        for (double[] polygon : loops) {
            PackedPoints points = new PackedPoints(Polygons.size(polygon));
            for (int point = 0; point < points.size(); point++) {
                place(points, point, polygon[2 * point], polygon[2 * point + 1]);
            }
            curves.add(points);
        }
        boolean[] closed = new boolean[loops.size()];
        Arrays.fill(closed, true);
        return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.of(curves, closed));
    }
}
