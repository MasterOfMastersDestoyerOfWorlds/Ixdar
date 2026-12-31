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

/**
 * Outputs a per-element identity index field: {@code data[i] = i}.
 * <p>
 * When consumed per-face (e.g. by {@code extrude_mesh} or {@code inset_faces}),
 * element {@code i} returns face index {@code i}. Combine with {@code compare}
 * to select specific faces by index.
 */
@MeshNodeAnnotation(id = "input_face_index", category = NodeCategory.FIELD_DATA)
public class InputFaceIndexNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort FACE_INDEX = new OutputPort("face_index", PortType.FLOAT);

    @Override
    public String description() {
        return "Outputs a per-element identity index field (data[i] = i) for face-domain selection and filtering.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Required. Mesh whose faces are counted (the larger of its face and vertex counts): name the mesh the field is used with.",
                FACE_INDEX.name, "Zero-based face indices as a FloatField. Feed into compare + boolean_math to build per-face selection masks."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(FACE_INDEX);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle domain = PointDomain.required(ctx, GEOMETRY);
        if (domain != null) {
            ctx.setOutput(FACE_INDEX.name, PointDomain.indices(domain));
        }
    }
}
