package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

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

/** Capture one named shape from corresponding meshes without moving the rest vertices. */
@MeshNodeAnnotation(id = "shape_delta", category = NodeCategory.MODIFIERS)
public final class ShapeDeltaNode implements MeshNode {
    public static final InputPort REST = new InputPort("rest", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort TARGET = new InputPort("target", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort NAME = new InputPort("name", PortType.STRING, "shape");
    public static final OutputPort DELTA = new OutputPort("delta", PortType.SHAPE_DELTAS);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(REST, TARGET, NAME);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(DELTA, GEOMETRY);
    }

    @Override
    public String description() {
        return "Capture the local position difference between two meshes with matching vertex and face order.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(REST.name, "Reference mesh, optionally carrying earlier keys.",
                TARGET.name, "Sculpt or procedural deformation in the same coordinate frame.",
                NAME.name, "Unique key to use in mix_shape_deltas.",
                DELTA.name, "One sparse shape key for apply_shape_delta.",
                GEOMETRY.name, "Unmoved rest surface with the new key added to its collection.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        var rest = ctx.getInput(REST.name, GeometryBundle.class);
        var target = ctx.getInput(TARGET.name, GeometryBundle.class);
        if (rest == null || rest.mesh() == null || target == null || target.mesh() == null) {
            throw new IllegalArgumentException("shape_delta requires rest and target meshes");
        }
        var source = rest.mesh();
        var posed = target.mesh();
        var key = new ShapeDeltas(source);
        if (!key.topology.equals(posed.topologySignature())) {
            throw new IllegalArgumentException(ShapeDeltas.INCOMPATIBLE);
        }
        var delta = new PackedPoints(source.vertexCount());
        var origin = new Vector3f();
        var point = new Vector3f();
        for (int i = 0; i < source.vertexCount(); i++) {
            posed.vertexPosition(posed.vertexIdAt(i), point);
            delta.set(i, point.sub(source.vertexPosition(source.vertexIdAt(i), origin)));
        }
        String name = ctx.getInput(NAME.name, String.class);
        name = name == null ? (String) NAME.defaultValue : name;
        key.captureTarget(name, delta);
        ShapeDeltas keys = key;
        if (rest.slots().get(ShapeDeltas.SLOT) instanceof ShapeDeltas previous) {
            if (!previous.topology.equals(key.topology) || previous.indices.containsKey(name)) {
                throw new IllegalArgumentException("shape_delta requires matching topology and a unique name");
            }
            keys = new ShapeDeltas(source);
            keys.indices.putAll(previous.indices);
            keys.offsets.putAll(previous.offsets);
            keys.indices.putAll(key.indices);
            keys.offsets.putAll(key.offsets);
        }
        ctx.setOutput(DELTA.name, key);
        ctx.setOutput(GEOMETRY.name, rest.withSlot(ShapeDeltas.SLOT, keys));
    }
}
