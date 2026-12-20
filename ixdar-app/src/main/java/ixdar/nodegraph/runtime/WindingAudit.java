package ixdar.nodegraph.runtime;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.transform.TransformGeometryNode;

/**
 * The nodes of a DSL run whose output holds more inside-out shells, unoriented edges or folded
 * faces than their inputs, and the mirroring transforms on named lines that hide such winding.
 */
public final class WindingAudit {

    public static final String SOURCE_LINE_SEPARATOR = ":";

    public static final int INWARD_SHELLS = 0;

    public static final int UNORIENTED_EDGES = 1;

    public static final int FOLDED_FACES = 2;

    /** Nodes that introduced inward shells, unoriented edges or folded faces, in evaluation order. */
    public final List<GraphNodeContext> origins = new ArrayList<>();

    /** {@link #windingOf} each origin's inputs. */
    public final List<int[]> originInputWinding = new ArrayList<>();

    /** {@link #windingOf} each origin's outputs. */
    public final List<int[]> originOutputWinding = new ArrayList<>();

    /** Mirroring transforms on the named lines, in evaluation order. */
    public final List<GraphNodeContext> mirrors = new ArrayList<>();

    /** The scale each mirror applied. */
    public final List<Vector3Value> mirrorScales = new ArrayList<>();

    /** Inward shells of the output when that mirror alone is undone (its scale made positive). */
    public final List<Integer> outputInwardShellsUnmirrored = new ArrayList<>();

    /** {@link #windingOf} the audited output. */
    public int[] outputWinding = new int[FOLDED_FACES + 1];

    /** The analysis of every mesh read, by identity, so a mesh passed through is analysed once. */
    private final Map<MeshTopology, MeshTopologyAnalysis> analyses = new IdentityHashMap<>();

    /**
     * Runs a DSL keeping every intermediate, walks back from the output through inputs still
     * carrying a fault to the nodes that introduced it (every node, in order, when that finds none),
     * then reruns once per named mirror undone.
     *
     * @param graph       a fresh runtime of the DSL on each call
     * @param rootName    the DSL file's name, which statements of its own top level and groups carry
     * @param node        the statement whose output is audited, empty for the last
     * @param port        that statement's output port
     * @param mirrorLines {@code file:line} of transforms to try undone, the file spelled from the
     *                    DSL's folder with forward slashes as {@link GraphNodeContext#includedFrom} does
     * @throws Exception when the graph fails
     */
    public void audit(Supplier<NodeGraphRuntime> graph, String rootName, String node, String port,
            Collection<String> mirrorLines) throws Exception {
        NodeGraphRuntime run = graph.get();
        run.keepIntermediates = true;
        String target = node == null || node.isEmpty() ? run.lastId() : node;
        Object output = run.executeGraphResult(target, port, Map.of());
        outputWinding = windingOf(List.of(output));
        List<GraphNodeContext> records = new ArrayList<>();
        Map<Object, GraphNodeContext> producers = new IdentityHashMap<>();
        for (GraphNodeContext record : run.treeRecords()) {
            if (record.node instanceof NodeGroup) {
                continue;
            }
            records.add(record);
            for (Object value : record.getOutputsSnapshot().values()) {
                producers.put(value, record);
            }
            String sourceFile = rootName;
            for (GraphNodeContext scope = record.parent; scope != null; scope = scope.parent) {
                if (scope.includedFrom() != null) {
                    sourceFile = scope.includedFrom();
                    break;
                }
            }
            if (record.node instanceof TransformGeometryNode
                    && mirrorLines.contains(sourceFile + SOURCE_LINE_SEPARATOR + record.sourceLine)
                    && record.getInputValue(TransformGeometryNode.SCALE.name) instanceof Vector3Value scale
                    && scale.x() * scale.y() * scale.z() < 0) {
                mirrors.add(record);
                mirrorScales.add(scale);
            }
        }
        Set<GraphNodeContext> lineage = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<GraphNodeContext> pending = new ArrayDeque<>();
        if (producers.containsKey(output)) {
            pending.push(producers.get(output));
        } else {
            lineage.addAll(records);
        }
        while (!pending.isEmpty()) {
            GraphNodeContext record = pending.pop();
            if (!lineage.add(record)) {
                continue;
            }
            for (Object value : record.getInputsSnapshot().values()) {
                int[] carried = windingOf(List.of(value));
                if (producers.containsKey(value)
                        && carried[INWARD_SHELLS] + carried[UNORIENTED_EDGES] + carried[FOLDED_FACES] > 0) {
                    pending.push(producers.get(value));
                }
            }
        }
        for (GraphNodeContext record : records) {
            if (lineage.contains(record)) {
                addIfOrigin(record);
            }
        }
        for (int record = 0; origins.isEmpty() && record < records.size(); record++) {
            if (addIfOrigin(records.get(record))) {
                records.subList(record + 1, records.size()).forEach(this::addIfOrigin);
            }
        }
        for (int mirror = 0; mirror < mirrors.size(); mirror++) {
            Vector3Value scale = mirrorScales.get(mirror);
            Object result = graph.get().executeGraphResult(target, port, Map.of(
                    mirrors.get(mirror).path + NodeGraphRuntime.PORT_SEPARATOR + TransformGeometryNode.SCALE.name,
                    new Vector3Value(Math.abs(scale.x()), Math.abs(scale.y()), Math.abs(scale.z()))));
            outputInwardShellsUnmirrored.add(windingOf(List.of(result))[INWARD_SHELLS]);
        }
    }

