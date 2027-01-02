package ixdar.nodegraph.nodes.data;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.Domain;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.BoolField;

/**
 * Reads one face label back as a selection, over faces or over points (a point carries the label when
 * a face around it does), so a sheet built from labelled pieces and sewn into one can be split again.
 */
@MeshNodeAnnotation(id = "input_label", category = NodeCategory.FIELD_DATA)
public class InputLabelNode implements MeshNode {

    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort LABEL = new InputPort("label", PortType.STRING, "");
    public static final InputPort DOMAIN = Domain.FACE.port(Domain.POINT);
    public static final OutputPort SELECTION = new OutputPort("value", PortType.BOOLEAN);

    @Override
    public String description() {
        return "Outputs a BOOLEAN field that is true on the faces, or the points, that carry a label, for"
                + " selecting the pieces of a joined and welded sheet by name.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Required. Geometry carrying labels from label_region, ring_regions or label_geometry.",
                LABEL.name, "The label to read; a label the geometry does not carry gives false everywhere.",
                DOMAIN.name, "POINT: one value per vertex, true where any face around it carries the label,"
                        + " so a seam vertex is in both pieces. FACE (default): one value per face, exact at seams.",
                SELECTION.name, "BoolField in the chosen domain. Use the same domain for delete_geometry or FACE for separate_geometry."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, LABEL, DOMAIN);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(SELECTION);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        MeshTopology mesh = base == null ? null : base.mesh();
        boolean faces = Domain.read(ctx, DOMAIN) == Domain.FACE;
        int count = mesh == null ? 0 : faces ? mesh.faceCount() : mesh.vertexCount();
        MeshLabels labels = MeshLabels.of(base);
        int labelIndex = labels == null || !labels.fits(mesh) ? -1 : labels.indexOf(ctx.getInput(LABEL.name, String.class));
        if (labelIndex < 0) {
            ctx.setOutput(SELECTION.name, BoolField.constant(false, count));
            return;
        }
        if (faces) {
            ctx.setOutput(SELECTION.name, new BoolField(labels.activeFaceMask(labelIndex, mesh)));
            return;
        }
        boolean[] byVertexId = labels.vertexMask(labelIndex, mesh);
        boolean[] byActiveVertex = new boolean[count];
        for (int activeVertex = 0; activeVertex < count; activeVertex++) {
            byActiveVertex[activeVertex] = byVertexId[mesh.vertexIdAt(activeVertex)];
        }
        ctx.setOutput(SELECTION.name, new BoolField(byActiveVertex));
    }
}
