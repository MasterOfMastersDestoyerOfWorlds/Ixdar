package ixdar.nodegraph.runtime;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;

/**
 * One evaluated node of a {@link NodeGraphRuntime} run and the {@link NodeContext} it evaluated
 * through: its path, type, instance, input and output bags, wall time, peak heap and, for a group
 * call, the body nodes it evaluated. The records form the run's node tree.
 */
public class GraphNodeContext implements NodeContext {

    public static final String PATH_SEPARATOR = "/";

    /** The running graph's failure list {@link #reportFailure} adds to, or null to throw. */
    public List<String> deferredFailures;

    /** Call-site ids from the top level down, joined with {@link #PATH_SEPARATOR}; empty for the root. */
    public String path = "";

    /** Registered node id or group name this statement called; {@code "graph"} for the root. */
    public String type = "graph";

    /**
     * The node this record evaluates, built with the record: a {@link NodeGroup} for a group
     * call, DSL or compiled; {@code null} for the root.
     */
    public MeshNode node;

    /** The source line of the statement this record was declared from, 0 when built in Java. */
    public int sourceLine;

    /** The record whose scope holds this one; {@code null} for the root. */
    public GraphNodeContext parent;

    /**
     * The records of the scope this record opens, a group's body or the program for the root, in
     * declaration order and evaluated or not; {@link #children} holds the evaluated ones.
     */
    public final List<GraphNodeContext> declared = new ArrayList<>();

    /**
     * Each input's source by port: the source record when wired, its port in
     * {@link #inputSourcePorts} (a group parameter: the enclosing call and the parameter's name),
     * else the literal value. Set when the graph is built; an override replaces it on evaluation.
     */
    public final Map<String, Object> inputSources = new HashMap<>();

    /** The source port of each wired input in {@link #inputSources}. */
    public final Map<String, String> inputSourcePorts = new HashMap<>();

    /**
     * For a group call, each output its body wires, keyed and valued as {@link #inputSources}:
     * a body record, the call itself for a parameter, or a literal.
     */
    public final Map<String, Object> outputWires = new LinkedHashMap<>();

    /** The source port of each wired output in {@link #outputWires}. */
    public final Map<String, String> outputWirePorts = new LinkedHashMap<>();

    /**
     * For a group call, where each output read so far came from, valued as {@link #inputSources};
     * an output a compiled group's evaluate computed holds the list of the wired outputs' sources.
     */
    public final Map<String, Object> outputSources = new LinkedHashMap<>();

    /**
     * The source port of each wired output in {@link #outputSources}; a computed output holds
     * the list of its sources' ports, {@code null} for a literal.
     */
    public final Map<String, Object> outputSourcePorts = new LinkedHashMap<>();

    /** Body records in evaluation order. */
    public final List<GraphNodeContext> children = new ArrayList<>();

    /** Evaluated body records by id. */
    public final Map<String, GraphNodeContext> childrenById = new HashMap<>();

    /** Wall time spent evaluating this node, children included, in nanoseconds. */
    public long elapsedNanos;

    /** Peak used heap observed while this node or any of its children ran. */
    public long peakHeapBytes;

    /** Values the graph's host bound for scene-bound input nodes, shared by every record of a run. */
    public Map<String, Object> graphInputs = Map.of();

    /** On the root, the folder of the DSL file the run was read from; null for text and below the root. */
    public Path folder;

    /** Allocated only on the root while running nodes that request scratch space. */
    Map<Class<?>, Object> workspaces;

    private final Map<String, Object> inputs = new LinkedHashMap<>();
    private final Map<String, Object> outputs = new HashMap<>();
    private final Set<String> releasedOutputs = new HashSet<>();
    private String nodeAssignmentId;

    /**
     * The included file this record's group was defined in.
     *
     * @return the file as the root file's folder spells it, or {@code null} when this is not a
     *         call of a group from an included file
     */
    public String includedFrom() {
        return node instanceof NodeGroup call ? call.sourceFile : null;
    }