    /**
     * Records a node as an origin when its outputs hold inward shells, unoriented edges or folded
     * faces and its inputs none of that kind: a node passing on, moving, copying or joining such
     * geometry is not one.
     *
     * @param record an evaluated record whose inputs and outputs are still held
     * @return whether the record was added to {@link #origins}
     */
    public boolean addIfOrigin(GraphNodeContext record) {
        int[] in = windingOf(record.getInputsSnapshot().values());
        int[] out = windingOf(record.getOutputsSnapshot().values());
        boolean introduced = false;
        for (int kind = 0; kind < out.length; kind++) {
            introduced |= in[kind] == 0 && out[kind] > 0;
        }
        if (!introduced) {
            return false;
        }
        origins.add(record);
        originInputWinding.add(in);
        originOutputWinding.add(out);
        return true;
    }

    /**
     * Inward shells, unoriented edges and folded faces summed over the distinct meshes among some
     * port values.
     *
     * @param values port values; bundles and meshes count, anything else is skipped
     * @return the counts at {@link #INWARD_SHELLS}, {@link #UNORIENTED_EDGES}, {@link #FOLDED_FACES}
     */
    public int[] windingOf(Collection<?> values) {
        int[] winding = new int[FOLDED_FACES + 1];
        Map<MeshTopology, Boolean> seen = new IdentityHashMap<>();
        for (Object value : values) {
            MeshTopology mesh = value instanceof GeometryBundle bundle ? bundle.mesh()
                    : value instanceof MeshTopology direct ? direct : null;
            if (mesh == null || mesh.faceCount() == 0 || seen.put(mesh, Boolean.TRUE) != null) {
                continue;
            }
            MeshTopologyAnalysis analysis = analyses.computeIfAbsent(mesh, unused -> {
                MeshTopologyAnalysis fresh = new MeshTopologyAnalysis();
                fresh.duplicateTolerance = 0;
                fresh.analyze(mesh);
                return fresh;
            });
            winding[INWARD_SHELLS] += analysis.inwardShellCount();
            winding[UNORIENTED_EDGES] += analysis.unorientedEdgeCount;
            winding[FOLDED_FACES] += analysis.foldedFaceCount();
        }
        return winding;
    }
}
