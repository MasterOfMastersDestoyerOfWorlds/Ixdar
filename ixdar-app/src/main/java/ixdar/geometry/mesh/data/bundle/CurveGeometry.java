package ixdar.geometry.mesh.data.bundle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

import org.joml.Matrix4d;
import org.joml.Matrix4f;

import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;

/**
 * The one curve type: packed xyz polylines with a closed flag, optional float attributes per curve
 * and per point, and optionally each curve's exact shape ({@link #segments}: lines, rational
 * quadratic and cubic Beziers as packed control points with kind and weight arrays). A closed
 * curve stores each point once.
 */
public final class CurveGeometry {

    public static final String SLOT = "_curve";

    public static final float MIN_SEGMENT_LENGTH = 1e-20f;

    public static final float MIN_RESAMPLED_SEGMENT_LENGTH = 1e-10f;

    public static final double RESAMPLE_SPACING_TOLERANCE = 1e-6;

    public static final int XYZ = 3;

    public static final int XY = 2;

    public static final String POSITIONS = "positions";

    public static final String SEGMENTS = "segments";

    /** Every point of every curve, curve by curve. */
    public final PackedPoints positions;

    /** {@code curveOffsets[k]} is the first point index of curve k; the last entry is the point count. */
    public final int[] curveOffsets;

    /** Per curve, whether its last point joins back to its first. */
    public final boolean[] closed;

    /** Per-point attributes by name, one value per point. */
    public final Map<String, float[]> pointAttributes;

    /** Per-curve attributes by name, one value per curve. */
    public final Map<String, float[]> curveAttributes;

    /**
     * Each curve's exact shape, which the points sample; none on a curve means the points are all
     * there is. Whatever makes new points without new segments leaves them out, and the
     * constructor refuses segments whose ends miss the points.
     */
    public final CurveSegments segments;

    /**
     * Curves without an exact shape: hold the points and arrays directly (no defensive copy); the
     * attribute maps are copied, not their arrays.
     *
     * @param positions       every point of every curve
     * @param curveOffsets    curve start offsets; at least 2 entries (one curve)
     * @param closed          one flag per curve
     * @param pointAttributes per-point attributes, each one value per point
     * @param curveAttributes per-curve attributes, each one value per curve
     * @throws IllegalArgumentException if an argument is null or has the wrong length
     */
    public CurveGeometry(PackedPoints positions, int[] curveOffsets, boolean[] closed,
            Map<String, float[]> pointAttributes, Map<String, float[]> curveAttributes) {
        this(positions, curveOffsets, closed, pointAttributes, curveAttributes, null);
    }

    /**
     * Curves with their exact shapes: as the five-argument constructor, plus segments that the
     * points are samples of.
     *
     * @param positions       every point of every curve
     * @param curveOffsets    curve start offsets; at least 2 entries (one curve)
     * @param closed          one flag per curve
     * @param pointAttributes per-point attributes, each one value per point
     * @param curveAttributes per-curve attributes, each one value per curve
     * @param segments        one entry per curve, empty for a curve with no exact shape; null for none at all
     * @throws IllegalArgumentException if an argument is null or has the wrong length, or a curve's
     *                                  segments do not start and end where its points do
     */
    public CurveGeometry(PackedPoints positions, int[] curveOffsets, boolean[] closed,
            Map<String, float[]> pointAttributes, Map<String, float[]> curveAttributes, CurveSegments segments) {
        if (positions == null) {
            throw new IllegalArgumentException(POSITIONS);
        }
        if (curveOffsets == null || curveOffsets.length < 2) {
            throw new IllegalArgumentException("curveOffsets");
        }
        if (closed == null || closed.length != curveOffsets.length - 1) {
            throw new IllegalArgumentException("closed");
        }
        for (float[] values : pointAttributes.values()) {
            if (values.length != positions.size()) {
                throw new IllegalArgumentException("pointAttributes");
            }
        }
        for (float[] values : curveAttributes.values()) {
            if (values.length != closed.length) {
                throw new IllegalArgumentException("curveAttributes");
            }
        }
        if (segments != null && segments.curveCount() != closed.length) {
            throw new IllegalArgumentException(SEGMENTS);
        }
        for (int curve = 0; segments != null && curve < closed.length; curve++) {
            if (!segments.endsAt(curve, positions, curveOffsets[curve], curveOffsets[curve + 1] - curveOffsets[curve],
                    closed[curve])) {
                throw new IllegalArgumentException("segments of curve " + curve + " no longer meet its points");
            }
        }
        this.positions = positions;
        this.curveOffsets = curveOffsets;
        this.closed = closed;
        this.pointAttributes = Collections.unmodifiableMap(new TreeMap<>(pointAttributes));
        this.curveAttributes = Collections.unmodifiableMap(new TreeMap<>(curveAttributes));
        this.segments = segments == null ? CurveSegments.none(closed.length) : segments;
    }

