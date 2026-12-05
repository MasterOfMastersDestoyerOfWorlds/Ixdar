package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshSharpEdgeSplit;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * The {@code split_sharp_edges} node: gives every edge sharper than an angle its own vertices on
 * each side, so a faceted surface shades flat facet by facet.
 */
@MeshNodeAnnotation(id = "split_sharp_edges", category = NodeCategory.MODIFIERS)
public class SplitSharpEdgesNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort ANGLE = new InputPort("angle", PortType.FLOAT, 30f, 0f, 180f);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, ANGLE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Duplicates the vertices along every edge whose faces meet at more than an angle, so the surface keeps its shape but shades flat across that edge: faceted gems from a smooth lathe.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input mesh; output, the same surface with vertices split along hard edges and normals recomputed. Only the mesh is kept: other slots are dropped.",
                ANGLE.name, "Dihedral angle in degrees between the two face normals above which an edge is hard. Faces meeting at a smaller angle keep their shared vertices and shade smooth; boundary edges are never joined."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle bundle = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        MeshTopology mesh = bundle == null ? null : bundle.mesh();
        if (mesh == null || mesh.faceCount() == 0) {
            ctx.setOutput(GEOMETRY_OUT.name, bundle == null ? GeometryBundle.empty() : bundle);
            return;
        }
        float angle = FieldBroadcast.numberInput(ctx, ANGLE).floatValue();
        ctx.setOutput(GEOMETRY_OUT.name, GeometryBundle.ofMesh(MeshSharpEdgeSplit.split(mesh, angle)));
    }
}
