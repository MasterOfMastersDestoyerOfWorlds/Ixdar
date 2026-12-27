package ixdar.nodegraph.nodes.geometry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshMergeByDistance;
import ixdar.geometry.mesh.data.bundle.SlotCarry;

@MeshNodeAnnotation(id = "join_geometry", category = NodeCategory.GEOMETRY_OPERATIONS)
public class JoinGeometryNode implements MeshNode {
    public static final InputPort A = new InputPort("a", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort B = new InputPort("b", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort MERGE_DISTANCE = new InputPort("merge_distance", PortType.FLOAT, 0f, 0f, 1f);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    private final List<InputPort> inputs;

    /** The original binary form. */
    public JoinGeometryNode() {
        inputs = List.of(A, B, MERGE_DISTANCE);
    }

    /**
     * Each list element gets a normal graph wire, in source order.
     * @param count number of bundles in the list
     */
    public JoinGeometryNode(int count) {
        List<InputPort> ports = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ports.add(new InputPort("items[" + i + "]", PortType.GEOMETRY_BUNDLE, null));
        }
        ports.add(MERGE_DISTANCE);
        inputs = List.copyOf(ports);
    }

    @Override
    public List<InputPort> inputs() {
        return inputs;
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public String description() {
        return "Combines a and b or an ordered items=[...] list, preserving tags and bone weights. Applies merge_distance once across the combined mesh.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                A.name, "First geometry bundle. Tags/weights from both are preserved in the output.",
                B.name, "Second geometry bundle.",
                MERGE_DISTANCE.name, "Weld threshold for seam vertices. 0 = no weld (a and b remain disjoint); typical 0.001 for light seam cleanup.",
                GEOMETRY.name, "Combined bundle."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        List<GeometryBundle> parts = new ArrayList<>();
        GeometryBundle empty = null;
        for (InputPort port : inputs) {
            if (port == MERGE_DISTANCE) continue;
            GeometryBundle part = ctx.getInput(port.name, GeometryBundle.class);
            if (part == null) {
                if (port != A && port != B) throw new IllegalArgumentException(port.name + " requires geometry");
            } else if (part.hasVertices()) {
                parts.add(part);
            } else {
                empty = part;
            }
        }
        if (parts.size() < 2) {
            ctx.setOutput(GEOMETRY.name, parts.isEmpty() ? (empty == null ? GeometryBundle.empty() : empty) : parts.get(0));
            return;
        }
        Number mergeDist = ctx.getInput(MERGE_DISTANCE.name, Number.class);
        float md = mergeDist == null ? 0f : mergeDist.floatValue();

        GeometryBundle result = GeometryBundle.joinOf(parts);
        if (md > 0f) {
            result = SlotCarry.carry(List.of(result),
                    GeometryBundle.ofMesh(MeshMergeByDistance.merge(result.mesh(), md)));
        }
        ctx.setOutput(GEOMETRY.name, result);
    }
}
