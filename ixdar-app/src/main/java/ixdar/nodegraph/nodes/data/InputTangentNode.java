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

@MeshNodeAnnotation(id = "input_tangent", category = NodeCategory.FIELD_DATA)
public class InputTangentNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort TANGENT = new OutputPort("tangent", PortType.VECTOR3);

    @Override
    public String description() {
        return "Outputs a per-point tangent of a geometry: along the polyline for a curve, along the first outgoing edge for a mesh vertex.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Required. Geometry whose points the field is over: name the geometry the field is used with (the mesh of set_position, the points of instance_on_points).",
                TANGENT.name, "Per-point Vector3field of unit tangents (central difference along a curve; first outgoing half-edge on a mesh)."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(TANGENT);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle domain = PointDomain.required(ctx, GEOMETRY);
        if (domain != null) {
            ctx.setOutput(TANGENT.name, PointDomain.tangents(domain));
        }
    }
}
