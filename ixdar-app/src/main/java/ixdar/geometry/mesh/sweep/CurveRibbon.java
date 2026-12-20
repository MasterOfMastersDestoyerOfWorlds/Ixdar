package ixdar.geometry.mesh.sweep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import org.joml.Vector3d;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.CurveSegments;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * A curve with its moving frame: where a point lies at a given arc length, side and outward
 * distance. The frame is {@link CurveFrames} carried between stations, the sample points or on an
 * exact shape arcs whose chords are as true as the sampled ones.
 */
public final class CurveRibbon {

    public static final int FLOAT_ULPS = 4;

    public static final int MAX_PIECES = 4096;

    /** Whether the last station joins back to the first; a closed curve's first station is not repeated. */
    public final boolean closed;

    /** Arc length of the whole curve, closing span included. */
    public final double length;

    /** Arc length of each station from the curve's start, ascending, the first 0; an open curve's last is its length. */
    public final double[] lengths;

    private final Vector3f[] points;

    private final CurveSegments shape;

    private final int curve;

    private final CurveFrames frames;

    /**
     * Builds the stations and frame of one curve.
     *
     * @param curves    the geometry holding the curve
     * @param curve     which curve
     * @param startSide the side direction at the curve's start (its component along the curve is
     *                  dropped), or null for the one {@code curve_to_mesh} would start from
     * @throws IllegalArgumentException when the curve has fewer than two points, no length or no direction
     */
    public CurveRibbon(CurveGeometry curves, int curve, Vector3f startSide) {
        int count = curves.pointCount(curve);
        if (count < 2) {
            throw new IllegalArgumentException("the curve has fewer than two points");
        }
        this.curve = curve;
        this.closed = curves.closed[curve] && count > 2;
        this.shape = curves.segments.has(curve) ? curves.segments : null;
        Vector3f[] samples = new Vector3f[count];
        for (int point = 0; point < count; point++) {
            samples[point] = curves.positions.at(curves.firstPoint(curve) + point);
        }
        double[] tangents;
        if (shape == null) {
            points = samples;
            lengths = new double[count];
            double along = 0.0;
            for (int point = 0; point < count; point++) {
                lengths[point] = along;
                if (point + 1 < count || closed) {
                    along += samples[point].distance(samples[(point + 1) % count]);
                }
            }
            length = along;
            tangents = null;
        } else {
            int first = shape.curveOffsets[curve];
            int segments = shape.curveOffsets[curve + 1] - first;
            double[] segmentStart = shape.segmentStarts(curve);
            length = segmentStart[segments];
            double[] tolerance = new double[segments];
            double widest = 0.0;
            double scale = 0.0;
            for (double control : shape.controls) {
                scale = Math.max(scale, Math.abs(control));
            }
            Vector3d middle = new Vector3d();
            Vector3d onShape = new Vector3d();
            for (int chord = 0; chord < (closed ? count : count - 1); chord++) {
                Vector3f from = samples[chord];
                Vector3f to = samples[(chord + 1) % count];
                middle.set(from.x, from.y, from.z).add(to.x, to.y, to.z).mul(0.5);
                double nearest = Double.MAX_VALUE;
                int nearestSegment = 0;
                for (int segment = 0; segment < segments; segment++) {
                    shape.evaluate(first + segment, shape.nearestParameter(first + segment, middle), onShape, null);
                    if (onShape.distance(middle) < nearest) {
                        nearest = onShape.distance(middle);
                        nearestSegment = segment;
                    }
                }
                tolerance[nearestSegment] = Math.max(tolerance[nearestSegment], nearest);
                widest = Math.max(widest, nearest);
            }
            List<Double> stations = new ArrayList<>();
            Vector3d low = new Vector3d();
            Vector3d high = new Vector3d();
            for (int segment = 0; segment < segments; segment++) {
                double whole = segmentStart[segment + 1] - segmentStart[segment];
                double allowed = Math.max(FLOAT_ULPS * Math.ulp((float) scale),
                        tolerance[segment] > 0.0 ? tolerance[segment] : widest);
                int pieces = 1;
                while (shape.kinds[first + segment] != CurveSegments.LINE && pieces < MAX_PIECES) {
                    double worst = 0.0;
                    for (int piece = 0; piece < pieces; piece++) {
                        double before = whole * piece / pieces;
                        double after = whole * (piece + 1) / pieces;
                        shape.evaluate(first + segment, shape.parameterAtLength(first + segment, before, whole), low,
                                null);
                        shape.evaluate(first + segment, shape.parameterAtLength(first + segment, after, whole), high,
                                null);
                        shape.evaluate(first + segment,
                                shape.parameterAtLength(first + segment, 0.5 * (before + after), whole), onShape,
                                null);
                        worst = Math.max(worst, low.add(high).mul(0.5).distance(onShape));
                    }
                    if (worst <= allowed) {
                        break;
                    }
                    pieces *= 2;
                }
                for (int piece = 0; piece < pieces; piece++) {
                    stations.add(segmentStart[segment] + whole * piece / pieces);
                }
            }
            if (!closed) {
                stations.add(length);
            }
            lengths = stations.stream().mapToDouble(Double::doubleValue).toArray();
            points = CurveFrames.vectors(shape.shapeAtLengths(curve, lengths, false, false));
            tangents = shape.shapeAtLengths(curve, lengths, true, closed);
        }
        if (!(length > 0.0)) {
            throw new IllegalArgumentException("the curve has no length");
        }
        frames = new CurveFrames(points, tangents, closed);
        if (frames.startDirection() == null) {
            throw new IllegalArgumentException("the curve has no direction at its start");
        }
        frames.transport(startSide);
        if (closed) {
            Vector3f tangent = frames.tangents[0];
            Vector3f carried = new Vector3f(frames.sides[frames.sides.length - 1]);
            carried.fma(-carried.dot(tangent), tangent);
            if (carried.lengthSquared() >= CurveFrames.DEGENERATE_TRANSPORT_LENGTH_SQ) {
                carried.normalize();
                Vector3f first = frames.sides[0];
                double drift = Math.atan2(tangent.dot(new Vector3f(first).cross(carried)), first.dot(carried));
                for (int station = 0; station < frames.sides.length; station++) {
                    double turn = -drift * lengths[station] / length;
                    Vector3f side = frames.sides[station];
                    Vector3f outward = frames.outwards[station];
                    Vector3f turnedSide = new Vector3f(side).mul((float) Math.cos(turn))
                            .fma((float) Math.sin(turn), outward);
                    outward.mul((float) Math.cos(turn)).fma(-(float) Math.sin(turn), side);
                    side.set(turnedSide);
                }
            }
        }
    }

