package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.csg.QuadTriangulation;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;

/** Prepare an untextured sheet for triangle-only operations such as mesh repair. */
@MeshNodeAnnotation(id = "triangulate_mesh", category = NodeCategory.MODIFIERS)
public final class TriangulateMeshNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort RESULT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(RESULT);
    }

    @Override
    public String description() {
        return "Triangulate a mesh using the shorter diagonal of each quad. Returns only geometry without attributes.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "Input polygon mesh and output triangle mesh. Apply labels, materials and UVs afterward.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle source = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        if (source == null || source.mesh() == null || source.mesh().faceCount() == 0) {
            ctx.setOutput(RESULT.name, GeometryBundle.empty());
            return;
        }
        QuadTriangulation split = new QuadTriangulation(source.mesh()).build();
        ctx.setOutput(RESULT.name, GeometryBundle.ofMesh(
                HalfEdgeMeshOps.buildFromIndexedMesh(split.positions, split.triangles)));
    }
}
