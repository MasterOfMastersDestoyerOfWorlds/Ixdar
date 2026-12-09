package ixdar.geometry.curve;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3d;

import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * A centripetal Catmull-Rom spline through ordered points, held as one cubic Bezier span per pair
 * of consecutive points. Knot gaps are the square root of the chord length (Yuksel, Schaefer and
 * Keyser, 2011), so a span never overshoots; the handles come from the formulas, no code copied.
 */
public final class CatmullRomSpline {

    public static final int POINTS_PER_BEZIER = 4;

    private static final double CENTRIPETAL_POWER = 0.5;

    private static final double HANDLE_FRACTION = 1.0 / 3.0;

    private final Vector3d[] through;

    private final boolean closed;

    /**
     * Builds the spline through the points, dropping each point that repeats the one before it
     * (and, when closed, the first point written again last), since a zero chord has no tangent.
     *
     * @param points the points to pass through, in order
     * @param closed whether the last point joins back to the first
     */
    public CatmullRomSpline(PackedPoints points, boolean closed) {
        List<Vector3d> distinct = new ArrayList<>();
        for (int index = 0; index < points.size(); index++) {
            Vector3d point = new Vector3d(points.get(index, 0), points.get(index, 1), points.get(index, 2));
            if (distinct.isEmpty() || !distinct.get(distinct.size() - 1).equals(point)) {
                distinct.add(point);
            }
        }
        while (closed && distinct.size() > 1 && distinct.get(0).equals(distinct.get(distinct.size() - 1))) {
            distinct.remove(distinct.size() - 1);
        }
        this.through = distinct.toArray(new Vector3d[0]);
        this.closed = closed && through.length > 1;
    }

    /**
     * The distinct points the spline passes through.
     *
     * @return the count after coincident points were dropped
     */
    public int pointCount() {
        return through.length;
    }

    /**
     * Number of Bezier spans: one per consecutive pair, plus the closing span when closed.
     *
     * @return zero for fewer than two points
     */
    public int spanCount() {
        if (through.length < 2) {
            return 0;
        }
        return closed ? through.length : through.length - 1;
    }

    /**
     * One span as a cubic Bezier.
     *
     * @param span index in {@code [0, spanCount())}
     * @return start point, first handle, second handle and end point
     */
    public Vector3d[] bezier(int span) {
        Vector3d before = at(span - 1);
        Vector3d from = at(span);
        Vector3d to = at(span + 1);
        Vector3d after = at(span + 2);
        double knotBefore = -Math.pow(before.distance(from), CENTRIPETAL_POWER);
        double knotTo = Math.pow(from.distance(to), CENTRIPETAL_POWER);
        double knotAfter = knotTo + Math.pow(to.distance(after), CENTRIPETAL_POWER);
        Vector3d tangentFrom = from.sub(before, new Vector3d()).div(-knotBefore)
                .sub(to.sub(before, new Vector3d()).div(knotTo - knotBefore))
                .add(to.sub(from, new Vector3d()).div(knotTo)).mul(knotTo);
        Vector3d tangentTo = to.sub(from, new Vector3d()).div(knotTo)
                .sub(after.sub(from, new Vector3d()).div(knotAfter))
                .add(after.sub(to, new Vector3d()).div(knotAfter - knotTo)).mul(knotTo);
        return new Vector3d[] {new Vector3d(from), from.fma(HANDLE_FRACTION, tangentFrom, new Vector3d()),
                to.fma(-HANDLE_FRACTION, tangentTo, new Vector3d()), new Vector3d(to)};
    }

    /**
     * Samples the spline: every input point exactly, and {@code samplesPerSpan - 1} points between
     * each pair. A closed spline does not repeat its first point.
     *
     * @param samplesPerSpan polyline segments per span, at least 1
     * @return the sampled points; the lone point for one input point, none for none
     */
    public PackedPoints sample(int samplesPerSpan) {
        PackedPoints sampled = new PackedPoints();
        if (spanCount() == 0 && through.length == 1) {
            sampled.append((float) through[0].x, (float) through[0].y, (float) through[0].z);
        }
        for (int span = 0; span < spanCount(); span++) {
            Vector3d[] control = bezier(span);
            for (int step = 0; step < samplesPerSpan; step++) {
                double parameter = (double) step / samplesPerSpan;
                double rest = 1 - parameter;
                Vector3d point = new Vector3d(control[0]).mul(rest * rest * rest)
                        .fma(3 * rest * rest * parameter, control[1])
                        .fma(3 * rest * parameter * parameter, control[2])
                        .fma(parameter * parameter * parameter, control[3]);
                sampled.append((float) point.x, (float) point.y, (float) point.z);
            }
        }
        if (spanCount() > 0 && !closed) {
            Vector3d last = through[through.length - 1];
            sampled.append((float) last.x, (float) last.y, (float) last.z);
        }
        return sampled;
    }

    private Vector3d at(int index) {
        int count = through.length;
        if (closed) {
            return through[Math.floorMod(index, count)];
        }
        if (index < 0) {
            return through[0].mul(2, new Vector3d()).sub(through[1]);
        }
        if (index >= count) {
            return through[count - 1].mul(2, new Vector3d()).sub(through[count - 2]);
        }
        return through[index];
    }
}