    /**
     * Adds the failure to the running graph's list, which the runtime throws once every
     * statement has run, led by {@link #location()} so it names the statement whatever the node says.
     *
     * @param failure what failed, naming the offending input
     * @throws IllegalArgumentException when no graph run collects failures for this context
     */
    @Override
    public void reportFailure(String failure) {
        if (deferredFailures == null) {
            throw new IllegalArgumentException(failure);
        }
        deferredFailures.add(location() + ": " + failure);
    }

    /**
     * Where this record's statement stands: the def calls it ran inside, outermost first, then
     * its assignment id and node id, then the source line and the included file where known.
     *
     * @return e.g. {@code in a (lancet), pos = input_position (line 12 of lib/lancet.dsl)}
     */
    public String location() {
        StringBuilder text = new StringBuilder();
        List<GraphNodeContext> calls = new ArrayList<>();
        for (GraphNodeContext call = parent; call != null && call.parent != null; call = call.parent) {
            calls.add(0, call);
        }
        for (GraphNodeContext call : calls) {
            text.append("in ").append(call.nodeAssignmentId).append(" (").append(call.type).append("), ");
        }
        text.append(nodeAssignmentId).append(" = ").append(type);
        if (sourceLine > 0) {
            text.append(" (line ").append(sourceLine);
            GraphNodeContext scope = parent;
            while (scope != null && scope.includedFrom() == null) {
                scope = scope.parent;
            }
            if (scope != null) {
                text.append(" of ").append(scope.includedFrom());
            }
            text.append(')');
        }
        return text.toString();
    }

    /**
     * Wires an input of this record to a literal, as {@code port=value} does in DSL source.
     *
     * @param port    input port name
     * @param literal the value the port takes
     * @return this record, for chaining
     */
    public GraphNodeContext input(String port, Object literal) {
        inputSources.put(port, literal);
        inputSourcePorts.remove(port);
        return this;
    }

    /**
     * Wires an input of this record to an output of an earlier record, or to a parameter of a
     * group call enclosing it, as {@code port=source.sourcePort} does in DSL source.
     *
     * @param port       input port name
     * @param source     the earlier record, or the enclosing call whose parameter is read
     * @param sourcePort output port of the source, or the parameter's name
     * @return this record, for chaining
     */
    public GraphNodeContext input(String port, GraphNodeContext source, String sourcePort) {
        inputSources.put(port, source);
        inputSourcePorts.put(port, sourcePort);
        return this;
    }

    /**
     * Find the record directly wired to an input, independent of evaluation and output release.
     *
     * @param port input port name
     * @return the source record, or null for a literal or an unwired input
     */
    public GraphNodeContext inputSource(String port) {
        return inputSources.get(port) instanceof GraphNodeContext source ? source : null;
    }

    /**
     * Resolve a wire only when its producer declares the requested output.
     * @param port input port name
     * @param output expected output declaration
     * @return the connected producer or null for any other wiring
     */
    public GraphNodeContext inputSource(String port, OutputPort output) {
        GraphNodeContext source = inputSource(port);
        return source != null && source.node != null && output.name.equals(inputSourcePorts.get(port))
                && source.node.outputs().contains(output) ? source : null;
    }

    /**
     * Sets the DSL left-hand-side variable name of the node about to evaluate.
     *
     * @param id LHS identifier (e.g. {@code "thumb_attach"}); may be null
     */
    public void setNodeAssignmentId(String id) {
        this.nodeAssignmentId = id;
    }

    /**
     * {@inheritDoc}.
     *
     * @return DSL left-hand-side variable name, or null
     */
    @Override
    public String nodeAssignmentId() {
        return nodeAssignmentId;
    }

    /**
     * Stores a resolved input value for the named input port. Called by the
     * runtime before {@code evaluate}.
     *
     * @param portName input port name
     * @param value    resolved value (literal, upstream output, or override)
     */
    public void setInputValue(String portName, Object value) {
        inputs.put(portName, value);
    }