    /**
     * Where each of a list of ribbon coordinates lies in space. A closed curve repeats every
     * length, so arc lengths equal modulo its length land on the same point; an open one carries
     * on straight along its end tangents past either end.
     *
     * @param arcs   arc length of each point along the curve from its start
     * @param sides  how far each point stands to the side of the curve, along the frame's side direction
     * @param depths how far each point stands outward, along the frame's outward direction
     * @param placed receives one point per coordinate, at least as many as {@code arcs}
     */
    public void place(double[] arcs, float[] sides, float[] depths, PackedPoints placed) {
        place(arcs, sides, depths, placed, null, null);
    }

    /**
     * Place the same coordinates and optionally export the transported frame at each point.
     *
     * @param arcs distances along the curve
     * @param sides lateral displacements
     * @param depths outward displacements
     * @param placed output positions
     * @param directions optional unit tangent output in input order
     * @param normals optional transported normal output in input order
     */
    public void place(double[] arcs, float[] sides, float[] depths, PackedPoints placed, PackedPoints directions, PackedPoints normals) {
        int count = arcs.length;
        double[] along = new double[count];
        double[] beyond = new double[count];
        for (int index = 0; index < count; index++) {
            if (closed) {
                along[index] = arcs[index] - length * Math.floor(arcs[index] / length);
                along[index] = along[index] >= length ? 0.0 : along[index];
            } else {
                along[index] = Math.min(Math.max(arcs[index], 0.0), length);
                beyond[index] = arcs[index] - along[index];
            }
        }
        int[] order = IntStream.range(0, count).boxed().sorted(Comparator.comparingDouble(index -> along[index]))
                .mapToInt(Integer::intValue).toArray();
        double[] sorted = new double[count];
        for (int rank = 0; rank < count; rank++) {
            sorted[rank] = along[order[rank]];
        }
        Vector3f[] exactPoints = shape == null ? null
                : CurveFrames.vectors(shape.shapeAtLengths(curve, sorted, false, false));
        Vector3f[] exactTangents = shape == null ? null
                : CurveFrames.vectors(shape.shapeAtLengths(curve, sorted, true, closed));
        int last = lengths.length - 1;
        Vector3f point = new Vector3f();
        Vector3f tangent = new Vector3f();
        Vector3f side = new Vector3f();
        Vector3f outward = new Vector3f();
        for (int rank = 0; rank < count; rank++) {
            int index = order[rank];
            int before = Arrays.binarySearch(lengths, sorted[rank]);
            before = Math.min(before < 0 ? -before - 2 : before, last);
            int after = before < last ? before + 1 : closed ? 0 : before;
            double upper = before < last ? lengths[after] : closed ? length : lengths[before];
            float fraction = upper > lengths[before] ? (float) ((sorted[rank] - lengths[before]) / (upper - lengths[before]))
                    : 0f;
            if (exactPoints == null) {
                point.set(points[before]).lerp(points[after], fraction);
                tangent.set(frames.tangents[before]).lerp(frames.tangents[after], fraction).normalize();
            } else {
                point.set(exactPoints[rank]);
                tangent.set(exactTangents[rank]);
            }
            side.set(frames.sides[before]).lerp(frames.sides[after], fraction);
            CurveFrames.orthonormalize(tangent, side, outward);
            if (directions != null) {
                directions.set(index, tangent);
            }
            if (normals != null) {
                normals.set(index, side);
            }
            placed.set(index,
                    point.x + (float) beyond[index] * tangent.x + sides[index] * side.x + depths[index] * outward.x,
                    point.y + (float) beyond[index] * tangent.y + sides[index] * side.y + depths[index] * outward.y,
                    point.z + (float) beyond[index] * tangent.z + sides[index] * side.z + depths[index] * outward.z);
        }
    }
}
