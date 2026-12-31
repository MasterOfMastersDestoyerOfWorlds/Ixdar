package ixdar.nodegraph.nodes.data;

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
import ixdar.nodegraph.field.PointDomain;

/**
 * Outputs a per-vertex identity index field: {@code data[i] = i}.
 * <p>
 * When consumed per-vertex (e.g. by {@code set_position}), element {@code i}
 * returns vertex index {@code i}. Combine with {@code compare} to select
 * specific vertices by index.
 */
@MeshNodeAnnotation(id = "input_vertex_index", category = NodeCategory.FIELD_DATA)
public class InputVertexIndexNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort VERTEX_INDEX = new OutputPort("vertex_index", PortType.FLOAT);

    @Override
    public String description() {
        return "Outputs a per-element identity index field (data[i] = i) for vertex-domain selection and filtering.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Required. Geometry whose elements are counted: a curve's points, else the larger of a mesh's vertex and face counts, so the field indexes either domain.",
                VERTEX_INDEX.name, "Zero-based vertex indices as a FloatField. Feed into compare + boolean_math to build per-vertex selection masks."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(VERTEX_INDEX);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle domain = PointDomain.required(ctx, GEOMETRY);
        if (domain != null) {
            ctx.setOutput(VERTEX_INDEX.name, PointDomain.indices(domain));
        }
    }
}
