package ixdar.nodegraph.nodes.data;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;

/**
 * Labels every face with one or more comma-separated labels in the {@link MeshLabels#SLOT} slot, merged
 * with labels already present; joins, booleans and instancing carry them face by face.
 */
@MeshNodeAnnotation(id = "label_geometry", category = NodeCategory.FIELD_DATA)
public class LabelGeometryNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort LABELS = new InputPort("labels", PortType.STRING, "");
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Labels every face of a geometry with one or more comma-separated labels, kept per face"
                + " through joins, booleans and instancing, so the parts of a joined mesh can be named,"
                + " selected (input_label) and exported as materials (export_mesh).";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input/output bundle. Every face is labelled with each label.",
                LABELS.name, "Comma-separated labels (e.g. 'skull,cranium,face'). input_label reads a label back as a"
                        + " face or point selection."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, LABELS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class), GeometryBundle.empty());
        String names = Objects.requireNonNullElse(ctx.getInput(LABELS.name, String.class), "");

        if (names.isBlank()) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }

        MeshLabels merged = MeshLabels.editable(base);
        for (String raw : names.split(",")) {
            String label = raw.strip();
            if (!label.isEmpty()) {
                merged.putEveryFace(label);
            }
        }
        ctx.setOutput(GEOMETRY.name, base.withSlot(MeshLabels.SLOT, merged));
    }
}
