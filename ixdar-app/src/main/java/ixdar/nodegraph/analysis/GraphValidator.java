package ixdar.nodegraph.analysis;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.MeshNodeSchema;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.syntax.PythonParser;

/**
 * Static validation pass over a parsed DSL graph: duplicate ids, unknown node types
 * and input ports, unknown edge sources, and edge type mismatches.
 *
 * <p>Type compatibility is permissive only for FLOAT⇄INT.
 */
public final class GraphValidator {
    public static final String LINE = "Line ";
    public static final String NODE = ": Node '";
    public static final String PORT_LIST_SEPARATOR = ", ";
    public static final int SUGGESTION_EDIT_DISTANCE_LIMIT = 4;

    private GraphValidator() {
    }

    /**
     * Validate a parsed graph with no DSL function definitions in scope.
     *
     * @param parsed   parsed statement list (topological order)
     * @param registry node type id to {@link MeshNode} supplier
     * @return list of human-readable error messages (empty when valid)
     */
    public static List<String> validate(List<PythonParser.ParsedNode> parsed,
            Map<String, Supplier<? extends MeshNode>> registry) {
        return validate(parsed, registry, Set.of());
    }

    /**
     * Validate a parsed graph, treating any node whose type is in
     * {@code functionNames} as a DSL function call (skipped here, validated at
     * runtime when its body executes).
     *
     * @param parsed        parsed statement list
     * @param registry      node type id to supplier
     * @param functionNames names of DSL function definitions in scope
     * @return list of human-readable error messages (empty when valid)
     */
    public static List<String> validate(List<PythonParser.ParsedNode> parsed,
            Map<String, Supplier<? extends MeshNode>> registry,
            Set<String> functionNames) {
        List<String> errors = new ArrayList<>();
        Map<String, PythonParser.ParsedNode> byId = new HashMap<>();
        for (PythonParser.ParsedNode n : parsed) {
            if (byId.containsKey(n.id)) {
                errors.add(LINE + n.line + ": Duplicate node id: " + n.id);
            }
            byId.put(n.id, n);
        }

        for (PythonParser.ParsedNode n : parsed) {
            if (functionNames.contains(n.type)) {
                continue;
            }
            Supplier<? extends MeshNode> supplier = registry.get(n.type);
            if (supplier == null) {
                String msg = LINE + n.line + ": Unknown node type '" + n.type + "' for node '" + n.id + "'";
                String suggestion = findClosestType(n.type, registry.keySet());
                if (suggestion != null) {
                    msg += ". Did you mean '" + suggestion + "'?";
                }
                errors.add(msg);
                continue;
            }
            MeshNodeSchema schema = (n.supplier == null ? supplier : n.supplier).get().schema();
            for (Map.Entry<String, Object> arg : n.arguments.entrySet()) {
                String portName = arg.getKey();
                Object val = arg.getValue();
                InputPort ip = findInput(schema, portName);
                if (ip == null) {
                    List<String> validInputs = schema.inputs().stream().map(p -> p.name).toList();
                    errors.add(LINE + n.line + NODE + n.id + "' has unknown input port '" + portName
                            + "'. Valid inputs: " + String.join(PORT_LIST_SEPARATOR, validInputs));
                    continue;
                }
                if (ip.list && val instanceof List<?> items) {
                    for (int i = 0; i < items.size(); i++) {
                        Object item = items.get(i);
                        String indexed = portName + "[" + i + "]";
                        if (item instanceof PythonParser.NodeReference ref) {
                            PythonParser.ParsedNode source = byId.get(ref.nodeId);
                            if (source != null && functionNames.contains(source.type)) continue;
                            validateEdge(errors, byId, registry, n.id, n.line, ref, new InputPort(indexed, ip.type, null));
                        } else if (!ip.type.accepts(item)) {
                            errors.add(LINE + n.line + NODE + n.id + "' has invalid element " + indexed);
                        }
                    }
                } else if (ip.list || val instanceof List<?>) {
                    errors.add(LINE + n.line + NODE + n.id + "' has wrong list shape for " + portName);
                } else if (val instanceof PythonParser.NodeReference ref) {
                    PythonParser.ParsedNode source = byId.get(ref.nodeId);
                    if (source != null && functionNames.contains(source.type)) {
                        continue;
                    }
                    validateEdge(errors, byId, registry, n.id, n.line, ref, ip);
                }
            }
        }
        return errors;
    }

