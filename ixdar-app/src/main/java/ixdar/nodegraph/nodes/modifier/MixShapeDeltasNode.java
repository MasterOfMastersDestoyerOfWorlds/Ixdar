package ixdar.nodegraph.nodes.modifier;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.ShapeDeltas;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.platform.Platforms;

/** Blend sparse rest-space targets in name order, retaining only one packed sample per authored row. */
@MeshNodeAnnotation(id = "mix_shape_deltas", category = NodeCategory.MODIFIERS)
public final class MixShapeDeltasNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort TARGETS = new InputPort("targets", PortType.STRING, "");
    public static final InputPort PATH = new InputPort("path", PortType.STRING, "");
    public static final InputPort WEIGHTS = new InputPort("weights", PortType.STRING, "");
    public static final InputPort STRENGTH = new InputPort("strength", PortType.FLOAT, 1f);
    public static final InputPort MASK = new InputPort("mask", PortType.FLOAT, 1f);
    public static final OutputPort RESULT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);
    public static final OutputPort OFFSET = new OutputPort("offset", PortType.VECTOR3);
    public static final OutputPort TOPOLOGY = new OutputPort("topology", PortType.STRING);
    public static final OutputPort NAMES = new OutputPort("names", PortType.STRING);
    private static final int FIRST_AXIS = 2;
    private static final int MASK_COLUMN = FIRST_AXIS + PackedPoints.XYZ;
    private static final String ERROR = "mix_shape_deltas: ";
    private static final String EQUALS = "=";
    private static final String ROWS = "[;\\r\\n]+";

    private String cached;
    private String cachedHeader;
    private ShapeDeltas parsed;

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, TARGETS, PATH, WEIGHTS, STRENGTH, MASK);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(RESULT, OFFSET, TOPOLOGY, NAMES);
    }

    @Override
    public String description() {
        return "Add named identity, expression and corrective displacements to a common neutral mesh.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "Blend named keys from shape_delta or glTF POSITION targets in mesh units. Joint pivots stay separate.",
                NAMES.name, "Available shape keys in name order, separated by semicolons.",
                TARGETS.name, "Legacy text override. Topology header then name,index,dx,dy,dz[,mask] rows separated by semicolons or newlines. "
                        + "Group rows by name in ascending dense vertex order. Optional sample mask is in [0,1].",
                PATH.name, "Optional legacy UTF-8 override. Same relative path rules as load_mesh.",
                WEIGHTS.name, "Semicolon-separated name=weight pairs. Omitted names have zero weight. Negative weights are allowed.",
                STRENGTH.name, "Multiply the combined offsets by this animation control.",
                MASK.name, "Global or per-vertex region mask in [0,1].",
                OFFSET.name, "Combined displacement field in active vertex order.",
                TOPOLOGY.name, "Run with just geometry to obtain the header for the ordered face sizes and vertex indices.");
    }

    @Override
    public synchronized void evaluate(NodeContext ctx) {
        GeometryBundle base = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        if (base == null || base.mesh() == null) {
            throw new IllegalArgumentException(ERROR + "expected a neutral mesh");
        }
        var mesh = base.mesh();
        int count = mesh.vertexCount();
        String header = mesh.topologySignature();
        String text = ctx.getInput(TARGETS.name, String.class);
        String path = ctx.getInput(PATH.name, String.class);
        if (path != null && !path.isBlank()) {
            if (text != null && !text.isBlank()) {
                throw new IllegalArgumentException(ERROR + "choose either targets or path");
            }
            try {
                text = new String(Platforms.files().readAllBytes(MeshLoader.resolve(ctx, path)), StandardCharsets.UTF_8);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }
        text = text == null ? "" : text.trim();
        ShapeDeltas keys;
        if (text.isBlank()) {
            keys = base.slots().get(ShapeDeltas.SLOT) instanceof ShapeDeltas stored ? stored : new ShapeDeltas(mesh);
        } else if (text.equals(cached) && header.equals(cachedHeader)) {
            keys = parsed;
        } else {
            String[] rows = text.split(ROWS);
            if (rows.length == 0 || !rows[0].trim().equals(header)) {
                throw new IllegalArgumentException(ERROR + "expected topology " + header);
            }
            int[] vertices = new int[rows.length - 1];
            var samples = new PackedPoints(vertices.length);
            var blocks = new TreeMap<String, int[]>();
            for (int sample = 0; sample < vertices.length; sample++) {
                String[] row = rows[sample + 1].split(",", -1);
                String name = row[0].trim();
                if (name.isEmpty() || name.contains(EQUALS) || row.length < MASK_COLUMN || row.length > MASK_COLUMN + 1) {
                    throw new IllegalArgumentException(ERROR + "invalid row " + (sample + 2));
                }
                int activeVertex = Integer.parseInt(row[1].trim());
                int[] range = blocks.get(name);
                if (range == null) {
                    range = new int[] { sample, sample };
                    blocks.put(name, range);
                }
                if (activeVertex < 0 || activeVertex >= count || range[1] != sample
                        || range[0] < sample && vertices[sample - 1] >= activeVertex) {
                    throw new IllegalArgumentException(ERROR + "expected ordered unique vertex indices grouped by target: " + name);
                }
                float mask = row.length > MASK_COLUMN ? Float.parseFloat(row[MASK_COLUMN]) : 1f;
                if (!(mask >= 0 && mask <= 1)) {
                    throw new IllegalArgumentException(ERROR + "invalid sample mask for " + name);
                }
                vertices[sample] = activeVertex;
                range[1]++;
                for (int axis = 0; axis < PackedPoints.XYZ; axis++) {
                    float delta = Float.parseFloat(row[FIRST_AXIS + axis]);
                    if (!Float.isFinite(delta)) {
                        throw new IllegalArgumentException(ERROR + "nonfinite displacement for " + name);
                    }
                    samples.set(sample, axis, delta * mask);
                }
            }
            keys = new ShapeDeltas(mesh);
            Vector3f point = new Vector3f();
            for (var entry : blocks.entrySet()) {
                int[] range = entry.getValue();
                var data = new PackedPoints(range[1] - range[0]);
                for (int i = range[0]; i < range[1]; i++) {
                    data.set(i - range[0], samples.get(i, point));
                }
                keys.indices.put(entry.getKey(), Arrays.copyOfRange(vertices, range[0], range[1]));
                keys.offsets.put(entry.getKey(), data);
            }
            parsed = keys;
            cached = text;
            cachedHeader = header;
        }
        var weights = new HashMap<String, Float>();
        String input = ctx.getInput(WEIGHTS.name, String.class);
        if (input != null && !input.isBlank()) {
            for (String pair : input.split(ROWS)) {
                String[] parts = pair.split(EQUALS, -1);
                String name = parts[0].trim();
                if (parts.length != 2 || !keys.indices.containsKey(name)) {
                    throw new IllegalArgumentException(ERROR + "expected a known target and weight: " + pair);
                }
                float value = Float.parseFloat(parts[1]);
                if (!Float.isFinite(value) || weights.put(name, value) != null) {
                    throw new IllegalArgumentException(ERROR + "expected one finite weight for " + name);
                }
            }
        }
        float strength = FieldBroadcast.numberInput(ctx, STRENGTH).floatValue();
        Object mask = FieldBroadcast.getInputOrDefault(ctx, MASK.name, MASK.defaultValue);
        var field = new Vector3Field(new PackedPoints(count));
        ctx.setOutput(RESULT.name, keys.applyKeys(base, weights, strength, mask, field));
        ctx.setOutput(TOPOLOGY.name, header);
        ctx.setOutput(NAMES.name, String.join(";", keys.indices.keySet()));
        ctx.setOutput(OFFSET.name, field);
    }
}