    /**
     * Open curves without attributes over the points (no defensive copy).
     *
     * @param positions    every point of every curve
     * @param curveOffsets curve start offsets; at least 2 entries (one curve)
     * @throws IllegalArgumentException if an argument is null or has the wrong shape
     */
    public CurveGeometry(PackedPoints positions, int[] curveOffsets) {
        this(positions, curveOffsets, new boolean[Math.max(0, curveOffsets == null ? 0 : curveOffsets.length - 1)],
                Map.of(), Map.of());
    }

    /**
     * A single-curve geometry over {@code positions} (no defensive copy).
     *
     * @param positions the polyline's points, a closed one's first point not repeated
     * @param closed    whether the last point joins back to the first
     * @return geometry with one curve covering all points
     */
    public static CurveGeometry singlePolyline(PackedPoints positions, boolean closed) {
        return new CurveGeometry(positions, new int[] { 0, positions.size() }, new boolean[] { closed }, Map.of(),
                Map.of());
    }

    /**
     * A single-curve geometry over {@code positions} that samples an exact shape.
     *
     * @param positions the polyline's points, a closed one's first point not repeated
     * @param closed    whether the last point joins back to the first
     * @param shape     the curve's segments, as one curve
     * @return geometry with one curve covering all points
     * @throws IllegalArgumentException if the shape's ends miss the points
     */
    public static CurveGeometry singlePolyline(PackedPoints positions, boolean closed, CurveSegments shape) {
        return new CurveGeometry(positions, new int[] { 0, positions.size() }, new boolean[] { closed }, Map.of(),
                Map.of(), shape);
    }

    /**
     * A single curve in the z = 0 plane, such as a picture outline in pixel units.
     *
     * @param xy     packed x then y, a closed curve's first point not repeated
     * @param closed whether the last point joins back to the first
     * @return geometry with one curve covering all points
     */
    public static CurveGeometry planar(float[] xy, boolean closed) {
        PackedPoints points = new PackedPoints(xy.length / XY);
        for (int point = 0; point < points.size(); point++) {
            points.set(point, xy[point * XY], xy[point * XY + 1], 0f);
        }
        return new CurveGeometry(points, new int[] { 0, points.size() }, new boolean[] { closed }, Map.of(),
                Map.of());
    }

    /**
     * A single closed curve in the z = 0 plane from a loop drawn with its first point repeated last,
     * the form SVG polylines and picture outlines are written in.
     *
     * @param drawnXy packed x then y, its last point a copy of its first
     * @return geometry with one closed curve, the repeat dropped
     */
    public static CurveGeometry planarLoop(float[] drawnXy) {
        return planar(Arrays.copyOf(drawnXy, Math.max(0, drawnXy.length - XY)), true);
    }

    /**
     * Several curves joined into one geometry.
     *
     * @param curves the points of each curve, a closed one's first point not repeated
     * @param closed whether each curve's last point joins back to its first
     * @return the geometry holding the curves in order, without attributes
     */
    public static CurveGeometry of(List<PackedPoints> curves, boolean[] closed) {
        int[] offsets = new int[curves.size() + 1];
        for (int curve = 0; curve < curves.size(); curve++) {
            offsets[curve + 1] = offsets[curve] + curves.get(curve).size();
        }
        PackedPoints points = new PackedPoints(offsets[curves.size()]);
        for (int curve = 0; curve < curves.size(); curve++) {
            for (int point = 0; point < curves.get(curve).size(); point++) {
                points.set(offsets[curve] + point, curves.get(curve).get(point, 0), curves.get(curve).get(point, 1),
                        curves.get(curve).get(point, 2));
            }
        }
        return new CurveGeometry(points, offsets, closed, Map.of(), Map.of());
    }

