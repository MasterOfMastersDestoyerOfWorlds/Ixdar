package ixdar.nodegraph.nodes.picture;

import java.util.Arrays;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.sculpt.StrokeSketch;
import ixdar.graphics.cameras.Camera3D;

/**
 * One stroke of a multiview template as world points on the plane its cell faces, with a
 * parameter along a chosen axis that lets two strokes of the same curve be matched.
 */
public final class CellStroke {

    private static final int XYZ = CurveGeometry.XYZ;

    public final int cell;

    public final Camera3D camera;

    /** Packed xyz, in the order drawn. */
    public final float[] points;

    /** One non-decreasing number per point, set by {@link #parameterize}. */
    public float[] parameters = new float[0];

    /**
     * Place a stroke's points as svg_to_curves does a flat stroke.
     *
     * @param sketch the template
     * @param shape  the stroke's tag
     */
    public CellStroke(StrokeSketch sketch, String shape) {
        cell = sketch.shapeCell(shape);
        camera = sketch.cellCamera(cell);
        float[] pixels = sketch.cellPixels(shape, cell);
        points = new float[pixels.length / 2 * XYZ];
        Vector3f point = new Vector3f();
        for (int at = 0; at < pixels.length / 2; at++) {
            sketch.cellPlanePoint(camera, pixels[at * 2], pixels[at * 2 + 1], point);
            points[at * XYZ] = point.x;
            points[at * XYZ + 1] = point.y;
            points[at * XYZ + 2] = point.z;
        }
    }

    /**
     * How far the stroke's last point lies from its first along an axis.
     *
     * @param axis a unit direction
     * @return the signed distance
     */
    public float travel(Vector3f axis) {
        return coordinate(points.length / XYZ - 1, axis) - coordinate(0, axis);
    }

    /** Put the points in the opposite order. */
    public void reverse() {
        int count = points.length / XYZ;
        for (int at = 0; at < count / 2; at++) {
            for (int axis = 0; axis < XYZ; axis++) {
                float kept = points[at * XYZ + axis];
                points[at * XYZ + axis] = points[(count - 1 - at) * XYZ + axis];
                points[(count - 1 - at) * XYZ + axis] = kept;
            }
        }
    }

    /**
     * Number the points along an axis: by path, the fraction of the stroke's total travel along it
     * (back and forth counted), so a curl keeps its order; by value, the coordinate itself turned
     * to rise with the stroke, refusing a stroke that turns back.
     *
     * @param axis      the shared axis, a unit direction
     * @param direction 1 when the strokes' coordinate rises overall, -1 when it falls
     * @param byPath    whether to number by path instead of by value
     * @param label     the stroke, for the refusals
     * @throws IllegalArgumentException when the stroke never moves along the axis, or by value turns
     *                                  back
     */
    public void parameterize(Vector3f axis, float direction, boolean byPath, String label) {
        parameters = new float[points.length / XYZ];
        for (int at = 1; at < parameters.length; at++) {
            float step = direction * (coordinate(at, axis) - coordinate(at - 1, axis));
            if (!byPath && step < 0f) {
                throw new IllegalArgumentException(label + " turns back along the shared axis at point " + at
                        + "; match by path to follow a curl");
            }
            parameters[at] = parameters[at - 1] + (byPath ? Math.abs(step) : step);
        }
        float total = parameters[parameters.length - 1];
        if (total == 0f) {
            throw new IllegalArgumentException(label + " never moves along the shared axis, so nothing places its "
                    + "points against the partner");
        }
        float start = direction * coordinate(0, axis);
        for (int at = 0; at < parameters.length; at++) {
            parameters[at] = byPath ? parameters[at] / total : parameters[at] + start;
        }
    }

    /**
     * The stroke's point at a parameter, interpolated along the segment holding it.
     *
     * @param parameter a number on the scale {@link #parameterize} set
     * @param dest      receives the point
     * @param scratch   a vector to work in
     */
    public void pointAt(float parameter, Vector3f dest, Vector3f scratch) {
        int found = Arrays.binarySearch(parameters, parameter);
        int segment = found >= 0 ? found : -found - 2;
        while (segment + 1 < parameters.length && parameters[segment + 1] <= parameter) {
            segment++;
        }
        segment = Math.max(0, Math.min(segment, parameters.length - 2));
        float span = parameters[segment + 1] - parameters[segment];
        float weight = span > 0f ? Math.min(1f, Math.max(0f, (parameter - parameters[segment]) / span)) : 0f;
        dest.set(points[segment * XYZ], points[segment * XYZ + 1], points[segment * XYZ + 2]).lerp(
                scratch.set(points[(segment + 1) * XYZ], points[(segment + 1) * XYZ + 1],
                        points[(segment + 1) * XYZ + 2]), weight);
    }

    /**
     * A point's coordinate along an axis.
     *
     * @param point the point's index
     * @param axis  a unit direction
     * @return the dot product
     */
    private float coordinate(int point, Vector3f axis) {
        return points[point * XYZ] * axis.x + points[point * XYZ + 1] * axis.y + points[point * XYZ + 2] * axis.z;
    }
}
