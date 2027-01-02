package ixdar.nodegraph.api;

import java.util.ArrayList;
import java.util.Map;

/** Element domains shared by mesh nodes. DSL ports carry their canonical names. */
public enum Domain {
    GLOBAL, POINT, EDGE, FACE;

    /**
     * Declare a domain input with this default and the given alternatives.
     *
     * @param alternatives other supported domains
     * @return constrained string input for the DSL
     */
    public InputPort port(Domain... alternatives) {
        var choices = new ArrayList<String>();
        choices.add(name());
        for (Domain alternative : alternatives) {
            choices.add(alternative.name());
        }
        return new InputPort("domain", PortType.STRING, name(), new ModeConstraint(name(), choices, Map.of()));
    }

    /**
     * Resolve the node's default and validate the requested domain.
     *
     * @param ctx node evaluation
     * @param port domain input declared by the node
     * @return the selected domain
     */
    public static Domain read(NodeContext ctx, InputPort port) {
        return valueOf(port.modes.normalize(ctx.getInput(port.name, String.class)));
    }
}
