package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.sweep.ProfileNetwork;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;

/** Read a shared junction without sampling the skin. */
@MeshNodeAnnotation(id = "profile_anchor", category = NodeCategory.CURVE_OPERATIONS)
public final class ProfileAnchorNode implements MeshNode {
    public static final InputPort NETWORK = ProfileLoftNode.NETWORK;
    public static final InputPort SECTION = new InputPort("section", PortType.STRING, "");
    public static final InputPort RAIL = new InputPort("rail", PortType.STRING, "");
    public static final OutputPort X = new OutputPort("x", PortType.FLOAT);
    public static final OutputPort Y = new OutputPort("y", PortType.FLOAT);
    public static final OutputPort Z = new OutputPort("z", PortType.FLOAT);

    @Override
    public String description() {
        return "Read the intersection of a named section and longitudinal rail in loft space.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(NETWORK.name, "Network from profile_network.", SECTION.name, "Section name, pole or insert path followed by /loopIndex.",
                RAIL.name, "Rail name or zero-based spoke index for an insert loop.", X.name, "Lateral position.", Y.name, "Elevation.", Z.name, "Depth.");
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(NETWORK, SECTION, RAIL);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(X, Y, Z);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        ProfileNetwork network = ctx.getInput(NETWORK.name, ProfileNetwork.class);
        var point = network.anchor(ctx.getInput(SECTION.name, String.class), ctx.getInput(RAIL.name, String.class));
        ctx.setOutput(X.name, point.x);
        ctx.setOutput(Y.name, point.y);
        ctx.setOutput(Z.name, point.z);
    }
}
