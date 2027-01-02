package ixdar.nodegraph.nodes.modifier;

import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;

/**
 * Bridges two boundary edge loops with quad faces.
 * <p>
 * Finds boundary vertices belonging to each labelled group, orders them
 * into loops by walking boundary half-edges, then connects corresponding
 * vertices with quads. Both loops must have the same vertex count.
 * <p>
 * Optionally creates intermediate interpolation rings for smoother transitions.
 */
@MeshNodeAnnotation(id = "bridge_edge_loops", category = NodeCategory.MODIFIERS)
public class BridgeEdgeLoopsNode implements MeshNode {
    public static final String BRIDGE_EDGE_LOOPS_LABEL = "bridge_edge_loops: label '";
    public static final String NOT_FOUND = "' not found";

    public static final InputPort GEOMETRY = InputPort.manifoldGeometry("geometry");
    public static final InputPort LOOP_A_LABEL = new InputPort("loop_a_label", PortType.STRING, "");
    public static final InputPort LOOP_B_LABEL = new InputPort("loop_b_label", PortType.STRING, "");
    public static final InputPort SEGMENTS = new InputPort("segments", PortType.INT, 1, 1f, 32f);
    public static final InputPort TWIST = new InputPort("twist", PortType.INT, 0, -32f, 32f);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, LOOP_A_LABEL, LOOP_B_LABEL, SEGMENTS, TWIST);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Connects two labelled boundary edge loops of equal vertex count with quad faces, with optional intermediate interpolation rings for smoother transitions.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input/output. Two labelled boundary loops of EQUAL vertex count are bridged with quads. For unequal counts use adaptive_bridge_loops.",
                LOOP_A_LABEL.name, "Label identifying the first boundary loop.",
                LOOP_B_LABEL.name, "Label identifying the second boundary loop.",
                SEGMENTS.name, "Number of intermediate interpolation rings. 0 = direct bridge; higher = smoother.",
                TWIST.name, "Rotation offset (radians) around the bridge axis when pairing vertices."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class), GeometryBundle.empty());
        MeshTopology meshTopo = base.mesh();
        if (meshTopo == null) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }

        String labelA = ctx.getInput(LOOP_A_LABEL.name, String.class);
        String labelB = ctx.getInput(LOOP_B_LABEL.name, String.class);
        if (labelA == null || labelA.isBlank() || labelB == null || labelB.isBlank()) {
            throw new IllegalArgumentException("bridge_edge_loops: both loop_a_label and loop_b_label are required");
        }

        MeshLabels labels = MeshLabels.of(base);
        if (labels == null || !labels.fits(meshTopo)) {
            throw new IllegalArgumentException("bridge_edge_loops: geometry has no labels");
        }
        HalfEdgeMesh mesh = (HalfEdgeMesh) meshTopo;
        List<Integer> loopA = AdaptiveBridgeLoopsNode.findBoundaryLoop(mesh,
                labels.requireVertexMask(labelA, meshTopo, BRIDGE_EDGE_LOOPS_LABEL + labelA + NOT_FOUND));
        List<Integer> loopB = AdaptiveBridgeLoopsNode.findBoundaryLoop(mesh,
                labels.requireVertexMask(labelB, meshTopo, BRIDGE_EDGE_LOOPS_LABEL + labelB + NOT_FOUND));

        if (loopA.size() != loopB.size()) {
            throw new IllegalArgumentException("bridge_edge_loops: loops must have same vertex count. "
                    + labelA + "=" + loopA.size() + ", " + labelB + "=" + loopB.size());
        }

        int twist = FieldBroadcast.intScalarOrDefault(ctx.getInput(TWIST.name, Number.class), 0);

        if (twist != 0) {
            int n = loopB.size();
            int shift = ((twist % n) + n) % n;
            List<Integer> rotated = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                rotated.add(loopB.get((i + shift) % n));
            }
            loopB = rotated;
        }

        int segments = Math.max(1, FieldBroadcast.intScalarOrDefault(ctx.getInput(SEGMENTS.name, Number.class), 1));
        AdaptiveBridgeLoopsNode.bridgeEqual(mesh, loopA, loopB, segments);
        mesh.computeNormals();
        ctx.setOutput(GEOMETRY.name, base.withMesh(mesh).withSlot(MeshLabels.SLOT,
                new MeshLabels(MeshLabels.stored(base), mesh.faceIdBound())));
    }
}
