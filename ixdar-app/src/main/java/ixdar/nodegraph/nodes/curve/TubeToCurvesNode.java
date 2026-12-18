package ixdar.nodegraph.nodes.curve;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.GeometryBundles;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

/** Samples fibers through aligned sections of one tube. */
@MeshNodeAnnotation(id = "tube_to_curves", category = NodeCategory.CURVE_OPERATIONS)
public final class TubeToCurvesNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort COUNT = new InputPort("count", PortType.INT, 100, 1f, 100000f);
    public static final InputPort SECTIONS = new InputPort("sections", PortType.INT, 64, 3f, 1024f);
    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0);
    public static final InputPort REVERSE = new InputPort("reverse", PortType.BOOLEAN, false);
    public static final OutputPort CURVES = new OutputPort("curves", PortType.GEOMETRY_BUNDLE);
    private float[] positions;
    private int[] triangles;
    private TubeSections[] rings;

    @Override
    public String description() {
        return "Fill a bent tube mesh with parallel curves following its shape. Generates hair strands or cable fibers inside a tapering volume.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "One elongated unbranched mesh with convex cross sections and two open ends or caps.",
                COUNT.name, "Number of separate strands.", SECTIONS.name, "Samples along each strand including both ends.",
                SEED.name, "Repeatable distribution inside the section.", REVERSE.name, "Flip point order. By default start near the first vertex.",
                CURVES.name, "Open root-to-tip curves for resample_curve or curve_to_mesh.");
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, COUNT, SECTIONS, SEED, REVERSE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(CURVES);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        MeshTopology mesh = GeometryBundles.meshPart(ctx.getInput(GEOMETRY.name, GeometryBundle.class));
        if (mesh == null) {
            ctx.setOutput(CURVES.name, GeometryBundle.empty());
            return;
        }
        boolean reverse = FieldBroadcast.boolAt(FieldBroadcast.getInputOrDefault(ctx, REVERSE.name, false), 0, false);
        CurveGeometry curves = generate(mesh, integer(ctx, COUNT), integer(ctx, SECTIONS), integer(ctx, SEED), reverse);
        ctx.setOutput(CURVES.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curves));
    }

    private static int integer(NodeContext ctx, InputPort port) {
        return FieldBroadcast.intScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, port.name, port.defaultValue), 0);
    }

    private synchronized TubeSections[] sections(MeshTopology mesh, int samples) {
        int[] dense = new int[mesh.vertexIdBound()];
        PackedPoints points = mesh.packedPositions(dense);
        int[] faces = mesh.triangulate(TriangulationRule.FAN, null);
        for (int i = 0; i < faces.length; i++) {
            faces[i] = dense[faces[i]];
        }
        // The editor can mutate a mesh in place. Compare a snapshot rather than the mesh identity.
        if (rings == null || rings.length != samples || !Arrays.equals(faces, triangles)
                || !Arrays.equals(points.array(), positions)) {
            rings = TubeSections.trace(points, faces, samples);
            positions = points.toArray();
            triangles = faces;
        }
        return rings;
    }

    CurveGeometry generate(MeshTopology mesh, int count, int samples, int seed, boolean reverse) {
        if (count < 1 || samples < 3 || (long) samples * count > Integer.MAX_VALUE / CurveGeometry.XYZ) {
            throw new IllegalArgumentException("Choose a positive strand count and at least three sections within the packed point limit.");
        }
        TubeSections[] sections = sections(mesh, samples);
        PackedPoints result = new PackedPoints(count * samples);
        int[] offsets = new int[count + 1];
        Random random = new Random(seed);
        Vector3f point = new Vector3f();
        // Narayan2023 section 2.4. Preserve a disk coordinate across all rings of one fiber.
        for (int strand = 0; strand < count; strand++) {
            float radius = (float) Math.sqrt(random.nextDouble());
            double turn = random.nextDouble();
            for (int i = 0; i < samples; i++) {
                sections[i].sample(turn, radius, point);
                result.set(offsets[strand] + (reverse ? samples - 1 - i : i), point);
            }
            offsets[strand + 1] = offsets[strand] + samples;
        }
        return new CurveGeometry(result, offsets);
    }
}