    /**
     * The curves a bundle carries.
     *
     * @param bundle a geometry bundle, or null
     * @return its curve slot, or null when it has none
     */
    public static CurveGeometry of(GeometryBundle bundle) {
        return bundle != null && bundle.slots().get(SLOT) instanceof CurveGeometry curves ? curves : null;
    }

    /**
     * Number of polylines packed in this geometry.
     *
     * @return {@code curveOffsets.length - 1}
     */
    public int curveCount() {
        return curveOffsets.length - 1;
    }

    /**
     * Total number of 3D points across all curves.
     *
     * @return {@code positions.size()}
     */
    public int pointCount() {
        return positions.size();
    }

    /**
     * Index of a curve's first point among all points.
     *
     * @param curve curve index
     * @return the point index into {@link #positions}
     */
    public int firstPoint(int curve) {
        return curveOffsets[curve];
    }

    /**
     * How many points one curve has.
     *
     * @param curve curve index
     * @return its point count, a closed curve's first point counted once
     */
    public int pointCount(int curve) {
        return curveOffsets[curve + 1] - curveOffsets[curve];
    }

    /**
     * Twice the vector area of one curve taken as a closed loop (Newell's method): it points along the side the curve winds
     * counter-clockwise round, by the right-hand rule, and its length is twice the enclosed area.
     *
     * @param curve curve index
     * @return the vector, zero for a curve that encloses nothing
     */
    public double[] windingVector(int curve) {
        double[] winding = new double[3];
        int first = firstPoint(curve);
        int count = pointCount(curve);
        for (int point = 0; point < count; point++) {
            int next = first + (point + 1) % count;
            double fromX = positions.get(first + point, 0);
            double fromY = positions.get(first + point, 1);
            double fromZ = positions.get(first + point, 2);
            double toX = positions.get(next, 0);
            double toY = positions.get(next, 1);
            double toZ = positions.get(next, 2);
            winding[0] += (fromY - toY) * (fromZ + toZ);
            winding[1] += (fromZ - toZ) * (fromX + toX);
            winding[2] += (fromX - toX) * (fromY + toY);
        }
        return winding;
    }

    /**
     * How far all the curves, each taken as a closed loop, wind counter-clockwise round one direction: the sum over the curves
     * of {@link #windingVector} along it, so outlines count for it and holes against it.
     *
     * @param direction the direction to measure along
     * @return the signed sum, twice the net area seen along the direction when it is a unit vector
     */
    public double windingAlong(double[] direction) {
        double along = 0;
        for (int curve = 0; curve < curveCount(); curve++) {
            double[] winding = windingVector(curve);
            along += winding[0] * direction[0] + winding[1] * direction[1] + winding[2] * direction[2];
        }
        return along;
    }

    /**
     * A copy of one curve's points.
     *
     * @param curve curve index
     * @return {@code pointCount(curve)} new points
     */
    public PackedPoints curvePositions(int curve) {
        return positions.slice(curveOffsets[curve], pointCount(curve)).copy();
    }

    /**
     * One curve's points as drawn: a closed curve's first point written again last, the form GL
     * line strips and SVG polylines take.
     *
     * @param curve curve index
     * @return new points
     */
    public PackedPoints drawnPositions(int curve) {
        PackedPoints drawn = curvePositions(curve);
        if (closed[curve] && drawn.size() > 0) {
            drawn.append(drawn.at(0));
        }
        return drawn;
    }

