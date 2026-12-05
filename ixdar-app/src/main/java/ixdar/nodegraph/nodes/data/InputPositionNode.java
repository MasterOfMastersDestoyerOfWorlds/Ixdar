package ixdar.nodegraph.nodes.data;

import java.util.List;

import ixdar.nodegraph.field.FieldContext;

import java.util.Map;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;

@MeshNodeAnnotation(id = "input_position", category = NodeCategory.FIELD_DATA)
public class InputPositionNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort VECTOR = new OutputPort("vector", PortType.VECTOR3);

    @Override
    public String description() {
        return "Provides the per-point position vectors of a geometry (curve points or mesh vertices), or of the nearest earlier mesh when none is given.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Geometry whose points the field is over. Name the geometry a field is consumed with (the points of instance_on_points): with none, the field covers the nearest earlier declared mesh, whatever that is.",
                VECTOR.name, "Per-point Vector3field of world-space positions."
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
            ctx.setOutput(VECTOR.name, new Vector3Field(PointDomain.points(domain)));
            return;
        }
        FieldContext fc = ctx.fieldContext();
        if (fc == null || fc.elementCount() == 0) {
            ctx.setOutput(VECTOR.name, new Vector3Value(0f, 0f, 0f));
            return;
        }
        ctx.setOutput(VECTOR.name, fc.positions());
    }
}
