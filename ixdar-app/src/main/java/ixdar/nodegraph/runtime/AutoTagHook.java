package ixdar.nodegraph.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.nodes.data.TagGeometryNode;

/**
 * Tags geometry with DSL names, called by {@link NodeGraphRuntime} after each evaluation: a node's
 * {@code generated} faces under its name, and every top-level statement's object under its name.
 */
public final class AutoTagHook {
    public static final String GENERATED = "generated";
    public static final String GEOMETRY = "geometry";

    private AutoTagHook() {}

    /**
     * Projects the node's per-face {@code generated} mask to a per-vertex mask
     * and merges it under tag name {@code lhs} into the geometry bundle's tags.
     * No-op when the node lacks that output pair, when the mask is empty or
     * all-false, or when the output mesh is empty.
     *
     * @param node node that just finished evaluating
     * @param ctx its evaluation context (read outputs / write merged geometry)
     * @param lhs DSL left-hand-side variable name to tag with; empty/null skips
     */
    public static void applyIfApplicable(MeshNode node, NodeContext ctx, String lhs) {
        if (lhs == null || lhs.isEmpty()) {
            return;
        }
        if (!hasGeneratedAndGeometryOutputs(node)) {
            return;
        }

        BoolField generated = ctx.getOutput(GENERATED, BoolField.class);
        if (generated == null || generated.length() == 0) {
            return;
        }
        GeometryBundle outBundle = ctx.getOutput(GEOMETRY, GeometryBundle.class);
        if (outBundle == null) {
            return;
        }
        MeshTopology mesh = outBundle.mesh();
        if (mesh == null || mesh.vertexCount() == 0 || mesh.faceCount() == 0) {
            return;
        }

        boolean any = false;
        for (int i = 0; i < generated.length(); i++) {
            if (generated.get(i)) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }

        boolean[] vertexMask = faceToVertexMask(mesh, generated);
        Map<String, boolean[]> mergedTags = mergeTag(outBundle, lhs, vertexMask);
        ctx.setOutput(GEOMETRY, outBundle.withSlot(TagGeometryNode.TAGS_SLOT, mergedTags));
    }

    /**
     * Tags a top-level statement's geometry with its DSL name: all of it when it is a new mesh of at
     * most one other object (a placed copy), else only vertices no object tag covers.
     *
     * @param record the statement that just finished, whose geometry outputs are retagged
     * @param root   the run's root scope; statements declared directly in it are the file's objects
     */
    public static void tagStatementObject(GraphNodeContext record, GraphNodeContext root) {
        String name = record.nodeAssignmentId();
        if (record.parent != root || name == null || name.isEmpty()) {
            return;
        }
        Set<String> statements = new HashSet<>();
        for (GraphNodeContext statement : root.declared) {
            statements.add(statement.nodeAssignmentId());
        }
        Map<GeometryBundle, GeometryBundle> retagged = new IdentityHashMap<>();
        for (Map.Entry<String, Object> output : List.copyOf(record.getOutputsSnapshot().entrySet())) {
            if (!(output.getValue() instanceof GeometryBundle bundle)) {
                continue;
            }
            if (retagged.containsKey(bundle)) {
                record.setOutput(output.getKey(), retagged.get(bundle));
                continue;
            }
            retagged.put(bundle, bundle);
            Set<String> objectNames = new HashSet<>();
            boolean everyPartNamed = true;
            for (GeometryBundle part : bundle.joinParts()) {
                Map<String, boolean[]> tags = TagGeometryNode.getTags(part);
                boolean partNamed = false;
                for (String tag : tags == null ? Set.<String>of() : tags.keySet()) {
                    if (statements.contains(tag)) {
                        objectNames.add(tag);
                        partNamed = true;
                    }
                }
                everyPartNamed &= partNamed;
            }
            if (everyPartNamed && objectNames.size() > 1 || bundle.mesh() == null) {
                continue;
            }
            MeshTopology mesh = bundle.mesh();
            Map<String, boolean[]> tags = new HashMap<>();
            if (TagGeometryNode.getTags(bundle) != null) {
                tags.putAll(TagGeometryNode.getTags(bundle));
            }
            objectNames.retainAll(tags.keySet());
            boolean passedThrough = false;
            boolean unchanged = false;
            for (InputPort port : record.node == null ? List.<InputPort>of() : record.node.inputs()) {
                if (record.getInputValue(port.name) instanceof GeometryBundle input
                        && input.joinParts().get(0) == input && input.mesh() == mesh) {
                    passedThrough = true;
                    unchanged |= input.slots().get(TagGeometryNode.TAGS_SLOT)
                            == bundle.slots().get(TagGeometryNode.TAGS_SLOT);
                }
            }
            if (unchanged && !objectNames.isEmpty()) {
                continue;
            }
            boolean onePart = objectNames.size() <= 1 && !(passedThrough && objectNames.size() == 1);
            List<boolean[]> objects = new ArrayList<>();
            for (String object : onePart ? Set.<String>of() : objectNames) {
                objects.add(tags.get(object));
            }
            boolean[] own = new boolean[mesh.vertexIdBound()];
            boolean claimed = objects.isEmpty() && mesh.vertexCount() > 0;
            boolean dense = own.length == mesh.vertexCount();
            if (objects.isEmpty() && dense) {
                Arrays.fill(own, true);
            }
            for (int activeVertex = 0; !(objects.isEmpty() && dense) && activeVertex < mesh.vertexCount();
                    activeVertex++) {
                int vertexId = dense ? activeVertex : mesh.vertexIdAt(activeVertex);
                boolean covered = false;
                for (int object = 0; object < objects.size() && !covered; object++) {
                    covered = vertexId < objects.get(object).length && objects.get(object)[vertexId];
                }
                own[vertexId] = !covered;
                claimed |= !covered;
            }
            if (!claimed) {
                continue;
            }
            if (onePart) {
                tags.keySet().removeAll(objectNames);
            } else if (tags.get(name) != null) {
                boolean[] held = tags.get(name);
                for (int vertexId = 0; vertexId < Math.min(own.length, held.length); vertexId++) {
                    own[vertexId] |= held[vertexId];
                }
            }
            tags.put(name, own);
            retagged.put(bundle, bundle.withSlot(TagGeometryNode.TAGS_SLOT, tags));
            record.setOutput(output.getKey(), retagged.get(bundle));
        }
    }