    /**
     * One picture-plane curve's x and y as drawn, a closed curve's first point written again last.
     *
     * @param curve curve index
     * @return packed x then y; z is dropped
     */
    public float[] drawnPlanar(int curve) {
        PackedPoints drawn = drawnPositions(curve);
        float[] xy = new float[drawn.size() * XY];
        for (int point = 0; point < drawn.size(); point++) {
            xy[point * XY] = drawn.get(point, 0);
            xy[point * XY + 1] = drawn.get(point, 1);
        }
        return xy;
    }

    /**
     * The same curves, flags and attributes over moved points, without exact shapes: nothing says
     * the shape moved with the points.
     *
     * @param movedPositions as many points as this geometry has
     * @return a new geometry sharing this one's offsets, flags and attribute arrays
     * @throws IllegalArgumentException if the point count differs
     */
    public CurveGeometry withPositions(PackedPoints movedPositions) {
        if (movedPositions.size() != positions.size()) {
            throw new IllegalArgumentException(POSITIONS);
        }
        return new CurveGeometry(movedPositions, curveOffsets, closed, pointAttributes, curveAttributes);
    }

    /**
     * The same curves under an affine transform, points and exact shapes moved together.
     *
     * @param matrix an affine transform
     * @return a new geometry whose points are the transformed points and whose segments the transformed segments
     */
    public CurveGeometry transformed(Matrix4f matrix) {
        PackedPoints moved = positions.copy();
        moved.transformPositions(matrix);
        return new CurveGeometry(moved, curveOffsets, closed, pointAttributes, curveAttributes,
                segments.any() ? segments.transformed(new Matrix4d(matrix)) : null);
    }

    /**
     * Whether resampling can read the exact shape: every curve has one, and there are no
     * per-point attributes that only the points can interpolate.
     *
     * @return true when {@link #sampledOnShape} would use the segments
     */
    public boolean samplesOnShape() {
        return segments.all() && pointAttributes.isEmpty();
    }

    /**
     * Each curve's unit tangent at its points, from its exact shape.
     *
     * @param curve curve index
     * @return xyz per point of the curve, or null when it has no exact shape
     */
    public double[] shapeTangents(int curve) {
        return segments.has(curve)
                ? segments.tangentsAtPoints(curve, positions, firstPoint(curve), pointCount(curve), closed[curve])
                : null;
    }

    /**
     * New points on the exact shapes at given arc lengths from each curve's start; the points are
     * only samples, so the result has no segments. Needs {@link #samplesOnShape}.
     *
     * @param arcLengths per curve, the lengths to place a point at, in non-decreasing order
     * @return a new geometry with the same curve count and closed flags
     */
    public CurveGeometry sampledOnShape(double[][] arcLengths) {
        PackedPoints placed = new PackedPoints();
        int[] offsets = new int[arcLengths.length + 1];
        for (int curve = 0; curve < arcLengths.length; curve++) {
            double[] xyz = segments.shapeAtLengths(curve, arcLengths[curve], false, false);
            for (int point = 0; point < arcLengths[curve].length; point++) {
                placed.append((float) xyz[point * XYZ], (float) xyz[point * XYZ + 1], (float) xyz[point * XYZ + 2]);
            }
            offsets[curve + 1] = placed.size();
        }
        return new CurveGeometry(placed, offsets, closed.clone(), Map.of(), curveAttributes);
    }

    /**
     * The arc lengths that put {@code samples} points evenly along each curve's exact shape, ends
     * included on an open curve and the first point not repeated on a closed one.
     *
     * @param samples points per curve
     * @return per curve, the lengths for {@link #sampledOnShape}
     */
    public double[][] evenArcLengths(int samples) {
        double[][] lengths = new double[curveCount()][samples];
        for (int curve = 0; curve < lengths.length; curve++) {
            double total = segments.curveLength(curve);
            double step = closed[curve] ? total / samples : total / Math.max(1, samples - 1);
            for (int sample = 0; sample < samples; sample++) {
                lengths[curve][sample] = step * sample;
            }
        }
        return lengths;
    }

