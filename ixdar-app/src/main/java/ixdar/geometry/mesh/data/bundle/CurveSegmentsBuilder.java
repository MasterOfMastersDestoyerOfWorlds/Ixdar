package ixdar.geometry.mesh.data.bundle;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3d;

/**
 * Collects the exact segments of one or more curves, in order, for {@link CurveSegments}. Segments
 * are added one curve at a time; {@link #endCurve} closes a curve's run, and a closed curve whose
 * last segment stops short of its first gets a line back.
 */
public final class CurveSegmentsBuilder {

    public static final double CLOSING_GAP_RATIO = 1e-9;

    private final List<Integer> kinds = new ArrayList<>();

    private final List<Double> weights = new ArrayList<>();

    private final List<double[]> controls = new ArrayList<>();

    private final List<Integer> curveEnds = new ArrayList<>();

    /**
     * Number of segments collected, across all curves, ended or not.
     *
     * @return the count
     */
    public int segmentCount() {
        return kinds.size();
    }

    /**
     * The kind of a collected segment.
     *
     * @param segment index among the collected segments
     * @return {@link CurveSegments#LINE}, {@link CurveSegments#RATIONAL_QUADRATIC} or
     *         {@link CurveSegments#CUBIC}
     */
    public int kind(int segment) {
        return kinds.get(segment);
    }

    /**
     * A copy of a collected segment's control points.
     *
     * @param segment index among the collected segments
     * @return its control points, xyz each
     */
    public double[] controlsOf(int segment) {
        return controls.get(segment).clone();
    }

    /**
     * Adds a straight segment.
     *
     * @param from its start
     * @param to   its end
     */
    public void line(Vector3d from, Vector3d to) {
        add(CurveSegments.LINE, 1.0, new double[] { from.x, from.y, from.z, to.x, to.y, to.z });
    }

    /**
     * Adds a rational quadratic Bezier segment, end weights 1: a circular arc of sweep theta has
     * its tangents meeting at {@code control} and weight {@code cos(theta / 2)}.
     *
     * @param from    its start
     * @param control the control point
     * @param to      its end
     * @param weight  the control point's weight, positive
     */
    public void quadratic(Vector3d from, Vector3d control, Vector3d to, double weight) {
        add(CurveSegments.RATIONAL_QUADRATIC, weight,
                new double[] { from.x, from.y, from.z, control.x, control.y, control.z, to.x, to.y, to.z });
    }

    /**
     * Adds a cubic Bezier segment.
     *
     * @param from    its start
     * @param control1 the first handle
     * @param control2 the second handle
     * @param to      its end
     */
    public void cubic(Vector3d from, Vector3d control1, Vector3d control2, Vector3d to) {
        add(CurveSegments.CUBIC, 1.0, new double[] { from.x, from.y, from.z, control1.x, control1.y, control1.z,
            control2.x, control2.y, control2.z, to.x, to.y, to.z });
    }

    /**
     * Adds one segment as {@link CurveSegments} stores it.
     *
     * @param kind     the segment kind
     * @param weight   the middle weight of a rational quadratic, else 1
     * @param segmentControls the control points, xyz each
     */
    public void add(int kind, double weight, double[] segmentControls) {
        kinds.add(kind);
        weights.add(weight);
        controls.add(segmentControls);
    }

    /**
     * Adds every segment of one curve of an existing set.
     *
     * @param source the segments to copy from
     * @param curve  which of its curves
     */
    public void addCurve(CurveSegments source, int curve) {
        for (int segment = source.curveOffsets[curve]; segment < source.curveOffsets[curve + 1]; segment++) {
            add(source.kinds[segment], source.weights[segment], source.controlsOf(segment));
        }
    }

    /**
     * Moves the end of a collected straight segment.
     *
     * @param segment index among the collected segments, a line
     * @param end     its new end
     */
    public void setLineEnd(int segment, Vector3d end) {
        double[] line = controls.get(segment);
        line[3] = end.x;
        line[4] = end.y;
        line[5] = end.z;
    }

    /**
     * Moves the start of a collected straight segment.
     *
     * @param segment index among the collected segments, a line
     * @param start   its new start
     */
    public void setLineStart(int segment, Vector3d start) {
        double[] line = controls.get(segment);
        line[0] = start.x;
        line[1] = start.y;
        line[2] = start.z;
    }

    /**
     * Rounds the joint between two collected straight segments: each is cut back to where the arc
     * touches it, and the arc's pieces go between them.
     *
     * @param before index of the segment ending at the joint, a line
     * @param after  index of the segment starting at the joint, a line; below {@code before} when
     *               the joint wraps round the only curve collected, which then starts with the arc
     * @param arc    the arc from the end of {@code before} to the start of {@code after}
     * @param start  the arc's first point
     * @param end    the arc's last point
     */
    public void round(int before, int after, CurveArc arc, Vector3d start, Vector3d end) {
        setLineEnd(before, start);
        setLineStart(after, end);
        CurveSegmentsBuilder pieces = new CurveSegmentsBuilder();
        arc.appendTo(pieces);
        int insertAt = after > before ? after : 0;
        for (int piece = 0; piece < pieces.segmentCount(); piece++) {
            kinds.add(insertAt + piece, pieces.kinds.get(piece));
            weights.add(insertAt + piece, pieces.weights.get(piece));
            controls.add(insertAt + piece, pieces.controls.get(piece));
        }
        curveEnds.replaceAll(curveEnd -> curveEnd >= insertAt ? curveEnd + pieces.segmentCount() : curveEnd);
    }

    /**
     * Ends the current curve; its segments are those added since the previous end.
     *
     * @param closed whether the curve's last point joins back to its first, in which case a line
     *               is added when the last segment does not end where the first starts
     */
    public void endCurve(boolean closed) {
        int first = curveEnds.isEmpty() ? 0 : curveEnds.get(curveEnds.size() - 1);
        if (closed && kinds.size() > first) {
            double[] start = controls.get(first);
            double[] last = controls.get(kinds.size() - 1);
            int end = last.length - 3;
            double gap = Math.abs(last[end] - start[0]) + Math.abs(last[end + 1] - start[1])
                    + Math.abs(last[end + 2] - start[2]);
            double size = 1.0 + Math.abs(start[0]) + Math.abs(start[1]) + Math.abs(start[2]);
            if (gap > CLOSING_GAP_RATIO * size) {
                line(new Vector3d(last[end], last[end + 1], last[end + 2]), new Vector3d(start[0], start[1], start[2]));
            }
        }
        curveEnds.add(kinds.size());
    }

    /**
     * Ends a curve that has no exact shape, so its run is empty.
     */
    public void skipCurve() {
        curveEnds.add(kinds.size());
    }

    /**
     * Packs everything collected into one immutable set.
     *
     * @return the segments of every ended curve
     */
    public CurveSegments build() {
        return CurveSegments.pack(kinds, weights, controls, curveEnds);
    }
}