    private static boolean hasGeneratedAndGeometryOutputs(MeshNode node) {
        boolean hasGenerated = false;
        boolean hasGeometry = false;
        for (OutputPort p : node.outputs()) {
            if (p.type == PortType.BOOLEAN && GENERATED.equals(p.name)) {
                hasGenerated = true;
            } else if (p.type == PortType.GEOMETRY_BUNDLE && GEOMETRY.equals(p.name)) {
                hasGeometry = true;
            }
        }
        return hasGenerated && hasGeometry;
    }

    private static boolean[] faceToVertexMask(MeshTopology mesh, BoolField faceMask) {
        int vCount = mesh.vertexCount();
        int fCount = mesh.faceCount();
        boolean[] vMask = new boolean[vCount];
        int limit = Math.min(fCount, faceMask.length());
        Map<Integer, Integer> vidToDense = buildVidToDense(mesh);
        for (int fi = 0; fi < limit; fi++) {
            if (!faceMask.get(fi)) {
                continue;
            }
            int fid = mesh.faceIdAt(fi);
            int fvc = mesh.faceVertexCount(fid);
            for (int k = 0; k < fvc; k++) {
                int vid = mesh.faceVertexAt(fid, k);
                Integer dense = vidToDense.get(vid);
                if (dense != null && dense < vCount) {
                    vMask[dense] = true;
                }
            }
        }
        return vMask;
    }

    private static Map<Integer, Integer> buildVidToDense(MeshTopology mesh) {
        Map<Integer, Integer> m = new HashMap<>();
        for (int i = 0; i < mesh.vertexCount(); i++) {
            m.put(mesh.vertexIdAt(i), i);
        }
        return m;
    }

    private static Map<String, boolean[]> mergeTag(
            GeometryBundle bundle, String tagName, boolean[] newVertexMask) {
        Map<String, boolean[]> prev = TagGeometryNode.getTags(bundle);
        Map<String, boolean[]> out = new HashMap<>();
        int vCount = newVertexMask.length;

        if (prev != null) {
            for (Map.Entry<String, boolean[]> e : prev.entrySet()) {
                boolean[] resized = resizeMask(e.getValue(), vCount);
                out.put(e.getKey(), resized);
            }
        }

        boolean[] existing = out.get(tagName);
        if (existing == null) {
            out.put(tagName, newVertexMask.clone());
        } else {
            for (int i = 0; i < vCount; i++) {
                if (newVertexMask[i]) {
                    existing[i] = true;
                }
            }
        }
        return out;
    }

    private static boolean[] resizeMask(boolean[] src, int vCount) {
        if (src.length == vCount) {
            return src.clone();
        }
        boolean[] dst = new boolean[vCount];
        int copy = Math.min(src.length, vCount);
        System.arraycopy(src, 0, dst, 0, copy);
        return dst;
    }
}