    /**
     * The arc lengths that put points {@code spacing} apart along each curve's exact shape, as
     * {@link #resampledBySpacing} does along the polyline: an open curve keeps both ends, a closed
     * one takes the nearest whole number of equal gaps.
     *
     * @param spacing arc length between points, positive
     * @return per curve, the lengths for {@link #sampledOnShape}
     */
    public double[][] spacedArcLengths(double spacing) {
        double[][] lengths = new double[curveCount()][];
        for (int curve = 0; curve < lengths.length; curve++) {
            double total = segments.curveLength(curve);
            double whole = Math.floor(total / spacing + RESAMPLE_SPACING_TOLERANCE);
            boolean remainder = total - whole * spacing > RESAMPLE_SPACING_TOLERANCE * spacing;
            int samples = closed[curve] ? Math.max(1, (int) Math.round(total / spacing))
                    : (int) whole + 1 + (remainder ? 1 : 0);
            lengths[curve] = new double[samples];
            for (int sample = 0; sample < samples; sample++) {
                boolean end = !closed[curve] && sample == samples - 1 && samples > 1 && remainder;
                lengths[curve][sample] = end ? total : closed[curve] ? total * sample / samples : sample * spacing;
            }
        }
        return lengths;
    }

    /**
     * The arc lengths that split each exact segment into {@code ceil(length / spacing)} equal
     * pieces, every segment joint kept, as {@link #subdivided} does along the polyline.
     *
     * @param spacing longest piece a segment is split into
     * @return per curve, the lengths for {@link #sampledOnShape}
     */
    public double[][] subdividedArcLengths(double spacing) {
        double[][] lengths = new double[curveCount()][];
        for (int curve = 0; curve < lengths.length; curve++) {
            List<Double> stations = new ArrayList<>();
            double start = 0.0;
            for (int segment = segments.curveOffsets[curve]; segment < segments.curveOffsets[curve + 1]; segment++) {
                double length = segments.lengthTo(segment, 1.0);
                int pieces = length < MIN_SEGMENT_LENGTH ? 0 : Math.max(1, (int) Math.ceil(length / spacing));
                for (int piece = 0; piece < pieces; piece++) {
                    stations.add(start + length * piece / pieces);
                }
                start += length;
            }
            if (!closed[curve]) {
                stations.add(start);
            }
            lengths[curve] = stations.stream().mapToDouble(Double::doubleValue).toArray();
        }
        return lengths;
    }

    /**
     * Every curve resampled to {@code samples} points evenly spaced by arc length, per-point
     * attributes interpolated with the positions and per-curve ones kept.
     *
     * @param samples points per curve; a curve without points stays empty
     * @return a new geometry with the same curve count and closed flags
     */
    public CurveGeometry resampled(int samples) {
        return resampled(samples, null);
    }

    /**
     * Sample open curves up to individual fractions of their original arc length.
     * @param samples output points per curve, or zero with ends to retain each count
     * @param ends retained fraction per curve, ignored for loops, or null for full lengths
     * @return resampled curves with interpolated point attributes
     */
    public CurveGeometry resampled(int samples, float[] ends) {
        int curves = curveCount();
        int[] offsets = new int[curves + 1];
        for (int curve = 0; curve < curves; curve++) {
            offsets[curve + 1] = offsets[curve] + (pointCount(curve) == 0 || samples == 0 && ends != null ? pointCount(curve) : samples);
        }
        int[][] segmentOf = new int[curves][];
        float[][] alongOf = new float[curves][];
        for (int curve = 0; curve < curves; curve++) {
            int points = pointCount(curve);
            int count = offsets[curve + 1] - offsets[curve];
            int[] segment = new int[count];
            float[] along = new float[segment.length];
            segmentOf[curve] = segment;
            alongOf[curve] = along;
            if (points == 0) {
                continue;
            }
            int segments = closed[curve] ? points : points - 1;
            float[] lengthBefore = new float[segments + 1];
            for (int span = 0; span < segments; span++) {
                int from = firstPoint(curve) + span;
                int to = firstPoint(curve) + (span + 1) % points;
                lengthBefore[span + 1] = lengthBefore[span]
                        + (float) Math.sqrt(positions.distanceSquared(to, positions.at(from)));
            }
            float fraction = ends == null || closed[curve] ? 1f : Math.clamp(ends[curve], 0f, 1f);
            float total = lengthBefore[segments] * fraction;
            int span = 0;
            for (int sample = 0; sample < count; sample++) {
                boolean end = !closed[curve] && fraction == 1f && sample == count - 1 && count > 1;
                if (segments == 0 || sample == 0 || end) {
                    segment[sample] = end ? points - 1 : 0;
                    along[sample] = 0f;
                    continue;
                }
                float target = closed[curve] ? total * sample / count : total * sample / (count - 1);
                while (span < segments - 1 && lengthBefore[span + 1] < target) {
                    span++;
                }
                float spanLength = lengthBefore[span + 1] - lengthBefore[span];
                segment[sample] = span;
                along[sample] = spanLength < MIN_RESAMPLED_SEGMENT_LENGTH ? 0f
                        : (target - lengthBefore[span]) / spanLength;
            }
        }
        return atSamples(offsets, segmentOf, alongOf);
    }

