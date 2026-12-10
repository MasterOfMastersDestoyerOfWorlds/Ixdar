package ixdar.nodegraph.nodes.picture;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.sculpt.StrokeSketch;
import ixdar.graphics.cameras.Camera3D;

/**
 * One 3D curve from the same stroke traced in two cells of a multiview template: the first stroke
 * gives the two coordinates its cell sees, the second the one it cannot, read at the same place
 * along the axis both cells share.
 */
public final class ViewTracePairing {

    public static final String MATCH_PATH = "path";

    public static final String MATCH_VALUE = "value";

    public static final int PAIR_SIZE = 2;

    private ViewTracePairing() {
    }

    /**
     * Each {@code data-pair} name's two strokes as one open world curve, in the order the names
     * first appear; the match is by travel along the shared axis ({@link #MATCH_PATH}) or by its
     * value ({@link #MATCH_VALUE}).
     *
     * @param sketch the template read by svg_to_curves
     * @param match  {@link #MATCH_PATH} or {@link #MATCH_VALUE}
     * @param reader the reading node's name, for the refusals
     * @throws IllegalArgumentException when a name does not mark exactly two open polylines in two
     *                                  different cells, the cells share no axis, a stroke never moves
     *                                  along it or (by value) turns back, or the match is unknown
     * @return the curves with the {@code view} attribute naming each one's first cell, or null when
     *         no stroke carries a pair name
     */
    public static CurveGeometry combine(StrokeSketch sketch, String match, String reader) {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        for (String shape : sketch.shapes) {
            Matcher pair = StrokeSketch.PAIR_ATTRIBUTE.matcher(shape);
            if (pair.find()) {
                groups.computeIfAbsent(pair.group(1).trim(), name -> new ArrayList<>()).add(shape);
            }
        }
        if (groups.isEmpty()) {
            return null;
        }
        boolean byPath = MATCH_PATH.equals(match);
        if (!byPath && !MATCH_VALUE.equals(match)) {
            throw new IllegalArgumentException(reader + " match must be " + MATCH_PATH + " or " + MATCH_VALUE + ": "
                    + match);
        }
        List<PackedPoints> curves = new ArrayList<>();
        float[] views = new float[groups.size()];
        Vector3f origin = new Vector3f();
        Vector3f moved = new Vector3f();
        for (Map.Entry<String, List<String>> group : groups.entrySet()) {
            String label = reader + ": data-pair \"" + group.getKey() + "\"";
            List<String> members = group.getValue();
            if (members.size() != PAIR_SIZE) {
                throw new IllegalArgumentException(label + " marks " + members.size() + " strokes; a pair is the "
                        + "same curve in exactly two cells");
            }
            for (String shape : members) {
                if (shape.startsWith("<" + StrokeSketch.POLYGON)) {
                    throw new IllegalArgumentException(label + " has a polygon; pairs are open polylines");
                }
            }
            CellStroke first = new CellStroke(sketch, members.get(0));
            CellStroke second = new CellStroke(sketch, members.get(1));
            if (first.cell == second.cell) {
                throw new IllegalArgumentException(label + " has both strokes in cell " + first.cell
                        + "; draw the partner in another view");
            }
            Camera3D partner = second.camera;
            Vector3f normal = new Vector3f(first.camera.position).sub(first.camera.orbitTarget).normalize();
            Vector3f[] axes = new Vector3f[PAIR_SIZE];
            sketch.cellPlanePoint(partner, sketch.cellWidth / 2f, sketch.cellHeight / 2f, origin);
            for (int axis = 0; axis < PAIR_SIZE; axis++) {
                sketch.cellPlanePoint(partner, sketch.cellWidth / 2f + (axis == 0 ? 1 : 0),
                        sketch.cellHeight / 2f - axis, moved);
                axes[axis] = new Vector3f(moved).sub(origin).normalize();
            }
            int sharedAxis = Math.abs(axes[0].dot(normal)) <= Math.abs(axes[1].dot(normal)) ? 0 : 1;
            Vector3f shared = axes[sharedAxis];
            Vector3f depthAxis = axes[1 - sharedAxis];
            float depthPerStep = depthAxis.dot(normal);
            if (depthPerStep * depthPerStep <= 0.5f) {
                throw new IllegalArgumentException(label + " has cells " + first.cell + " and " + second.cell
                        + " that see the same two axes, so the second adds no depth; trace it in a view along "
                        + "another axis");
            }
            float direction = first.travel(shared) < 0f ? -1f : 1f;
            if (first.travel(shared) * second.travel(shared) < 0f) {
                second.reverse();
            }
            first.parameterize(shared, direction, byPath, label + " first stroke");
            second.parameterize(shared, direction, byPath, label + " second stroke");
            float low = Math.max(first.parameters[0], second.parameters[0]);
            float high = Math.min(first.parameters[first.parameters.length - 1],
                    second.parameters[second.parameters.length - 1]);
            if (low > high) {
                throw new IllegalArgumentException(label + " has strokes covering different stretches of the shared "
                        + "axis; trace both over the same stretch");
            }
            PackedPoints curve = new PackedPoints();
            Vector3f onFirst = new Vector3f();
            Vector3f onSecond = new Vector3f();
            for (int index = 0; index < first.parameters.length; index++) {
                onFirst.set(first.points[index * CurveGeometry.XYZ], first.points[index * CurveGeometry.XYZ + 1],
                        first.points[index * CurveGeometry.XYZ + 2]);
                second.pointAt(first.parameters[index], onSecond, moved);
                float lift = onSecond.sub(onFirst).dot(depthAxis) / depthPerStep;
                curve.append(onFirst.x + lift * normal.x, onFirst.y + lift * normal.y, onFirst.z + lift * normal.z);
            }
            views[curves.size()] = first.cell;
            curves.add(curve);
        }
        CurveGeometry joined = CurveGeometry.of(curves, new boolean[curves.size()]);
        return new CurveGeometry(joined.positions, joined.curveOffsets, joined.closed, Map.of(),
                Map.of(StrokeSketch.VIEW_ATTRIBUTE, views));
    }
}
