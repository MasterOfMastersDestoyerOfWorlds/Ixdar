package ixdar.nodegraph.nodes.curve;

import java.util.Objects;
import java.util.Random;
import ixdar.numeric.noise.GradientNoise;
import java.util.List;
import java.util.Map;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Deforms curve points with a float curve closure: each point's {@code source_axis} coordinate is
 * remapped from [{@code from_min}, {@code from_max}] to [0, 1], evaluated through the closure,
 * scaled by {@code amplitude}, and added to its {@code target_axis} coordinate.
 */
@MeshNodeAnnotation(id = "curve_deform", category = NodeCategory.CURVE_OPERATIONS)
public class CurveDeformNode implements MeshNode {
    public static final String Y = "Y";
    public static final String X = "X";
    public static final String Z = "Z";
    public static final float MIN_RANGE = 1e-10f;

    public static final InputPort CURVE = new InputPort("curve", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort CLOSURE = new InputPort("closure", PortType.CLOSURE, null);
    public static final InputPort SOURCE_AXIS = new InputPort("source_axis", PortType.STRING, Y,
            new ModeConstraint(Y, List.of(X, Y, Z), Map.of()));
    public static final InputPort TARGET_AXIS = new InputPort("target_axis", PortType.STRING, Z,
            new ModeConstraint(Z, List.of(X, Y, Z), Map.of()));
    public static final InputPort FROM_MIN = new InputPort("from_min", PortType.FLOAT, 0f, -100f, 100f);
    public static final InputPort FROM_MAX = new InputPort("from_max", PortType.FLOAT, 1f, -100f, 100f);
    public static final InputPort AMPLITUDE = new InputPort("amplitude", PortType.FLOAT, 1f, -100f, 100f);

    public static final InputPort FREQUENCY = new InputPort("noise_frequency", PortType.FLOAT, 0f, 0f, 1000f);
    public static final InputPort SEED = new InputPort("noise_seed", PortType.INT, 0);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Adds seeded 3D noise along each open curve with a pinned root, or deforms curve points by mapping a source axis coordinate through a float curve closure and adding the scaled result to a target axis.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                CURVE.name, "Input curve to deform.",
                CLOSURE.name, "Float closure mapping source coordinate to displacement.",
                SOURCE_AXIS.name, "Axis whose coordinate is fed into `closure`: X, Y, or Z.",
                TARGET_AXIS.name, "Axis where the closure's output is added: X, Y, or Z.",
                FROM_MIN.name, "Low end of the source axis range remapped to closure input 0.",
                FROM_MAX.name, "High end of the source axis range remapped to closure input 1.",
                AMPLITUDE.name, "Multiplier on the closure's output before adding to the target axis.",
                FREQUENCY.name, "Positive values switch to independent 3D noise along each open curve, in lattice cells per strand. Amplitude is in world units.",
                SEED.name, "Seed for per-curve offsets. Noise grows from zero at the root.",
                GEOMETRY.name, "Deformed curve."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVE, CLOSURE, SOURCE_AXIS, TARGET_AXIS, FROM_MIN, FROM_MAX, AMPLITUDE, FREQUENCY, SEED);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(CURVE.name, GeometryBundle.class), GeometryBundle.empty());
        FloatCurveKernel kernel = ctx.getInput(CLOSURE.name, FloatCurveKernel.class);
        float frequency = FieldBroadcast.numberInput(ctx, FREQUENCY).floatValue();
        if (frequency > 0 && CurveGeometry.of(base) != null) {
            long seed = FieldBroadcast.numberInput(ctx, SEED).longValue();
            float amplitude = FieldBroadcast.numberInput(ctx, AMPLITUDE).floatValue();
            CurveGeometry curves = CurveGeometry.of(base);
            GradientNoise noise = new GradientNoise(seed);
            Random random = new Random(seed);
            float[] progress = CurveProgress.rooted(curves);
            PackedPoints result = curves.positions.copy();
            for (int c = 0; c < curves.curveCount(); c++) {
                for (int axis = 0; axis < CurveGeometry.XYZ; axis++) {
                    float y = random.nextFloat() * GradientNoise.TABLE_SIZE;
                    float z = random.nextFloat() * GradientNoise.TABLE_SIZE;
                    for (int i = curves.firstPoint(c) + 1; i < curves.curveOffsets[c + 1]; i++) {
                        float t = progress[i];
                        float displacement = amplitude * t * noise.value(t * frequency, y, z);
                        result.set(i, axis, result.get(i, axis) + displacement);
                    }
                }
            }
            ctx.setOutput(GEOMETRY.name, base.withSlot(CurveGeometry.SLOT, curves.withPositions(result)));
            return;
        }
        if (kernel == null) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }

        Object curveObj = base.slots().get(CurveGeometry.SLOT);
        if (!(curveObj instanceof CurveGeometry cg) || cg.pointCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }

        int srcIdx = axisIndex(FieldBroadcast.getInputOrDefault(ctx, SOURCE_AXIS.name, SOURCE_AXIS.defaultValue));
        int tgtIdx = axisIndex(FieldBroadcast.getInputOrDefault(ctx, TARGET_AXIS.name, TARGET_AXIS.defaultValue));

        float fromMin = FieldBroadcast.floatAt(
                FieldBroadcast.getInputOrDefault(ctx, FROM_MIN.name, FROM_MIN.defaultValue), 0, 0f);
        float fromMax = FieldBroadcast.floatAt(
                FieldBroadcast.getInputOrDefault(ctx, FROM_MAX.name, FROM_MAX.defaultValue), 0, 1f);
        float amplitude = FieldBroadcast.floatAt(
                FieldBroadcast.getInputOrDefault(ctx, AMPLITUDE.name, AMPLITUDE.defaultValue), 0, 1f);

        float range = fromMax - fromMin;
        if (Math.abs(range) < MIN_RANGE) range = 1f;

        PackedPoints srcPos = cg.positions;
        int nPts = srcPos.size();
        PackedPoints dstPos = new PackedPoints(nPts);

        for (int i = 0; i < nPts; i++) {
            float t = (srcPos.get(i, srcIdx) - fromMin) / range;
            t = Math.max(0f, Math.min(1f, t));
            float offset = kernel.evaluate(t) * amplitude;
            dstPos.set(i, srcPos.get(i, 0) + (tgtIdx == 0 ? offset : 0f),
                    srcPos.get(i, 1) + (tgtIdx == 1 ? offset : 0f),
                    srcPos.get(i, 2) + (tgtIdx == 2 ? offset : 0f));
        }

        CurveGeometry deformed = cg.withPositions(dstPos);
        ctx.setOutput(GEOMETRY.name, base.withSlot(CurveGeometry.SLOT, deformed));
    }
    private static int axisIndex(Object axisObj) {
        if (axisObj instanceof String s) {
            return switch (s.toUpperCase()) {
                case X -> 0;
                case Z -> 2;
                default -> 1; // Y
            };
        }
        return 1;
    }
}