    /**
     * Every curve resampled to points one {@code spacing} apart along it, dropping input points
     * between samples. An open curve keeps both ends (points at 0, spacing, 2 spacing, then its
     * last, the final gap the remainder); a closed one takes the whole number of points nearest
     * length over spacing, evenly.
     *
     * @param spacing arc length between consecutive points, positive
     * @return a new geometry with the same curve count and closed flags, attributes interpolated
     */
    public CurveGeometry resampledBySpacing(float spacing) {
        int curves = curveCount();
        float[][] fraction = new float[curves][];
        int[] offsets = new int[curves + 1];
        int[][] startSegment = new int[curves][];
        for (int curve = 0; curve < curves; curve++) {
            int spans = closed[curve] ? pointCount(curve) : pointCount(curve) - 1;
            int points = pointCount(curve);
            double[] arcAt = new double[Math.max(spans, 0) + 1];
            for (int span = 0; span < spans; span++) {
                arcAt[span + 1] = arcAt[span] + positions.at(firstPoint(curve) + span)
                        .distance(positions.at(firstPoint(curve) + (span + 1) % points));
            }
            double length = arcAt[Math.max(spans, 0)];
            int samples = points;
            if (points >= 2 && length >= MIN_SEGMENT_LENGTH) {
                double whole = Math.floor(length / spacing + RESAMPLE_SPACING_TOLERANCE);
                boolean remainder = length - whole * spacing > RESAMPLE_SPACING_TOLERANCE * spacing;
                samples = closed[curve] ? Math.max(1, (int) Math.round(length / spacing))
                        : (int) whole + 1 + (remainder ? 1 : 0);
            }
            startSegment[curve] = new int[samples];
            fraction[curve] = new float[samples];
            int span = 0;
            for (int sample = 0; sample < samples; sample++) {
                boolean lastOfOpen = !closed[curve] && sample == samples - 1 && samples > 1;
                if (points < 2 || length < MIN_SEGMENT_LENGTH) {
                    startSegment[curve][sample] = Math.min(sample, Math.max(points - 1, 0));
                    continue;
                }
                double target = closed[curve] ? length * sample / samples : sample * (double) spacing;
                if (lastOfOpen) {
                    startSegment[curve][sample] = points - 1;
                    continue;
                }
                while (span < spans - 1 && arcAt[span + 1] < target) {
                    span++;
                }
                double spanLength = arcAt[span + 1] - arcAt[span];
                startSegment[curve][sample] = span;
                fraction[curve][sample] = spanLength < MIN_RESAMPLED_SEGMENT_LENGTH ? 0f
                        : (float) Math.min((target - arcAt[span]) / spanLength, 1.0);
            }
            offsets[curve + 1] = offsets[curve] + samples;
        }
        return atSamples(offsets, startSegment, fraction);
    }

