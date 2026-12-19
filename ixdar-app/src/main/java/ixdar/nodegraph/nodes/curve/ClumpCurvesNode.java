package ixdar.nodegraph.nodes.curve;

import java.util.HashMap;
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

/** Attracts open polylines to guide paths matched once at their roots. */
@MeshNodeAnnotation(id = "clump_curves", category = NodeCategory.CURVE_OPERATIONS)
public final class ClumpCurvesNode implements MeshNode {
    public static final InputPort CURVES = new InputPort("curves", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort GUIDES = new InputPort("guides", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort STRENGTH = new InputPort("strength", PortType.FLOAT, 0.75f, 0f, 1f);
    public static final InputPort POWER = new InputPort("power", PortType.FLOAT, 1f, 0f, 10f);
    public static final InputPort TRIM = new InputPort("trim", PortType.FLOAT, 0f, 0f, 0.95f);
    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);
    private static final String TUBE = "tube_id";

    @Override
    public String description() {
        return "Clump hair fibers or open paths around the closest guide curves by root distance, keeping the first point fixed.";
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVES, GUIDES, STRENGTH, POWER, TRIM, SEED);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(CURVES.name, "Open curves to move. The first point of each is the root.",
                GUIDES.name, "Guide polylines sampled by arc length. Matching respects tube_id when both sets have it.",
                STRENGTH.name, "Tip attraction. One brings each tip to its guide tip.",
                POWER.name, "Exponent on normalized arc length. Higher values concentrate the effect near the ends.",
                TRIM.name, "Maximum fraction trimmed from open ends, shared partly by guide and partly per strand.",
                SEED.name, "Random seed for length variation.",
                GEOMETRY.name, "Original curve order and attributes plus the selected guide index as clump_id.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = ctx.getInput(CURVES.name, GeometryBundle.class);
        CurveGeometry source = CurveGeometry.of(base);
        CurveGeometry guides = CurveProgress.input(ctx, GUIDES);
        if (source == null || guides == null || guides.curveCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base == null ? GeometryBundle.empty() : base);
            return;
        }
        float strength = FieldBroadcast.numberInput(ctx, STRENGTH).floatValue();
        float power = FieldBroadcast.numberInput(ctx, POWER).floatValue();
        float[] progress = CurveProgress.rooted(source);
        float[] target = CurveProgress.factors(guides.positions, guides.curveOffsets);
        float[] groups = new float[source.curveCount()];
        float[] tubes = source.curveAttributes.get(TUBE);
        float[] labels = guides.curveAttributes.get(TUBE);
        PackedPoints result = source.positions.copy();
        for (int i = 0; i < source.curveCount(); i++) {
            Vector3f root = source.positions.at(source.firstPoint(i));
            int guide = -1;
            double distance = Double.POSITIVE_INFINITY;
            for (int g = 0; g < guides.curveCount(); g++) {
                if (guides.closed[g] || guides.pointCount(g) < 2 || tubes != null && labels != null && tubes[i] != labels[g]) {
                    continue;
                }
                double candidate = guides.positions.distanceSquared(guides.firstPoint(g), root);
                if (candidate < distance) {
                    distance = candidate;
                    guide = g;
                }
            }
            if (guide < 0) {
                throw new IllegalArgumentException("Supply at least one open guide with two points for every tube.");
            }
            groups[i] = guide;
            int cursor = guides.firstPoint(guide);
            int end = cursor + guides.pointCount(guide) - 1;
            for (int j = source.firstPoint(i) + 1; j < source.curveOffsets[i + 1]; j++) {
                float t = progress[j];
                while (cursor + 1 < end && target[cursor + 1] <= t) {
                    cursor++;
                }
                float span = target[cursor + 1] - target[cursor];
                float alpha = span > 0 ? (t - target[cursor]) / span : 0;
                Vector3f path = t == 1 ? guides.positions.at(end)
                        : guides.positions.at(cursor).lerp(guides.positions.at(cursor + 1), alpha);
                float amount = strength * (float) Math.pow(t, power);
                result.set(j, amount == 1 ? path : source.positions.at(j).lerp(path, amount));
            }
        }
        Map<String, float[]> attributes = new HashMap<>(source.curveAttributes);
        attributes.put("clump_id", groups);
        CurveGeometry output = new CurveGeometry(result, source.curveOffsets, source.closed, source.pointAttributes, attributes);
        float trim = Math.clamp(FieldBroadcast.numberInput(ctx, TRIM).floatValue(), 0f, 0.95f);
        if (trim > 0) {
            Random random = new Random(FieldBroadcast.numberInput(ctx, SEED).intValue());
            float[] cuts = new float[guides.curveCount()];
            for (int i = 0; i < cuts.length; i++) {
                cuts[i] = random.nextFloat();
            }
            float[] ends = new float[groups.length];
            for (int i = 0; i < ends.length; i++) {
                ends[i] = 1f - trim * (0.4f * cuts[(int) groups[i]] + 0.6f * random.nextFloat());
            }
            output = output.resampled(0, ends);
        }
        ctx.setOutput(GEOMETRY.name, base.withSlot(CurveGeometry.SLOT, output));
    }
}
