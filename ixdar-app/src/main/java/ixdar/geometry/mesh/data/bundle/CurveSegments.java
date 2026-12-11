package ixdar.geometry.mesh.data.bundle;

import java.util.Arrays;
import java.util.List;

import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * The exact shape of curves beside their sampled points in {@link CurveGeometry}: per curve a chain
 * of line, rational quadratic Bezier or cubic Bezier segments, control points in doubles, each
 * segment's stored in full. An arc of sweep theta is a rational quadratic of weight cos(theta / 2).
 */
public final class CurveSegments {

    public static final int LINE = 0;

    public static final int RATIONAL_QUADRATIC = 1;

    public static final int CUBIC = 2;

    public static final int MAX_CONTROLS = 4;

    public static final int ENDPOINT_FRACTION_DENOMINATOR = 10_000;

    public static final int INTEGRATION_INTERVALS = 64;

    public static final double[] GAUSS_NODES = { 0.0, 0.5384693101056831, -0.5384693101056831, 0.9061798459386640,
        -0.9061798459386640 };

    public static final double[] GAUSS_WEIGHTS = { 0.5688888888888889, 0.4786286704993665, 0.4786286704993665,
        0.2369268850561891, 0.2369268850561891 };

    public static final int NEWTON_STEPS = 8;

    public static final int NEAREST_SAMPLES = 32;

    public static final int NEAREST_REFINEMENTS = 40;

    public static final double JOINT_FRACTION = 1e-4;

    private static final int XYZ = PackedPoints.XYZ;

    /** {@code curveOffsets[k]} is the first segment of curve k; the last entry is the segment count. */
    public final int[] curveOffsets;

    /** Per segment, {@link #LINE}, {@link #RATIONAL_QUADRATIC} or {@link #CUBIC}. */
    public final byte[] kinds;

    /** Per segment, the middle control's weight for a rational quadratic, else 1. */
    public final double[] weights;

    /** {@code controlOffsets[s]} is the first control point (not coordinate) of segment s; the last entry is the total. */
    public final int[] controlOffsets;

    /** Every segment's control points, xyz each, segment by segment. */
    public final double[] controls;

    private CurveSegments(int[] curveOffsets, byte[] kinds, double[] weights, int[] controlOffsets,
            double[] controls) {
        this.curveOffsets = curveOffsets;
        this.kinds = kinds;
        this.weights = weights;
        this.controlOffsets = controlOffsets;
        this.controls = controls;
    }

    /**
     * Curves with no exact shape.
     *
     * @param curveCount how many curves
     * @return segments with none on any curve
     */
    public static CurveSegments none(int curveCount) {
        return new CurveSegments(new int[curveCount + 1], new byte[0], new double[0], new int[1], new double[0]);
    }

    /**
     * Packs collected segments.
     *
     * @param kinds     per segment its kind
     * @param weights   per segment its middle weight
     * @param controls  per segment its control points, xyz each
     * @param curveEnds per curve, the segment count after its last segment
     * @return the immutable set
     */
    public static CurveSegments pack(List<Integer> kinds, List<Double> weights, List<double[]> controls,
            List<Integer> curveEnds) {
        int segments = kinds.size();
        int[] curveOffsets = new int[curveEnds.size() + 1];
        for (int curve = 0; curve < curveEnds.size(); curve++) {
            curveOffsets[curve + 1] = curveEnds.get(curve);
        }
        byte[] packedKinds = new byte[segments];
        double[] packedWeights = new double[segments];
        int[] controlOffsets = new int[segments + 1];
        double[] packedControls = new double[controls.stream().mapToInt(array -> array.length).sum()];
        int written = 0;
        for (int segment = 0; segment < segments; segment++) {
            packedKinds[segment] = (byte) (int) kinds.get(segment);
            packedWeights[segment] = weights.get(segment);
            System.arraycopy(controls.get(segment), 0, packedControls, written, controls.get(segment).length);
            written += controls.get(segment).length;
            controlOffsets[segment + 1] = written / XYZ;
        }
        return new CurveSegments(curveOffsets, packedKinds, packedWeights, controlOffsets, packedControls);
    }

