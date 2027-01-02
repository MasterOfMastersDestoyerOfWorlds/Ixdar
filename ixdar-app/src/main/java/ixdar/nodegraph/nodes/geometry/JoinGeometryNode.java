package ixdar.nodegraph.nodes.geometry;

import java.util.ArrayList;
import java.util.Arrays;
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
    public static final InputPort ITEMS = InputPort.list("items", PortType.GEOMETRY_BUNDLE, A, B);
    public static final InputPort MERGE_DISTANCE = new InputPort("merge_distance", PortType.FLOAT, 0f, 0f, 1f);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(A, B, ITEMS, MERGE_DISTANCE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public String description() {
        return "Combines a and b or an ordered items=[...] list, preserving labels and bone weights. Applies merge_distance once across the combined mesh.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                A.name, "First geometry bundle. Labels/weights from both are preserved in the output.",
                B.name, "Second geometry bundle.",
                ITEMS.name, "Ordered geometry bundles to combine instead of a and b.",
                MERGE_DISTANCE.name, "Weld threshold for seam vertices. 0 = no weld (a and b remain disjoint); typical 0.001 for light seam cleanup.",
                GEOMETRY.name, "Combined bundle."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        List<GeometryBundle> parts = new ArrayList<>();
        GeometryBundle empty = null;
        List<GeometryBundle> values = ctx.getInputList(ITEMS, GeometryBundle.class);
        GeometryBundle left = ctx.getInput(A.name, GeometryBundle.class);
        GeometryBundle right = ctx.getInput(B.name, GeometryBundle.class);
        if (values == null) {
            values = Arrays.asList(left, right);
        } else if (left != null || right != null) {
            throw new IllegalArgumentException("use either items or a and b in join_geometry");
        }
        for (GeometryBundle part : values) {
            if (part == null) continue;
            if (part.hasVertices()) {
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
