package ixdar.nodegraph.nodes.data;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.MeshFieldContext;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;

@MeshNodeAnnotation(id = "input_tangent", category = NodeCategory.FIELD_DATA)
public class InputTangentNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort VECTOR = new OutputPort("vector", PortType.VECTOR3);

    @Override
    public String description() {
        return "Outputs a per-point tangent of a geometry: along the polyline for a curve, along the first outgoing edge for a mesh vertex.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Geometry whose points the field is over. Name the geometry a field is consumed with (the points of instance_on_points): with none, the field covers the nearest earlier declared mesh, whatever that is.",
                VECTOR.name, "Per-point Vector3field of unit tangents (central difference along a curve; first outgoing half-edge on a mesh)."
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
        GeometryBundle domain = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        if (domain != null) {
            ctx.setOutput(VECTOR.name, PointDomain.tangents(domain));
            return;
        }
        if (!(ctx.fieldContext() instanceof MeshFieldContext meshContext)) {
            ctx.setOutput(VECTOR.name, new Vector3Value(1f, 0f, 0f));
            return;
        }
        MeshTopology mesh = meshContext.mesh();
        if (mesh == null || mesh.vertexCount() == 0) {
            ctx.setOutput(VECTOR.name, new Vector3Value(1f, 0f, 0f));
            return;
        }
        ctx.setOutput(VECTOR.name, new Vector3Field(mesh.firstEdgeDirections()));
    }
}