    /**
     * The segments of several sets laid end to end, curve after curve.
     *
     * @param parts the sets, in order
     * @return one set holding every curve of every part
     */
    public static CurveSegments merged(List<CurveSegments> parts) {
        CurveSegmentsBuilder builder = new CurveSegmentsBuilder();
        for (CurveSegments part : parts) {
            for (int curve = 0; curve < part.curveCount(); curve++) {
                builder.addCurve(part, curve);
                builder.skipCurve();
            }
        }
        return builder.build();
    }

    /**
     * How many curves these segments are for.
     *
     * @return the curve count
     */
    public int curveCount() {
        return curveOffsets.length - 1;
    }

    /**
     * Whether a curve has an exact shape.
     *
     * @param curve curve index
     * @return true when it has at least one segment
     */
    public boolean has(int curve) {
        return curveOffsets[curve + 1] > curveOffsets[curve];
    }

    /**
     * Whether any curve has an exact shape.
     *
     * @return true when there is a segment
     */
    public boolean any() {
        return kinds.length > 0;
    }

    /**
     * Whether every curve has an exact shape.
     *
     * @return true when no curve lacks one, and there is at least one curve
     */
    public boolean all() {
        for (int curve = 0; curve < curveCount(); curve++) {
            if (!has(curve)) {
                return false;
            }
        }
        return curveCount() > 0;
    }

    /**
     * A copy of one segment's control points.
     *
     * @param segment segment index
     * @return its control points, xyz each
     */
    public double[] controlsOf(int segment) {
        return Arrays.copyOfRange(controls, controlOffsets[segment] * XYZ, controlOffsets[segment + 1] * XYZ);
    }

    /**
     * The same shapes under an affine map: control points move, weights stay, which keeps a
     * rational quadratic exact (a circle under a non-uniform scale becomes the ellipse it should).
     *
     * @param matrix an affine transform
     * @return new segments of the same kinds
     */
    public CurveSegments transformed(Matrix4d matrix) {
        double[] moved = new double[controls.length];
        Vector3d point = new Vector3d();
        for (int control = 0; control < controls.length / XYZ; control++) {
            point.set(controls[control * XYZ], controls[control * XYZ + 1], controls[control * XYZ + 2]);
            matrix.transformPosition(point);
            moved[control * XYZ] = point.x;
            moved[control * XYZ + 1] = point.y;
            moved[control * XYZ + 2] = point.z;
        }
        return new CurveSegments(curveOffsets, kinds, weights, controlOffsets, moved);
    }

    /**
     * One segment's Bernstein basis, a rational quadratic's middle one times its weight, and the
     * basis' derivatives, so a point is {@code sum(basis * control) / sum(basis)} for every kind.
     *
     * @param segment    segment index
     * @param t          the parameter, 0 at its start to 1 at its end
     * @param basis      receives one value per control point
     * @param derivative receives one derivative per control point
     * @return the number of control points
     */
    public int basisAt(int segment, double t, double[] basis, double[] derivative) {
        double u = 1.0 - t;
        switch (kinds[segment]) {
            case LINE -> {
                basis[0] = u;
                basis[1] = t;
                derivative[0] = -1.0;
                derivative[1] = 1.0;
                return 2;
            }
            case RATIONAL_QUADRATIC -> {
                basis[0] = u * u;
                basis[1] = 2.0 * u * t * weights[segment];
                basis[2] = t * t;
                derivative[0] = -2.0 * u;
                derivative[1] = 2.0 * (u - t) * weights[segment];
                derivative[2] = 2.0 * t;
                return 3;
            }
            default -> {
                basis[0] = u * u * u;
                basis[1] = 3.0 * u * u * t;
                basis[2] = 3.0 * u * t * t;
                basis[3] = t * t * t;
                derivative[0] = -3.0 * u * u;
                derivative[1] = 3.0 * u * u - 6.0 * u * t;
                derivative[2] = 6.0 * u * t - 3.0 * t * t;
                derivative[3] = 3.0 * t * t;
                return MAX_CONTROLS;
            }
        }
    }