    /**
     * These curves with their points replaced by samples of the polylines: sample {@code s} of a
     * curve lies {@code along[curve][s]} of the way from point {@code segment[curve][s]} to the
     * next, attributes interpolated alike and per-curve ones kept.
     *
     * @param offsets first sample of each curve, then the total
     * @param segment per curve and sample, the curve-local point it starts from
     * @param along   per curve and sample, the fraction toward the next point
     * @return a new geometry with the same curve count and closed flags
     */
    private CurveGeometry atSamples(int[] offsets, int[][] segment, float[][] along) {
        int curves = curveCount();
        PackedPoints placed = new PackedPoints(offsets[curves]);
        Map<String, float[]> placedAttributes = new TreeMap<>();
        for (String name : pointAttributes.keySet()) {
            placedAttributes.put(name, new float[offsets[curves]]);
        }
        for (int curve = 0; curve < curves; curve++) {
            int count = offsets[curve + 1] - offsets[curve];
            if (pointCount(curve) == 0 || count == 0) {
                continue;
            }
            placed.slice(offsets[curve], count)
                    .copyFrom(interpolatedPoints(firstPoint(curve), pointCount(curve), segment[curve], along[curve]));
            for (Map.Entry<String, float[]> attribute : pointAttributes.entrySet()) {
                System.arraycopy(interpolated(attribute.getValue(), firstPoint(curve), pointCount(curve),
                        segment[curve], along[curve]), 0, placedAttributes.get(attribute.getKey()), offsets[curve],
                        count);
            }
        }
        return new CurveGeometry(placed, offsets, closed.clone(), placedAttributes, curveAttributes);
    }

    /**
     * Every segment split into {@code ceil(length / spacing)} equal pieces, every input point kept;
     * a segment shorter than {@link #MIN_SEGMENT_LENGTH} adds nothing. Attributes follow as in
     * {@link #resampled}; a curve with fewer than two points is dropped to no points.
     *
     * @param spacing longest piece a segment is split into
     * @return a new geometry with the same curve count and closed flags
     */
    public CurveGeometry subdivided(float spacing) {
        int curves = curveCount();
        int[] offsets = new int[curves + 1];
        int[][] steps = new int[curves][];
        for (int curve = 0; curve < curves; curve++) {
            int points = pointCount(curve);
            int placedCount = 0;
            if (points >= 2) {
                int segments = closed[curve] ? points : points - 1;
                steps[curve] = new int[segments];
                for (int segment = 0; segment < segments; segment++) {
                    int start = firstPoint(curve) + segment;
                    int end = firstPoint(curve) + (segment + 1) % points;
                    float length = positions.at(start).distance(positions.at(end));
                    steps[curve][segment] = length < MIN_SEGMENT_LENGTH ? 0
                            : Math.max(1, (int) Math.ceil(length / spacing));
                    placedCount += steps[curve][segment];
                }
                placedCount += closed[curve] ? 0 : 1;
            }
            offsets[curve + 1] = offsets[curve] + placedCount;
        }
        int[][] segmentOf = new int[curves][];
        float[][] alongOf = new float[curves][];
        for (int curve = 0; curve < curves; curve++) {
            int placedCount = offsets[curve + 1] - offsets[curve];
            segmentOf[curve] = new int[placedCount];
            alongOf[curve] = new float[placedCount];
            if (steps[curve] == null || placedCount == 0) {
                continue;
            }
            int written = 1;
            for (int span = 0; span < steps[curve].length; span++) {
                for (int piece = 1; piece <= steps[curve][span] && written < placedCount; piece++) {
                    segmentOf[curve][written] = span;
                    alongOf[curve][written++] = piece / (float) steps[curve][span];
                }
            }
        }
        return atSamples(offsets, segmentOf, alongOf);
    }