    /**
     * Untyped read of the input bag.
     *
     * @param name input port name
     * @return raw value, or null if not present
     */
    @Override
    public Object getInputValue(String name) {
        Object value = inputs.get(name);
        if (value != null || !NodeGraphRuntime.LIST_INPUTS.containsKey(type)) return value;
        InputPort port = NodeGraphRuntime.LIST_INPUTS.get(type).get(name);
        if (port == null || !inputs.containsKey(name + "[0]")) return null;
        List<Object> items = new ArrayList<>();
        for (int i = 0; ; i++) {
            String key = name + "[" + i + "]";
            if (!inputs.containsKey(key)) break;
            items.add(inputs.get(key));
        }
        port.validate(items);
        return items;
    }

    /**
     * Read-only view of the resolved inputs, in the order they were set.
     *
     * @return the input bag
     */
    public Map<String, Object> getInputsSnapshot() {
        return Collections.unmodifiableMap(inputs);
    }

    /**
     * {@inheritDoc}.
     *
     * @param name binding name
     * @return the value the runtime's host bound, or {@code null}
     */
    @Override
    public Object graphInput(String name) {
        return graphInputs.get(name);
    }

    /**
     * {@inheritDoc}.
     *
     * @return the defining module’s folder, or {@code null} for a graph built from text
     */
    @Override
    public Path sourceFolder() {
        GraphNodeContext root = this;
        NodeGroup owner = null;
        while (root.parent != null) {
            if (owner == null && root.node instanceof NodeGroup group) owner = group;
            root = root.parent;
        }
        if (owner != null && owner.sourceFile != null && root.folder != null) {
            return root.folder.resolve(owner.sourceFile).normalize().getParent();
        }
        return root.folder;
    }

    /** {@inheritDoc} */
    @Override
    public <T> T evaluationWorkspace(Class<T> type, Supplier<T> create) {
        if (parent != null) {
            return parent.evaluationWorkspace(type, create);
        }
        if (workspaces == null) {
            workspaces = new HashMap<>();
        }
        return type.cast(workspaces.computeIfAbsent(type, key -> create.get()));
    }

    /**
     * Type-safe read of the input bag.
     *
     * @param <T>      requested type
     * @param portName input port name
     * @param type     class object for the requested type
     * @return value cast to {@code T}, or null when absent or incompatible
     */
    @Override
    public <T> T getInput(String portName, Class<T> type) {
        Object val = getInputValue(portName);
        if (val != null && type.isAssignableFrom(val.getClass())) {
            return type.cast(val);
        }
        return null;
    }

    /**
     * Writes an output value for the named output port.
     *
     * @param portName output port name
     * @param value    value to publish (may be null)
     */
    @Override
    public void setOutput(String portName, Object value) {
        outputs.put(portName, value);
    }

    /**
     * Drops an output every reader has read, so the run stops holding it; the port then reads as
     * released rather than as never written.
     *
     * @param portName output port name
     */
    public void releaseOutput(String portName) {
        outputs.remove(portName);
        releasedOutputs.add(portName);
    }

    /**
     * Whether the run dropped an output after its last reader ran.
     *
     * @param portName output port name
     * @return true once {@link #releaseOutput} dropped it
     */
    public boolean isReleased(String portName) {
        return releasedOutputs.contains(portName);
    }

    /**
     * Drops an input this record has finished reading, while it still holds the value the
     * upstream output released.
     *
     * @param portName input port name
     * @param value    the released value
     */
    public void forgetInput(String portName, Object value) {
        if (inputs.get(portName) == value) {
            inputs.remove(portName);
        }
    }

    /**
     * Untyped read of the output bag (used by the runtime when wiring downstream
     * nodes).
     *
     * @param portName output port name
     * @return raw value, or null if not present
     */
    public Object getOutput(String portName) {
        return outputs.get(portName);
    }

    /**
     * Whether the output bag holds the port, even with a {@code null} value.
     *
     * @param portName output port name
     * @return true once the port was written
     */
    public boolean hasOutput(String portName) {
        return outputs.containsKey(portName);
    }

    /**
     * For runtime introspection (e.g. the meshes still alive after evaluate).
     *
     * @return read-only view of the output bag
     */
    public Map<String, Object> getOutputsSnapshot() {
        return Collections.unmodifiableMap(outputs);
    }