    /**
     * A point of one segment, and optionally its derivative with respect to the parameter.
     *
     * @param segment    segment index
     * @param t          the parameter, 0 at its start to 1 at its end
     * @param point      receives the point
     * @param derivative receives the derivative, not normalised; null to skip it
     */
    public void evaluate(int segment, double t, Vector3d point, Vector3d derivative) {
        double[] basis = new double[MAX_CONTROLS];
        double[] basisDerivative = new double[MAX_CONTROLS];
        int count = basisAt(segment, t, basis, basisDerivative);
        int base = controlOffsets[segment] * XYZ;
        double sum = 0.0;
        double sumDerivative = 0.0;
        for (int control = 0; control < count; control++) {
            sum += basis[control];
            sumDerivative += basisDerivative[control];
        }
        for (int axis = 0; axis < XYZ; axis++) {
            double numerator = 0.0;
            double numeratorDerivative = 0.0;
            for (int control = 0; control < count; control++) {
                numerator += basis[control] * controls[base + control * XYZ + axis];
                numeratorDerivative += basisDerivative[control] * controls[base + control * XYZ + axis];
            }
            point.setComponent(axis, numerator / sum);
            if (derivative != null) {
                derivative.setComponent(axis, (numeratorDerivative * sum - numerator * sumDerivative) / (sum * sum));
            }
        }
    }

    /**
     * The place on one segment nearest a point: coarse samples, then bisection on where the
     * segment's velocity turns from heading toward the point to heading away.
     *
     * @param segment segment index
     * @param station the point
     * @return the parameter in 0 to 1 of the nearest place
     */
    public double nearestParameter(int segment, Vector3d station) {
        Vector3d point = new Vector3d();
        Vector3d slope = new Vector3d();
        double best = Double.MAX_VALUE;
        double bestT = 0.0;
        for (int sample = 0; sample <= NEAREST_SAMPLES; sample++) {
            double t = sample / (double) NEAREST_SAMPLES;
            evaluate(segment, t, point, null);
            if (point.distanceSquared(station) < best) {
                best = point.distanceSquared(station);
                bestT = t;
            }
        }
        double low = Math.max(0.0, bestT - 1.0 / NEAREST_SAMPLES);
        double high = Math.min(1.0, bestT + 1.0 / NEAREST_SAMPLES);
        for (int step = 0; step < NEAREST_REFINEMENTS; step++) {
            double middle = 0.5 * (low + high);
            evaluate(segment, middle, point, slope);
            if (point.sub(station).dot(slope) > 0.0) {
                high = middle;
            } else {
                low = middle;
            }
        }
        return 0.5 * (low + high);
    }

    /**
     * Arc length of part of one segment by Gauss-Legendre quadrature over equal parameter
     * intervals.
     *
     * @param segment segment index
     * @param to      the parameter to measure up to, 0 to 1
     * @return the length from the segment's start to {@code to}
     */
    public double lengthTo(int segment, double to) {
        Vector3d point = new Vector3d();
        Vector3d slope = new Vector3d();
        double total = 0.0;
        double step = to / INTEGRATION_INTERVALS;
        for (int interval = 0; interval < INTEGRATION_INTERVALS; interval++) {
            for (int node = 0; node < GAUSS_NODES.length; node++) {
                evaluate(segment, (interval + 0.5 + 0.5 * GAUSS_NODES[node]) * step, point, slope);
                total += GAUSS_WEIGHTS[node] * 0.5 * step * slope.length();
            }
        }
        return total;
    }

