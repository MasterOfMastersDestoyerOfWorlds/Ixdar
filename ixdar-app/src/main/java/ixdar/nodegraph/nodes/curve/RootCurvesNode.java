package ixdar.nodegraph.nodes.curve;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;

/** Bind the starts of open guide curves to distinct surface samples. */
@MeshNodeAnnotation(id = "root_curves", category = NodeCategory.CURVE_OPERATIONS)
public final class RootCurvesNode implements MeshNode {
    public static final InputPort CURVES = new InputPort("curves", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort ROOTS = new InputPort("roots", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort NORMAL = new InputPort("normal", PortType.VECTOR3, new Vector3Value(0, 1, 0));
    public static final InputPort BLEND = new InputPort("blend", PortType.FLOAT, 0.3f, 0.01f, 1f);
    public static final InputPort LIFT = new InputPort("lift", PortType.FLOAT, 0.03f, 0f, 100f);
    public static final InputPort CENTER = new InputPort("center", PortType.VECTOR3, new Vector3Value(0, 0, 0));
    public static final InputPort SWIRL = new InputPort("swirl", PortType.FLOAT, 0f, -5f, 5f);
    public static final InputPort PART_NORMAL = new InputPort("part_normal", PortType.VECTOR3, new Vector3Value(0, 0, 0));
    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Attach open strands to distinct nearby follicles and ease the growth direction into the original curl.";
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVES, ROOTS, NORMAL, BLEND, LIFT, CENTER, SWIRL, PART_NORMAL, SEED);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(CURVES.name, "Open strands in the same coordinate system as the surface.",
                ROOTS.name, "Point set from scatter_points with at least one available point per strand.",
                NORMAL.name, "Outward surface normal per candidate root or a constant direction.",
                BLEND.name, "Fraction of strand arc length over which the original flow resumes.",
                LIFT.name, "Outward bend in model units near the root.",
                CENTER.name, "Center of the local whorl.",
                SWIRL.name, "Signed turn around the normal, fading with distance from the center in units of lift.",
                PART_NORMAL.name, "Keep each root on the same side of a plane through the origin as its curve at the blend distance. Zero disables parting.",
                SEED.name, "Seed for strand order and follicle search along the first section.",
                GEOMETRY.name, "Strands with new roots, preserving point order, attributes and tips.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = ctx.getInput(CURVES.name, GeometryBundle.class);
        CurveGeometry strands = CurveGeometry.of(base);
        CurveGeometry roots = CurveProgress.input(ctx, ROOTS);
        if (strands == null || roots == null || roots.pointCount() < strands.curveCount()) {
            throw new IllegalArgumentException("Supply curves and at least one candidate root per curve.");
        }
        Object normal = FieldBroadcast.getInputOrDefault(ctx, NORMAL.name, NORMAL.defaultValue);
        if (normal instanceof Vector3Field field && field.length() != roots.pointCount()) {
            throw new IllegalArgumentException("Supply a normal for each root.");
        }
        Vector3f up = new Vector3f();
        Vector3f center = new Vector3f();
        FieldBroadcast.vec3At(ctx.getInput(CENTER.name, Object.class), 0, (Vector3Value) CENTER.defaultValue, center);
        Vector3f part = new Vector3f();
        FieldBroadcast.vec3At(ctx.getInput(PART_NORMAL.name, Object.class), 0, (Vector3Value) PART_NORMAL.defaultValue, part);
        if (part.lengthSquared() > 0) {
            part.normalize();
        }
        float blend = Math.clamp(FieldBroadcast.numberInput(ctx, BLEND).floatValue(), 0.01f, 1f);
        float lift = FieldBroadcast.numberInput(ctx, LIFT).floatValue();
        float swirl = FieldBroadcast.numberInput(ctx, SWIRL).floatValue();
        int seed = FieldBroadcast.numberInput(ctx, SEED).intValue();
        float[] progress = CurveProgress.rooted(strands);
        PackedPoints result = strands.positions.copy();
        int[] order = new int[strands.curveCount()];
        PackedPoints candidates = roots.positions.copy();
        int[] free = new int[roots.pointCount()];
        Arrays.setAll(order, i -> i);
        int split = 0;
        for (int i = 0; i < free.length; i++) {
            Vector3f point = roots.positions.at(i);
            free[i] = i;
            if (part.dot(point) < 0) {
                candidates.set(i, candidates.at(split));
                free[i] = free[split];
                candidates.set(split, point);
                free[split++] = i;
            }
        }
        Random random = new Random(seed);
        int low = 0;
        int high = free.length;
        for (int n = order.length; n > 0; n--) {
            int slot = random.nextInt(n);
            int curve = order[slot];
            order[slot] = order[n - 1];
            int first = strands.firstPoint(curve);
            int end = strands.curveOffsets[curve + 1];
            int anchor = first;
            float search = blend * (part.lengthSquared() > 0 ? random.nextFloat() * 0.34f : 0.115f + random.nextFloat() * 0.30f);
            while (anchor + 1 < end && progress[anchor + 1] < search) {
                anchor++;
            }
            int join = anchor;
            while (join < end - 1 && progress[join] < blend) {
                join++;
            }
            boolean negative = part.dot(strands.positions.at(join)) < 0;
            int choice = candidates.nearest(strands.positions.at(anchor), negative ? low : split, negative ? split : high);
            if (choice < 0) {
                throw new IllegalArgumentException("Scatter more candidate roots on the depleted side of the part.");
            }
            int index = free[choice];
            int replacement = negative ? low++ : --high;
            free[choice] = free[replacement];
            candidates.set(choice, candidates.at(replacement));
            Vector3f root = roots.positions.at(index);
            FieldBroadcast.vec3At(normal, index, (Vector3Value) NORMAL.defaultValue, up);
            if (up.lengthSquared() > 0) {
                up.normalize();
            }
            Vector3f radial = new Vector3f(root).sub(center);
            float turn = swirl * (float) Math.exp(-radial.lengthSquared() / Math.max(1e-9f, 25 * lift * lift));
            Vector3f bend = new Vector3f(up).mul(lift).fma(turn, up.cross(radial, new Vector3f()));
            Vector3f delta = strands.positions.at(join).sub(root);
            Vector3f line = new Vector3f();
            result.set(first, root);
            for (int j = first + 1; j < end - 1 && progress[j] < blend; j++) {
                float t = progress[j] / Math.max(1e-8f, progress[join]);
                float fade = (1 - t) * (1 - t);
                line.set(root).fma(t, delta);
                line.lerp(strands.positions.at(j), t * t * (3 - 2 * t)).fma(6.75f * t * fade, bend);
                float distance = part.dot(line);
                if (negative ? distance > 0 : distance < 0) {
                    line.fma(-2 * distance, part);
                }
                result.set(j, line);
            }
        }
        ctx.setOutput(GEOMETRY.name, base.withSlot(CurveGeometry.SLOT, strands.withPositions(result)));
    }
}