    /**
     * Type-safe read of the output bag.
     *
     * @param <T>  requested type
     * @param name output port name
     * @param type class object for the requested type
     * @return value cast to {@code T}, or null when absent or incompatible
     */
    @Override
    public <T> T getOutput(String name, Class<T> type) {
        Object val = outputs.get(name);
        if (val != null && type.isAssignableFrom(val.getClass())) {
            return type.cast(val);
        }
        return null;
    }

    /**
     * Wall time of this node in whole milliseconds.
     *
     * @return elapsed milliseconds, children included
     */
    public long elapsedMs() {
        return elapsedNanos / NodeGraphRuntime.NANOS_PER_MILLI;
    }

    /**
     * This record and every record below it, depth first in evaluation order.
     *
     * @return the flattened subtree, this record first
     */
    public List<GraphNodeContext> subtree() {
        List<GraphNodeContext> out = new ArrayList<>();
        List<GraphNodeContext> stack = new ArrayList<>();
        stack.add(this);
        while (!stack.isEmpty()) {
            GraphNodeContext record = stack.remove(stack.size() - 1);
            out.add(record);
            for (int index = record.children.size() - 1; index >= 0; index--) {
                stack.add(record.children.get(index));
            }
        }
        return out;
    }

    /**
     * Walk incoming wires and group bodies once even when several ports share a source.
     * @param includeGroups expand group bodies and consumers in enclosing groups
     * @return contributing statements in traversal order
     */
    public List<GraphNodeContext> contributors(boolean includeGroups) {
        List<GraphNodeContext> queue = new ArrayList<>();
        Set<GraphNodeContext> seen = new HashSet<>();
        queue.add(this);
        seen.add(this);
        for (int index = 0; index < queue.size(); index++) {
            GraphNodeContext statement = queue.get(index);
            for (String port : statement.inputSources.keySet()) {
                GraphNodeContext source = statement.inputSource(port);
                if (source != null && seen.add(source)) {
                    queue.add(source);
                }
            }
            if (!includeGroups) {
                continue;
            }
            for (GraphNodeContext child : statement.declared) {
                if (seen.add(child)) {
                    queue.add(child);
                }
            }
        }
        if (!includeGroups) {
            return queue;
        }
        for (GraphNodeContext scope = this; scope.parent != null; scope = scope.parent) {
            Set<GraphNodeContext> branch = new HashSet<>();
            branch.add(scope);
            for (GraphNodeContext sibling : scope.parent.declared) {
                if (sibling.inputSources.values().stream().anyMatch(branch::contains)) {
                    branch.add(sibling);
                    if (seen.add(sibling)) {
                        queue.add(sibling);
                    }
                }
            }
            if (seen.add(scope.parent)) {
                queue.add(scope.parent);
            }
        }
        return queue;
    }

    /**
     * The statement this one's chain of single-source steps starts from: while a statement reads
     * exactly one other statement of its own scope, step back to that one.
     *
     * @return the chain's first statement, this one when it reads none or several
     */
    public GraphNodeContext chainBase() {
        GraphNodeContext base = this;
        int scopeSize = parent == null ? 0 : parent.declared.size();
        for (int step = 0; step < scopeSize; step++) {
            List<GraphNodeContext> sources = new ArrayList<>();
            for (String port : base.inputSources.keySet()) {
                GraphNodeContext from = base.inputSource(port);
                if (from != null && from.parent == parent && !sources.contains(from)) {
                    sources.add(from);
                }
            }
            if (sources.size() != 1) {
                break;
            }
            base = sources.get(0);
        }
        return base;
    }

    /**
     * The latest statement declared directly in this scope with an output named one of
     * {@code ports}.
     *
     * @param ports the output names looked for
     * @return that statement, or null when none has one
     */
    public GraphNodeContext lastDeclaredWithOutput(Collection<String> ports) {
        for (int index = declared.size() - 1; index >= 0; index--) {
            GraphNodeContext statement = declared.get(index);
            for (OutputPort port : statement.node.outputs()) {
                if (ports.contains(port.name)) {
                    return statement;
                }
            }
        }
        return null;
    }
}
