package ixdar.nodegraph.nodes.math;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.FieldContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.numeric.noise.GradientNoise;

/**
 * The {@code noise_field} node: smooth 3D gradient noise sampled at each point of a domain, a
 * float field in [-1, 1].
 */
@MeshNodeAnnotation(id = "noise_field", category = NodeCategory.MATH_LOGIC)
public class NoiseFieldNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort POSITION = new InputPort("position", PortType.VECTOR3, null);
    public static final InputPort SCALE = new InputPort("scale", PortType.FLOAT, 1f, 0.0001f, 1000f);
    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0, 0f, 1000000f);
    public static final OutputPort VALUE = new OutputPort("value", PortType.FLOAT);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, POSITION, SCALE, SEED);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(VALUE);
    }

    @Override
    public String description() {
        return "Smooth 3D gradient noise (Perlin's improved noise) sampled at each point, a float field in [-1, 1] with a feature size and a seed; the same seed and position always give the same value.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Geometry whose points are sampled (curve points, else mesh vertices): name the geometry the field is consumed with, as input_position does. With neither this nor `position`, the nearest earlier mesh.",
                POSITION.name, "Sample positions, a Vector3 field or one vector, instead of the geometry's own points.",
                SCALE.name, "Feature size: the noise repeats its character every `scale` units, so larger is smoother and broader. 1 means one lattice cell per unit.",
                SEED.name, "Which noise: the same seed gives the same field, another seed an unrelated one.",
                VALUE.name, "Float field, one value per point, smooth in position, in [-1, 1]."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        PackedPoints points;
        Object position = ctx.getInputValue(POSITION.name);
        GeometryBundle domain = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        FieldContext fieldContext = ctx.fieldContext();
        if (position instanceof Vector3Field field) {
            points = field.points();
        } else if (position instanceof Vector3Value value) {
            points = new PackedPoints(1);
            points.set(0, value.x(), value.y(), value.z());
        } else if (domain != null) {
            points = PointDomain.points(domain);
        } else if (fieldContext != null && fieldContext.elementCount() > 0) {
            points = fieldContext.positions().points();
        } else {
            points = new PackedPoints(0);
        }
        GradientNoise noise = new GradientNoise(FieldBroadcast.numberInput(ctx, SEED).longValue());
        float frequency = 1f / Math.max(FieldBroadcast.numberInput(ctx, SCALE).floatValue(), SCALE.minValue);
        float[] values = new float[points.size()];
        for (int point = 0; point < values.length; point++) {
            values[point] = noise.value(points.get(point, 0) * frequency, points.get(point, 1) * frequency,
                    points.get(point, 2) * frequency);
        }
        ctx.setOutput(VALUE.name, new FloatField(values));
    }
}
