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

@MeshNodeAnnotation(id = "input_normal", category = NodeCategory.FIELD_DATA)
public class InputNormalNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort VECTOR = new OutputPort("vector", PortType.VECTOR3);

    @Override
    public String description() {
        return "Provides the per-point normal vectors of a geometry (mesh vertex normals, or a curve's in-plane outward normals).";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Required. Geometry whose points the field is over: name the geometry the field is used with (the mesh of set_position, the points of instance_on_points).",
                VECTOR.name, "Per-point Vector3field of unit normals. For a curve: perpendicular to the tangent in the curve's plane, pointing away from its centroid."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(VECTOR);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle domain = PointDomain.required(ctx, GEOMETRY);
        if (domain != null) {
            ctx.setOutput(VECTOR.name, PointDomain.normals(domain));
        }
    }
}
