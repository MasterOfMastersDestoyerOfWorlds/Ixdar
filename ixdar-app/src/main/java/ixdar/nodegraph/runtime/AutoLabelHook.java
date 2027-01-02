package ixdar.nodegraph.runtime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.BoolField;

/**
 * Labels geometry with DSL names, called by {@link NodeGraphRuntime} after each evaluation: a node's
 * {@code generated} faces under its name, and every top-level statement's object under its name.
 */
public final class AutoLabelHook {
    public static final String GENERATED = "generated";
    public static final String GEOMETRY = "geometry";

    private AutoLabelHook() {}

    /**
     * Merges the node's per-face {@code generated} mask under label name {@code lhs} into the
     * geometry bundle's face labels. No-op when the node lacks that output pair, when the mask is
     * empty or all-false, or when the output mesh is empty.
     *
     * @param node node that just finished evaluating
     * @param ctx its evaluation context (read outputs / write merged geometry)
     * @param lhs DSL left-hand-side variable name to label with; empty/null skips
     */
    public static void applyIfApplicable(MeshNode node, NodeContext ctx, String lhs) {
        if (lhs == null || lhs.isEmpty()) {
            return;
        }
        boolean hasGenerated = false;
        boolean hasGeometry = false;
        for (OutputPort p : node.outputs()) {
            if (p.type == PortType.BOOLEAN && GENERATED.equals(p.name)) {
                hasGenerated = true;
            } else if (p.type == PortType.GEOMETRY_BUNDLE && GEOMETRY.equals(p.name)) {
                hasGeometry = true;
            }
        }
        if (!hasGenerated || !hasGeometry) {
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

        MeshLabels labels = MeshLabels.editable(outBundle);
        long[] bits = MeshLabels.bitsFor(mesh.faceIdBound());
        int held = labels.indexOf(lhs);
        if (held >= 0) {
            bits = labels.bits(held);
        }
        for (int activeFace = 0; activeFace < Math.min(mesh.faceCount(), generated.length()); activeFace++) {
            if (generated.get(activeFace)) {
                MeshLabels.set(bits, mesh.faceIdAt(activeFace));
            }
        }
        labels.put(lhs, bits);
        ctx.setOutput(GEOMETRY, outBundle.withSlot(MeshLabels.SLOT, labels));
    }

    /**
     * Labels a top-level statement's geometry with its DSL name: every face when it is a new mesh of
     * at most one other object (a placed copy), else only faces no object label covers.
     *
     * @param record the statement that just finished, whose geometry outputs are relabelled
     * @param root   the run's root scope; statements declared directly in it are the file's objects
     */
    public static void labelStatementObject(GraphNodeContext record, GraphNodeContext root) {
        String name = record.nodeAssignmentId();
        if (record.parent != root || name == null || name.isEmpty()) {
            return;
        }
        Set<String> statements = new HashSet<>();
        for (GraphNodeContext statement : root.declared) {
            statements.add(statement.nodeAssignmentId());
        }
        Map<GeometryBundle, GeometryBundle> relabelled = new IdentityHashMap<>();
        for (Map.Entry<String, Object> output : List.copyOf(record.getOutputsSnapshot().entrySet())) {
            if (!(output.getValue() instanceof GeometryBundle bundle)) {
                continue;
            }
            if (relabelled.containsKey(bundle)) {
                record.setOutput(output.getKey(), relabelled.get(bundle));
                continue;
            }
            relabelled.put(bundle, bundle);
            Set<String> objectNames = new HashSet<>();
            boolean everyPartNamed = true;
            for (GeometryBundle part : bundle.joinParts()) {
                MeshLabels partLabels = MeshLabels.stored(part);
                boolean partNamed = false;
                for (String label : partLabels == null ? List.<String>of() : partLabels.names) {
                    if (statements.contains(label)) {
                        objectNames.add(label);
                        partNamed = true;
                    }
                }
                everyPartNamed &= partNamed;
            }
            if (everyPartNamed && objectNames.size() > 1 || bundle.mesh() == null) {
                continue;
            }
            MeshTopology mesh = bundle.mesh();
            MeshLabels labels = MeshLabels.editable(bundle);
            objectNames.retainAll(labels.names);
            boolean passedThrough = false;
            boolean unchanged = false;
            for (Object value : record.getInputsSnapshot().values()) {
                if (value instanceof GeometryBundle input
                        && input.joinParts().get(0) == input && input.mesh() == mesh) {
                    passedThrough = true;
                    unchanged |= input.slots().get(MeshLabels.SLOT) == bundle.slots().get(MeshLabels.SLOT);
                }
            }
            if (unchanged && !objectNames.isEmpty()) {
                continue;
            }
            boolean onePart = objectNames.size() <= 1 && !(passedThrough && objectNames.size() == 1);
            List<Integer> objects = new ArrayList<>();
            for (String object : onePart ? Set.<String>of() : objectNames) {
                objects.add(labels.indexOf(object));
            }
            long[] own = objects.isEmpty() ? null : MeshLabels.bitsFor(labels.faceIdBound);
            boolean claimed = objects.isEmpty() && mesh.faceCount() > 0;
            for (int activeFace = 0; own != null && activeFace < mesh.faceCount(); activeFace++) {
                int faceId = mesh.faceIdAt(activeFace);
                boolean covered = false;
                for (int object = 0; object < objects.size() && !covered; object++) {
                    covered = labels.contains(objects.get(object), faceId);
                }
                if (!covered) {
                    MeshLabels.set(own, faceId);
                    claimed = true;
                }
            }
            if (!claimed) {
                continue;
            }
            if (onePart) {
                objectNames.forEach(labels::remove);
            } else if (labels.indexOf(name) >= 0) {
                long[] held = labels.bits(labels.indexOf(name));
                for (int word = 0; word < Math.min(own.length, held.length); word++) {
                    own[word] |= held[word];
                }
            }
            if (own == null) {
                labels.putEveryFace(name);
            } else {
                labels.put(name, own);
            }
            relabelled.put(bundle, bundle.withSlot(MeshLabels.SLOT, labels));
            record.setOutput(output.getKey(), relabelled.get(bundle));
        }
    }
}