    /**
     * Arc length of one curve's exact shape.
     *
     * @param curve curve index
     * @return the sum of its segments' lengths
     */
    public double curveLength(int curve) {
        double total = 0.0;
        for (int segment = curveOffsets[curve]; segment < curveOffsets[curve + 1]; segment++) {
            total += lengthTo(segment, 1.0);
        }
        return total;
    }

    /**
     * Where each of one curve's segments starts along it.
     *
     * @param curve curve index
     * @return the arc length from the curve's start to each segment's start, then to its end
     */
    public double[] segmentStarts(int curve) {
        int first = curveOffsets[curve];
        double[] starts = new double[curveOffsets[curve + 1] - first + 1];
        for (int segment = 0; segment + 1 < starts.length; segment++) {
            starts[segment + 1] = starts[segment] + lengthTo(first + segment, 1.0);
        }
        return starts;
    }

    /**
     * The parameter at which one segment has run a given arc length from its start, by Newton's
     * method on the segment's length.
     *
     * @param segment segment index
     * @param wanted  the arc length from the segment's start
     * @param whole   the segment's whole arc length
     * @return the parameter in 0 to 1, 0 for a segment of no length
     */
    public double parameterAtLength(int segment, double wanted, double whole) {
        Vector3d point = new Vector3d();
        Vector3d slope = new Vector3d();
        double t = whole > 0.0 ? wanted / whole : 0.0;
        for (int step = 0; step < NEWTON_STEPS && whole > 0.0; step++) {
            evaluate(segment, t, point, slope);
            if (slope.length() == 0.0) {
                break;
            }
            t = Math.min(1.0, Math.max(0.0, t - (lengthTo(segment, t) - wanted) / slope.length()));
        }
        return t;
    }

    /**
     * Points, or unit tangents, of one curve's exact shape at given arc lengths from its start.
     * A tangent at a joint takes the mean of both sides'.
     *
     * @param curve    curve index, with segments
     * @param lengths  arc lengths in non-decreasing order, clamped to the curve's length
     * @param tangents true to read tangents, false to read points
     * @param closed   with tangents, whether the last segment ends where the first starts
     * @return xyz per length
     */
    public double[] shapeAtLengths(int curve, double[] lengths, boolean tangents, boolean closed) {
        int first = curveOffsets[curve];
        int count = curveOffsets[curve + 1] - first;
        double[] segmentStart = segmentStarts(curve);
        double[] result = new double[lengths.length * XYZ];
        Vector3d point = new Vector3d();
        Vector3d slope = new Vector3d();
        Vector3d other = new Vector3d();
        int segment = 0;
        for (int index = 0; index < lengths.length; index++) {
            double target = Math.min(Math.max(lengths[index], 0.0), segmentStart[count]);
            while (segment < count - 1 && segmentStart[segment + 1] < target) {
                segment++;
            }
            double whole = segmentStart[segment + 1] - segmentStart[segment];
            double wanted = target - segmentStart[segment];
            double t = parameterAtLength(first + segment, wanted, whole);
            evaluate(first + segment, t, point, tangents ? slope : null);
            if (tangents) {
                slope.normalize();
                boolean atEnd = target == segmentStart[segment + 1] && (segment < count - 1 || closed);
                boolean atStart = target == 0.0 && segment == 0 && closed;
                if (atEnd || atStart) {
                    evaluate(first + (atEnd ? (segment + 1) % count : count - 1), atEnd ? 0.0 : 1.0, point, other);
                    slope.add(other.normalize());
                    if (slope.lengthSquared() > 0.0) {
                        slope.normalize();
                    }
                }
                point.set(slope);
            }
            result[index * XYZ] = point.x;
            result[index * XYZ + 1] = point.y;
            result[index * XYZ + 2] = point.z;
        }
        return result;
    }

