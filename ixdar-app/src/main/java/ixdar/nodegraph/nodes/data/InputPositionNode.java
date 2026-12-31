package ixdar.nodegraph.nodes.data;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.Vector3Field;

@MeshNodeAnnotation(id = "input_position", category = NodeCategory.FIELD_DATA)
public class InputPositionNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort POSITION = new OutputPort("position", PortType.VECTOR3);

    @Override
    public String description() {
        return "Provides the per-point position vectors of a geometry (curve points or mesh vertices).";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Required. Geometry whose points the field is over: name the geometry the field is used with (the mesh of set_position, the points of instance_on_points).",
                POSITION.name, "Per-point Vector3field of world-space positions."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(POSITION);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle domain = PointDomain.required(ctx, GEOMETRY);
        if (domain != null) {
            ctx.setOutput(POSITION.name, new Vector3Field(PointDomain.points(domain)));
        }
    }
}
