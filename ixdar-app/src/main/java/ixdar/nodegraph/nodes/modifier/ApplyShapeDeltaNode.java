package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.ShapeDeltas;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Field;

/** Evaluate a single reusable key with an optional regional influence. */
@MeshNodeAnnotation(id = "apply_shape_delta", category = NodeCategory.MODIFIERS)
public final class ApplyShapeDeltaNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort DELTA = new InputPort("delta", PortType.SHAPE_DELTAS, null);
    public static final InputPort WEIGHT = new InputPort("weight", PortType.FLOAT, 1f);
    public static final InputPort MASK = new InputPort("mask", PortType.FLOAT, 1f);
    public static final OutputPort RESULT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);
    public static final OutputPort OFFSET = new OutputPort("offset", PortType.VECTOR3);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, DELTA, WEIGHT, MASK);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(RESULT, OFFSET);
    }

    @Override
    public String description() {
        return "Apply one key from shape_delta to matching geometry at the requested weight.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "Mesh with the key's vertex and face order.",
                DELTA.name, "Sparse displacement from shape_delta.",
                WEIGHT.name, "Zero keeps the input. One adds the full difference. Negative values reverse it.",
                MASK.name, "Scalar or per-vertex influence from zero to one.",
                OFFSET.name, "Applied displacement in local units.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        var key = ctx.getInput(DELTA.name, ShapeDeltas.class);
        if (key == null || key.indices.size() != 1) {
            throw new IllegalArgumentException("apply_shape_delta requires a single key from shape_delta");
        }
        var base = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        if (base == null || base.mesh() == null) {
            throw new IllegalArgumentException("apply_shape_delta requires a mesh");
        }
        float weight = FieldBroadcast.numberInput(ctx, WEIGHT).floatValue();
        Object mask = FieldBroadcast.getInputOrDefault(ctx, MASK.name, MASK.defaultValue);
        var field = new Vector3Field(new PackedPoints(base.mesh().vertexCount()));
        var weights = Map.of(key.indices.keySet().iterator().next(), weight);
        ctx.setOutput(RESULT.name, key.applyKeys(base, weights, 1f, mask, field));
        ctx.setOutput(OFFSET.name, field);
    }
}