    /**
     * Returns non-fatal warnings about edges sourced from {@code random_value}
     * nodes. {@code random_value} populates only one of {@code float_out},
     * {@code int_out}, {@code vector_out} depending on its mode; the others are
     * null at runtime, which is rarely what the author intends.
     *
     * @param parsed   parsed statement list
     * @param registry node type id to supplier
     * @return human-readable warning strings (empty when no random_value edges)
     */
    public static List<String> validateWithRandomValueWarnings(List<PythonParser.ParsedNode> parsed,
            Map<String, Supplier<? extends MeshNode>> registry) {
        List<String> warnings = new ArrayList<>();
        Map<String, PythonParser.ParsedNode> byId = new HashMap<>();
        for (PythonParser.ParsedNode n : parsed) {
            byId.put(n.id, n);
        }
        for (PythonParser.ParsedNode n : parsed) {
            if (registry.get(n.type) == null) {
                continue;
            }
            for (Map.Entry<String, Object> arg : n.arguments.entrySet()) {
                Object val = arg.getValue();
                if (val instanceof PythonParser.NodeReference ref) {
                    PythonParser.ParsedNode src = byId.get(ref.nodeId);
                    if (src != null && "random_value".equals(src.type)) {
                        warnings.add("Link " + ref.nodeId + "." + ref.portName + " -> " + n.id + "."
                                + arg.getKey()
                                + ": random_value fills only one of float_out/int_out/vector_out depending on mode; "
                                + "other outputs are null at runtime.");
                    }
                }
            }
        }
        return warnings;
    }

    private static void validateEdge(List<String> errors, Map<String, PythonParser.ParsedNode> byId,
            Map<String, Supplier<? extends MeshNode>> registry, String consumerId, int consumerLine,
            PythonParser.NodeReference ref, InputPort targetInput) {
        PythonParser.ParsedNode sourceNode = byId.get(ref.nodeId);
        if (sourceNode == null) {
            errors.add(LINE + consumerLine + ": Edge to '" + consumerId + "': unknown source node '" + ref.nodeId + "'");
            return;
        }
        Supplier<? extends MeshNode> sourceSupplier = registry.get(sourceNode.type);
        if (sourceSupplier == null) {
            errors.add(LINE + consumerLine + ": Edge from '" + ref.nodeId + "': unknown source node type '" + sourceNode.type + "'");
            return;
        }
        MeshNode sourceInstance = sourceSupplier.get();
        OutputPort out = findOutput(sourceInstance.schema(), ref.portName);
        if (out == null) {
            List<String> validOutputs = sourceInstance.schema().outputs().stream().map(p -> p.name).toList();
            errors.add(LINE + consumerLine + NODE + ref.nodeId + "' has no output port '" + ref.portName + "' (used from '"
                    + consumerId + "'). Valid outputs: " + String.join(PORT_LIST_SEPARATOR, validOutputs));
            return;
        }
        if (!portTypesCompatible(out.type, targetInput.type)) {
            errors.add(LINE + consumerLine + ": Type mismatch " + ref.nodeId + "." + ref.portName + " (" + out.type + ") -> "
                    + consumerId + "." + targetInput.name + " (" + targetInput.type + ")");
        }
    }

    private static boolean portTypesCompatible(PortType from, PortType to) {
        if (from == to) {
            return true;
        }
        if ((from == PortType.FLOAT && to == PortType.INT)
                || (from == PortType.INT && to == PortType.FLOAT)) {
            return true;
        }
        return false;
    }

    private static InputPort findInput(MeshNodeSchema schema, String name) {
        for (InputPort p : schema.inputs()) {
            if (p.name.equals(name)) {
                return p;
            }
        }
        return null;
    }

    private static OutputPort findOutput(MeshNodeSchema schema, String name) {
        for (OutputPort p : schema.outputs()) {
            if (p.name.equals(name)) {
                return p;
            }
        }
        return null;
    }

    /** Returns the closest matching type name, or null if none within edit distance 3. */
    static String findClosestType(String unknown, Collection<String> knownTypes) {
        String best = null;
        int bestDist = SUGGESTION_EDIT_DISTANCE_LIMIT; // threshold: only suggest if distance ≤ 3
        for (String known : knownTypes) {
            int d = editDistance(unknown, known);
            if (d < bestDist) {
                bestDist = d;
                best = known;
            }
        }
        return best;
    }

    private static int editDistance(String a, String b) {
        int m = a.length(), n = b.length();
        int[] prev = new int[n + 1];
        int[] curr = new int[n + 1];
        for (int j = 0; j <= n; j++) prev[j] = j;
        for (int i = 1; i <= m; i++) {
            curr[0] = i;
            for (int j = 1; j <= n; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev; prev = curr; curr = tmp;
        }
        return prev[n];
    }
}