    /**
     * Every curve simplified by Douglas-Peucker (Cartographica 1973), its ends kept: the point
     * farthest from the chord between kept ends is kept while beyond the tolerance, recursively. A
     * closed curve is simplified as its drawn loop. Kept points keep their attribute values.
     *
     * @param tolerance largest distance a dropped point may lie from the kept polyline
     * @return a new geometry with the same curve count and closed flags
     */
    public CurveGeometry simplified(float tolerance) {
        int curves = curveCount();
        boolean[] kept = new boolean[pointCount()];
        int[] offsets = new int[curves + 1];
        for (int curve = 0; curve < curves; curve++) {
            int points = pointCount(curve);
            PackedPoints loop = drawnPositions(curve);
            int loopPoints = loop.size();
            boolean[] keep = new boolean[loopPoints];
            if (loopPoints < 3) {
                Arrays.fill(keep, true);
            } else {
                keep[0] = true;
                keep[loopPoints - 1] = true;
                int[] ranges = new int[2 * loopPoints];
                int pending = 0;
                ranges[pending++] = 0;
                ranges[pending++] = loopPoints - 1;
                while (pending > 0) {
                    int last = ranges[--pending];
                    int first = ranges[--pending];
                    double farthest = 0;
                    int farthestPoint = -1;
                    for (int point = first + 1; point < last; point++) {
                        double squared = TriangleGeometry.segmentDistanceSquared(loop, first, last, loop.at(point),
                                Double.POSITIVE_INFINITY);
                        if (squared > farthest) {
                            farthest = squared;
                            farthestPoint = point;
                        }
                    }
                    if (farthestPoint >= 0 && farthest > (double) tolerance * tolerance) {
                        keep[farthestPoint] = true;
                        ranges[pending++] = first;
                        ranges[pending++] = farthestPoint;
                        ranges[pending++] = farthestPoint;
                        ranges[pending++] = last;
                    }
                }
            }
            int keptCount = 0;
            for (int point = 0; point < points; point++) {
                kept[firstPoint(curve) + point] = keep[point];
                keptCount += keep[point] ? 1 : 0;
            }
            offsets[curve + 1] = offsets[curve] + keptCount;
        }
        int[] keptPoints = IntStream.range(0, kept.length).filter(point -> kept[point]).toArray();
        Map<String, float[]> keptAttributes = new TreeMap<>();
        for (Map.Entry<String, float[]> attribute : pointAttributes.entrySet()) {
            float[] keptValues = new float[keptPoints.length];
            for (int point = 0; point < keptPoints.length; point++) {
                keptValues[point] = attribute.getValue()[keptPoints[point]];
            }
            keptAttributes.put(attribute.getKey(), keptValues);
        }
        return new CurveGeometry(positions.gather(keptPoints), offsets, closed.clone(), keptAttributes,
                curveAttributes);
    }

    /**
     * One curve's points read at sample placements: a copy of the point where {@code along} is 0,
     * else linear toward the next point, the last wrapping to the first.
     *
     * @param first   index of the curve's first point in {@link #positions}
     * @param points  how many points the curve has
     * @param segment per sample, the curve-local index of the point it starts from
     * @param along   per sample, the fraction toward the next point
     * @return {@code segment.length} new points
     */
    private PackedPoints interpolatedPoints(int first, int points, int[] segment, float[] along) {
        PackedPoints result = new PackedPoints(segment.length);
        for (int sample = 0; sample < segment.length; sample++) {
            int from = first + segment[sample];
            int to = first + (segment[sample] + 1) % points;
            float fraction = along[sample];
            result.set(sample, fraction == 0f ? positions.at(from) : positions.at(from).lerp(positions.at(to), fraction));
        }
        return result;
    }

    /**
     * Values carried on one curve's points, one per point, read at sample placements as
     * {@link #interpolatedPoints} reads the points.
     *
     * @param values  the carried values, one per point
     * @param first   index of the curve's first point in {@code values}
     * @param points  how many points the curve has
     * @param segment per sample, the curve-local index of the point it starts from
     * @param along   per sample, the fraction toward the next point
     * @return {@code segment.length} values
     */
    private static float[] interpolated(float[] values, int first, int points, int[] segment, float[] along) {
        float[] result = new float[segment.length];
        for (int sample = 0; sample < segment.length; sample++) {
            int from = first + segment[sample];
            if (along[sample] == 0f) {
                result[sample] = values[from];
                continue;
            }
            int to = first + (segment[sample] + 1) % points;
            result[sample] = values[from] + along[sample] * (values[to] - values[from]);
        }
        return result;
    }
}
