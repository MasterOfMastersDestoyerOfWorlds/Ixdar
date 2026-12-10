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
import ixdar.nodegraph.field.BoolField;

/**
 * Reads the per-vertex mask {@code tag_geometry} stored for one tag, so a sheet built from tagged
 * pieces and then sewn into one can be split back into its pieces.
 */
@MeshNodeAnnotation(id = "input_tag", category = NodeCategory.FIELD_DATA)
public class InputTagNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort TAG = new InputPort("tag", PortType.STRING, "");
    public static final OutputPort RESULT = new OutputPort("result", PortType.BOOLEAN);

    @Override
    public String description() {
        return "Outputs a per-vertex BOOLEAN field that is true where the geometry carries the tag, for"
                + " selecting the pieces of a joined and welded sheet by name.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Required. Geometry whose vertices carry tags from tag_geometry, joined and welded since.",
                TAG.name, "The tag to read; a tag the geometry does not carry gives false everywhere.",
                RESULT.name, "Per-vertex BoolField: true where the vertex carries the tag. Feed into delete_geometry."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, TAG);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(RESULT);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        int count = base == null || base.mesh() == null ? 0 : base.mesh().vertexCount();
        Map<String, boolean[]> tags = TagGeometryNode.getTags(base);
        boolean[] mask = tags == null ? null : tags.get(ctx.getInput(TAG.name, String.class));
        ctx.setOutput(RESULT.name, mask != null && mask.length == count ? BoolField.copyOf(mask)
                : BoolField.constant(false, count));
    }
}
