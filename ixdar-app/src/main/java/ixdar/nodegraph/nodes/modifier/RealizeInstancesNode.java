package ixdar.nodegraph.nodes.modifier;

import java.util.List;

import ixdar.nodegraph.api.InputPort;

import java.util.Map;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.nodes.data.TagGeometryNode;

@MeshNodeAnnotation(id = "realize_instances", category = NodeCategory.MODIFIERS)
public class RealizeInstancesNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort MESH = new OutputPort("mesh", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(MESH);
    }

    @Override
    public String description() {
        return "Extracts the concrete mesh from a geometry bundle, converting instanced or bundled geometry into a plain mesh output.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input bundle (possibly with instances) to flatten into a single concrete mesh.",
                MESH.name, "Concrete mesh with all instances materialized into real vertices and faces, keeping the input's tags."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle in = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        GeometryBundle out = in == null ? null : GeometryBundle.ofMesh(in.mesh());
        Object tags = in == null ? null : in.slots().get(TagGeometryNode.TAGS_SLOT);
        ctx.setOutput(MESH.name, tags == null ? out : out.withSlot(TagGeometryNode.TAGS_SLOT, tags));
    }
}
