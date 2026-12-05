package ixdar.nodegraph.nodes.data;

import java.util.List;

import ixdar.nodegraph.field.FieldContext;

import java.util.Map;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.MeshFieldContext;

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
    public static final OutputPort RESULT = new OutputPort("result", PortType.FLOAT);

    @Override
    public String description() {
        return "Outputs a per-element identity index field (data[i] = i) for vertex-domain selection and filtering.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Geometry whose points are counted (curve points, else mesh vertices), such as a lathe profile or the points of instance_on_points; with none, the nearest earlier mesh.",
                RESULT.name, "Per-vertex FloatField where result[i] = i. Feed into compare + boolean_math to build per-vertex selection masks."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(RESULT);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        FieldContext fc = ctx.fieldContext();
        GeometryBundle domain = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        int n = 0;
        if (domain != null) {
            n = PointDomain.points(domain).size();
        } else if (fc instanceof MeshFieldContext mfc && mfc.mesh() != null) {
            MeshTopology mesh = mfc.mesh();
            n = Math.max(mesh.vertexCount(), mesh.faceCount());
        } else if (fc != null) {
            n = fc.elementCount();
        }
        if (n == 0) {
            ctx.setOutput(RESULT.name,0.0f);
            return;
        }
        float[] data = new float[n];
        for (int i = 0; i < n; i++) {
            data[i] = i;
        }
        ctx.setOutput(RESULT.name,new FloatField(data));
    }
}
