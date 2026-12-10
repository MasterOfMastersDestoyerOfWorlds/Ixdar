package ixdar.nodegraph.nodes.curve;

import java.util.Arrays;
import java.util.List;

import org.joml.Vector3d;

import ixdar.nodegraph.api.InputPort;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.CurveArc;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.CurveSegments;
import ixdar.geometry.mesh.data.bundle.CurveSegmentsBuilder;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Appends curve B's first polyline to curve A's, carrying both inputs' attributes; the join's
 * corner and a closed outline's start can be rounded with tangent circular arcs.
 */
@MeshNodeAnnotation(id = "join_curves", category = NodeCategory.CURVE_OPERATIONS)
public class JoinCurvesNode implements MeshNode {
    public static final float DEDUP_DISTANCE_SQUARED = 1e-10f;
    public static final int DEFAULT_RESOLUTION = 8;
    public static final float MAX_RESOLUTION = 256f;
    public static final float MAX_RADIUS = 1000f;
    public static final double FIT_SLACK = 1e-6;

    public static final InputPort CURVE_A = new InputPort("curve_a", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort CURVE_B = new InputPort("curve_b", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort DEDUPLICATE = new InputPort("deduplicate", PortType.BOOLEAN, true);
    public static final InputPort RADIUS = new InputPort("radius", PortType.FLOAT, 0f, 0f, MAX_RADIUS);
    public static final InputPort RESOLUTION = new InputPort("resolution", PortType.INT, DEFAULT_RESOLUTION, 1f,
            MAX_RESOLUTION);
    public static final InputPort CLOSE = new InputPort("close", PortType.BOOLEAN, false);
    public static final InputPort CLOSE_RADIUS = new InputPort("close_radius", PortType.FLOAT, 0f, 0f, MAX_RADIUS);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Appends one curve to another (concatenate, chain, add a segment to an outline), optionally rounding the"
                + " corner where they meet with an exact circular arc tangent to both sides (a fillet, a rounded"
                + " corner), and optionally closing the outline, rounding the corner where it meets its start.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                CURVE_A.name, "First curve polyline.",
                CURVE_B.name, "Second curve polyline, appended after a's end.",
                DEDUPLICATE.name, "If true (default), drop b's start vertex when it coincides with a's end, keeping the join clean.",
                RADIUS.name, "Rounds the corner where b starts at a's end with a circular arc of this radius, tangent to"
                        + " a's last side and b's first; 0 (default) leaves it sharp. Needs b to start where a ends.",
                RESOLUTION.name, "Chords along each rounding arc; every point is exactly on the circle.",
                CLOSE.name, "Close the joined curve into an outline, the last point joining the first (a last point"
                        + " repeating the first is dropped).",
                CLOSE_RADIUS.name, "With close, rounds the corner at the outline's first point, where it closes, like"
                        + " radius does at the join; 0 (default) leaves it sharp.",
                GEOMETRY.name, "Combined curve. A rounding that needs more of a side than the side has, after any"
                        + " rounding already on it, is refused."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVE_A, CURVE_B, DEDUPLICATE, RADIUS, RESOLUTION, CLOSE, CLOSE_RADIUS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle gbA = ctx.getInput(CURVE_A.name, GeometryBundle.class);
        GeometryBundle gbB = ctx.getInput(CURVE_B.name, GeometryBundle.class);

        CurveGeometry cgA = extractCurve(gbA);
        CurveGeometry cgB = extractCurve(gbB);

        if (cgA == null && cgB == null) {
            ctx.setOutput(GEOMETRY.name,GeometryBundle.empty());
            return;
        }
        if (cgA == null) {
            ctx.setOutput(GEOMETRY.name,GeometryBundle.empty().withSlot(CurveGeometry.SLOT, cgB));
            return;
        }
        if (cgB == null) {
            ctx.setOutput(GEOMETRY.name,GeometryBundle.empty().withSlot(CurveGeometry.SLOT, cgA));
            return;
        }

        boolean dedup = true;
        Object dedupObj = FieldBroadcast.getInputOrDefault(ctx, DEDUPLICATE.name, DEDUPLICATE.defaultValue);
        if (dedupObj instanceof Boolean b) dedup = b;

        PackedPoints posA = cgA.positions;
        int offA0 = cgA.firstPoint(0);
        int nA = cgA.pointCount(0);

        PackedPoints posB = cgB.positions;
        int offB0 = cgB.firstPoint(0);
        int nB = cgB.pointCount(0);

        int skipB = dedup && nA > 0 && nB > 0 && posA.at(offA0 + nA - 1)
                .distanceSquared(posB.at(offB0)) < DEDUP_DISTANCE_SQUARED ? 1 : 0;

        int totalPoints = nA + nB - skipB;
        PackedPoints combined = PackedPoints.concat(posA.slice(offA0, nA), posB.slice(offB0 + skipB, nB - skipB));

        Map<String, float[]> pointAttributes = new TreeMap<>();
        Map<String, float[]> curveAttributes = new TreeMap<>();
        Set<String> pointNames = new TreeSet<>(cgA.pointAttributes.keySet());
        pointNames.addAll(cgB.pointAttributes.keySet());
        for (String name : pointNames) {
            float[] values = new float[totalPoints];
            if (cgA.pointAttributes.containsKey(name)) {
                System.arraycopy(cgA.pointAttributes.get(name), offA0, values, 0, nA);
            }
            if (cgB.pointAttributes.containsKey(name)) {
                System.arraycopy(cgB.pointAttributes.get(name), offB0 + skipB, values, nA, nB - skipB);
            }
            pointAttributes.put(name, values);
        }
        Set<String> curveNames = new TreeSet<>(cgA.curveAttributes.keySet());
        curveNames.addAll(cgB.curveAttributes.keySet());
        for (String name : curveNames) {
            float[] source = cgA.curveAttributes.getOrDefault(name, cgB.curveAttributes.get(name));
            curveAttributes.put(name, new float[] { source[0] });
        }

        double radius = FieldBroadcast.numberInput(ctx, RADIUS).doubleValue();
        if (radius > 0.0 && skipB == 0) {
            throw new IllegalArgumentException("join_curves: radius rounds the corner where b starts at a's end, but"
                    + " b does not start there (or deduplicate is off)");
        }
        boolean close = Boolean.TRUE.equals(FieldBroadcast.getInputOrDefault(ctx, CLOSE.name, CLOSE.defaultValue));
        if (close && totalPoints > 1
                && combined.at(0).distanceSquared(combined.at(totalPoints - 1)) < DEDUP_DISTANCE_SQUARED) {
            int kept = --totalPoints;
            combined = combined.slice(0, kept);
            pointAttributes.replaceAll((name, values) -> Arrays.copyOf(values, kept));
        }
        int chords = Math.max(1, Math.min((int) MAX_RESOLUTION, FieldBroadcast.numberInput(ctx, RESOLUTION).intValue()));
        double closeRadius = close ? FieldBroadcast.numberInput(ctx, CLOSE_RADIUS).doubleValue() : 0.0;

        CurveSegmentsBuilder shape = null;
        if (cgA.segments.has(0) && cgB.segments.has(0) && !cgA.closed[0] && !cgB.closed[0]) {
            shape = new CurveSegmentsBuilder();
            shape.addCurve(cgA.segments, 0);
            if (skipB == 0 && posA.at(offA0 + nA - 1).distanceSquared(posB.at(offB0)) >= DEDUP_DISTANCE_SQUARED) {
                shape.line(vector(posA, offA0 + nA - 1), vector(posB, offB0));
            }
            shape.addCurve(cgB.segments, 0);
            shape.endCurve(close);
        }
        int joinedSegments = cgA.segments.curveOffsets[1] - cgA.segments.curveOffsets[0];

        int[] corners = { nA - 1, 0 };
        double[] radii = { radius, closeRadius };
        PackedPoints points = combined;
        for (int k = 0; k < corners.length; k++) {
            if (radii[k] <= 0.0) {
                continue;
            }
            int corner = corners[k];
            int count = points.size();
            int before = close ? (corner + count - 1) % count : corner - 1;
            int after = close ? (corner + 1) % count : corner + 1;
            if (count < 3 || before < 0 || after >= count) {
                throw new IllegalArgumentException("join_curves: the corner at point " + corner + " of " + count
                        + " has no side on one hand to round into");
            }
            Vector3d previous = vector(points, before);
            Vector3d at = vector(points, corner);
            Vector3d next = vector(points, after);
            CurveArc arc = CurveArc.fillet(previous, at, next, radii[k]);
            if (arc == null) {
                continue;
            }
            double room = Math.min(previous.distance(at), next.distance(at));
            if (arc.tangentLength > room + FIT_SLACK) {
                throw new IllegalArgumentException("join_curves: rounding a corner to radius " + radii[k] + " needs "
                        + arc.tangentLength + " of each side beside it, but one has only " + room);
            }
            PackedPoints arcPoints = arc.sample(chords);
            if (shape != null) {
                int beforeSegment = k == 0 ? joinedSegments - 1 : shape.segmentCount() - 1;
                int afterSegment = k == 0 ? joinedSegments : 0;
                if (shape.kind(beforeSegment) == CurveSegments.LINE && shape.kind(afterSegment) == CurveSegments.LINE) {
                    shape.round(beforeSegment, afterSegment, arc, arc.pointAt(0.0, new Vector3d()),
                            arc.pointAt(arc.sweep, new Vector3d()));
                } else {
                    shape = null;
                }
            }
            PackedPoints rounded = new PackedPoints();
            for (int index = 0; index < count; index++) {
                PackedPoints source = index == corner ? arcPoints : points;
                for (int point = index == corner ? 0 : index; point <= (index == corner ? chords : index); point++) {
                    rounded.append(source.get(point, 0), source.get(point, 1), source.get(point, 2));
                }
            }
            int added = rounded.size() - points.size();
            pointAttributes.replaceAll((name, values) -> {
                float[] grown = new float[values.length + added];
                System.arraycopy(values, 0, grown, 0, corner + 1);
                Arrays.fill(grown, corner + 1, corner + 1 + added, values[corner]);
                System.arraycopy(values, corner + 1, grown, corner + 1 + added, values.length - corner - 1);
                return grown;
            });
            points = rounded;
        }

        CurveGeometry joined = new CurveGeometry(points, new int[] { 0, points.size() }, new boolean[] { close },
                pointAttributes, curveAttributes, shape == null ? null : shape.build());
        ctx.setOutput(GEOMETRY.name,GeometryBundle.empty().withSlot(CurveGeometry.SLOT, joined));
    }

    private static Vector3d vector(PackedPoints points, int index) {
        return new Vector3d(points.get(index, 0), points.get(index, 1), points.get(index, 2));
    }

    private static CurveGeometry extractCurve(GeometryBundle gb) {
        if (gb == null) return null;
        Object raw = gb.slots().get(CurveGeometry.SLOT);
        if (raw instanceof CurveGeometry cg && cg.pointCount() >= 1) {
            return cg;
        }
        return null;
    }
}