    /**
     * The unit tangent of a curve's shape at each of its sampled points, taken at the nearest
     * place on the shape; at a joint between segments, the mean of both sides.
     *
     * @param curve  curve index, with segments
     * @param points every point of the geometry
     * @param first  index of the curve's first point
     * @param count  how many points the curve has
     * @param closed whether the last segment ends where the first starts
     * @return xyz per point, each of length 1 unless the shape stands still there
     */
    public double[] tangentsAtPoints(int curve, PackedPoints points, int first, int count, boolean closed) {
        int firstSegment = curveOffsets[curve];
        int lastSegment = curveOffsets[curve + 1] - 1;
        double[] tangents = new double[count * XYZ];
        Vector3d station = new Vector3d();
        Vector3d nearest = new Vector3d();
        Vector3d here = new Vector3d();
        Vector3d other = new Vector3d();
        int segment = firstSegment;
        for (int index = 0; index < count; index++) {
            station.set(points.get(first + index, 0), points.get(first + index, 1), points.get(first + index, 2));
            double t = nearestParameter(segment, station);
            evaluate(segment, t, nearest, null);
            double distance = nearest.distance(station);
            while (segment < lastSegment) {
                double nextT = nearestParameter(segment + 1, station);
                evaluate(segment + 1, nextT, nearest, null);
                if (nearest.distance(station) > distance) {
                    break;
                }
                distance = nearest.distance(station);
                segment++;
                t = nextT;
            }
            evaluate(segment, t, nearest, here);
            here.normalize();
            int base = controlOffsets[segment] * XYZ;
            int end = controlOffsets[segment + 1] * XYZ - XYZ;
            double joint = JOINT_FRACTION * new Vector3d(controls[end] - controls[base],
                    controls[end + 1] - controls[base + 1], controls[end + 2] - controls[base + 2]).length();
            boolean atStart = distance <= joint && t < 0.5 && (segment > firstSegment || closed);
            boolean atEnd = distance <= joint && t >= 0.5 && segment < lastSegment;
            if (atStart || atEnd) {
                int neighbour = atEnd ? segment + 1 : segment > firstSegment ? segment - 1 : lastSegment;
                evaluate(neighbour, atEnd ? 0.0 : 1.0, nearest, other);
                here.add(other.normalize());
            }
            if (here.lengthSquared() > 0.0) {
                here.normalize();
            }
            tangents[index * XYZ] = here.x;
            tangents[index * XYZ + 1] = here.y;
            tangents[index * XYZ + 2] = here.z;
        }
        return tangents;
    }

    /**
     * Whether a curve's end points are where its segments say, within a small fraction of the
     * shape's size; a shape left behind by moved points fails this.
     *
     * @param curve  curve index
     * @param points every point of the geometry
     * @param first  index of the curve's first point
     * @param count  how many points the curve has
     * @param closed whether the curve's last point joins back to its first
     * @return true when there is no shape, no points, or both ends agree
     */
    public boolean endsAt(int curve, PackedPoints points, int first, int count, boolean closed) {
        if (!has(curve) || count == 0) {
            return true;
        }
        int firstControl = controlOffsets[curveOffsets[curve]] * XYZ;
        int lastControl = controlOffsets[curveOffsets[curve + 1]] * XYZ - XYZ;
        Vector3d low = new Vector3d(Double.MAX_VALUE);
        Vector3d high = new Vector3d(-Double.MAX_VALUE);
        Vector3d control = new Vector3d();
        for (int at = firstControl; at <= lastControl; at += XYZ) {
            control.set(controls[at], controls[at + 1], controls[at + 2]);
            low.min(control);
            high.max(control);
        }
        double slack = Math.max(high.distance(low), Double.MIN_NORMAL) / ENDPOINT_FRACTION_DENOMINATOR;
        Vector3f start = new Vector3f((float) controls[firstControl], (float) controls[firstControl + 1],
                (float) controls[firstControl + 2]);
        Vector3f end = new Vector3f((float) controls[lastControl], (float) controls[lastControl + 1],
                (float) controls[lastControl + 2]);
        return Math.sqrt(points.distanceSquared(first, start)) <= slack
                && Math.sqrt(points.distanceSquared(closed ? first : first + count - 1, end)) <= slack;
    }
}
