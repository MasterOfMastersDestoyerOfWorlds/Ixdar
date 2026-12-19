package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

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
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.FloatCurveKernel;

/** Samples fibers through aligned sections of one tube. */
@MeshNodeAnnotation(id = "tube_to_curves", category = NodeCategory.CURVE_OPERATIONS)
public final class TubeToCurvesNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort COUNT = new InputPort("count", PortType.INT, 100, 1f, 100000f);
    public static final InputPort SECTIONS = new InputPort("sections", PortType.INT, 64, 3f, 1024f);
    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0);
    public static final InputPort REVERSE = new InputPort("reverse", PortType.BOOLEAN, false);
    public static final InputPort POLYGONAL = new InputPort("polygonal", PortType.BOOLEAN, false);
    public static final InputPort UNIFORM = new InputPort("uniform_isovalues", PortType.BOOLEAN, false);
    public static final String RAW = "RAW";
    public static final String CLOSED = "CLOSED";
    public static final String GEODESIC = "GEODESIC";
    public static final String RINGS = "RINGS";
    public static final String OUTER = "OUTER";
    public static final String STRANDS = "STRANDS";
    public static final ModeConstraint VIEWS = new ModeConstraint(STRANDS,
            List.of(STRANDS, RAW, CLOSED, GEODESIC, RINGS, OUTER), Map.of());
    public static final InputPort VIEW = new InputPort("view", PortType.STRING, STRANDS, VIEWS);
    public static final InputPort DENSITY = new InputPort("radial_power", PortType.FLOAT, 1f, 0f, 10f);
    public static final InputPort SMOOTH = new InputPort("smooth", PortType.INT, 0, 0f, 16f);
    public static final InputPort SURFACE = new InputPort("surface_field", PortType.VECTOR3, null);
    public static final InputPort RADIUS_MAP = new InputPort("radius_map", PortType.CLOSURE, null);
    public static final InputPort STRAY_WEIGHT = new InputPort("stray_weight", PortType.CLOSURE, null);
    public static final InputPort LIFT = new InputPort("stray_lift", PortType.FLOAT, 1f, 0f, 10f);
    public static final InputPort CLUMPS = new InputPort("clumps", PortType.INT, 0, 0f, 256f);
    public static final InputPort TAPER = new InputPort("clump_taper", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort STRAYS = new InputPort("strays", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort RIPPLE = new InputPort("ripple", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort PER_ISLAND = new InputPort("per_island", PortType.BOOLEAN, false);
    public static final OutputPort CURVES = new OutputPort("curves", PortType.GEOMETRY_BUNDLE);
    public static final OutputPort BUNDLES = new OutputPort("bundles", PortType.GEOMETRY_BUNDLE);
    private final List<TubeToCurvesNode> islands = new ArrayList<>();
    private int smoothing;
    private TubeSurface surface;
    private float[] positions;
    private int[] triangles;
    private int[][] polygonBuffers;
    private boolean uniformLevels;
    private TubeSections[] rings;

    @Override
    public String description() {
        return "Fill a bent tube mesh with parallel curves following its shape. Generates hair strands or cable fibers inside a tapering volume.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.ofEntries(
                Map.entry(GEOMETRY.name, "An elongated tube with convex sections. Use open rims for the geodesic view."),
                Map.entry(COUNT.name, "Independent strands or equally spaced perimeter lines in OUTER."),
                Map.entry(SECTIONS.name, "Longitudinal samples including both ends."),
                Map.entry(SEED.name, "Repeatable sampling and strand variation."),
                Map.entry(POLYGONAL.name, "Compute the field on original faces using de Goes polygon operators and four low modes. Off uses fan cotangents."),
                Map.entry(UNIFORM.name, "Space contours evenly in the field. Off compensates for the cosine profile near the ends."),
                Map.entry(REVERSE.name, "Reverse the order of each strand after styling."),
                Map.entry(VIEW.name, "STRANDS, RAW spectral isolines, CLOSED intact contours, GEODESIC edge distances from the first rim, RINGS repaired sections, OUTER corresponding perimeter paths."),
                Map.entry(DENSITY.name, "Raise uniform disk radii to this power. Zero gives the surface, one uniform area on a disk, higher values favor the core."),
                Map.entry(CLUMPS.name, "Voronoi sites on the root section. Zero disables grouping."),
                Map.entry(TAPER.name, "Fraction of each cell pulled toward its tracked site at the tip."),
                Map.entry(SMOOTH.name, "Perimeter smoothing passes with nearest-surface projection. End rings remain fixed."),
                Map.entry(SURFACE.name, "Optional vertex vector field, such as RGB or UV with zero Z. Transfers to surface_x, surface_y and surface_z point attributes."),
                Map.entry(RADIUS_MAP.name, "Optional float curve remapping the powered disk radius to a fraction of the section radius."),
                Map.entry(STRAY_WEIGHT.name, "Optional selection weight over normalized radius. Zero excludes a strand. Selects the rounded quota per tube when enough candidates exist."),
                Map.entry(LIFT.name, "Extra outward excursion of loose hairs in multiples of their local radius."),
                Map.entry(STRAYS.name, "Fraction of strands that stray outward, with roots fixed."),
                Map.entry(RIPPLE.name, "Periodic variation as a fraction of local strand distance from the center."),
                Map.entry(PER_ISLAND.name, "Process every disconnected tube independently. Count and clumps apply to each tube in vertex order."),
                Map.entry(BUNDLES.name, "Open polygonal sub-tubes for nonzero clumps in STRANDS and OUTER views. The first section should be planar and convex."),
                Map.entry(CURVES.name, "Open fibers or diagnostic section curves. Fibers carry tube_id, strand_id, strand_factor, cell, radial and stray attributes."));
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, COUNT, SECTIONS, SEED, REVERSE, VIEW, DENSITY, RADIUS_MAP, SMOOTH, SURFACE, CLUMPS, TAPER,
                STRAYS, STRAY_WEIGHT, LIFT, RIPPLE, PER_ISLAND, POLYGONAL, UNIFORM);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(CURVES, BUNDLES);
    }

    @Override
    public synchronized void evaluate(NodeContext ctx) {
        ctx.setOutput(BUNDLES.name, GeometryBundle.empty());
        MeshTopology mesh = GeometryBundles.meshPart(ctx.getInput(GEOMETRY.name, GeometryBundle.class));
        if (mesh == null) {
            ctx.setOutput(CURVES.name, GeometryBundle.empty());
            return;
        }
        boolean reverse = FieldBroadcast.boolAt(FieldBroadcast.getInputOrDefault(ctx, REVERSE.name, false), 0, false);
        int samples = integer(ctx, SECTIONS);
        String view = VIEWS.normalize(ctx.getInput(VIEW.name, String.class));
        if (samples < 3) {
            throw new IllegalArgumentException("A tube needs at least three sections.");
        }
        List<GeometryBundle> envelopes = new ArrayList<>();
        boolean separate = FieldBroadcast.boolAt(FieldBroadcast.getInputOrDefault(ctx, PER_ISLAND.name, false), 0, false);
        List<int[]> sources = ctx.getInputValue(SURFACE.name) == null ? null : new ArrayList<>();
        List<MeshTopology> parts = separate ? TubeIslands.parts(mesh, sources) : List.of(mesh);
        if ((long) parts.size() * samples * integer(ctx, COUNT) > Integer.MAX_VALUE / CurveGeometry.XYZ) {
            throw new IllegalArgumentException("Reduce count or sections per island to fit the packed point limit.");
        }
        List<CurveGeometry> curves = new ArrayList<>();
        islands.subList(Math.min(islands.size(), parts.size() - 1), islands.size()).clear();
        for (int i = 0; i < parts.size(); i++) {
            if (i > islands.size()) {
                islands.add(new TubeToCurvesNode());
            }
            TubeToCurvesNode sampler = i == 0 ? this : islands.get(i - 1);
            curves.add(sampler.evaluateView(parts.get(i), samples, view, ctx, reverse, i, envelopes,
                    sources == null || sources.isEmpty() ? null : sources.get(i)));
        }
        if (!envelopes.isEmpty()) {
            ctx.setOutput(BUNDLES.name, GeometryBundle.joinOf(envelopes));
        }
        CurveGeometry result = curves.size() == 1 ? curves.getFirst() : MergeCurvesNode.merge(curves);
        ctx.setOutput(CURVES.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, result));
    }

    private static int integer(NodeContext ctx, InputPort port) {
        return FieldBroadcast.intScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, port.name, port.defaultValue), 0);
    }

    private CurveGeometry evaluateView(MeshTopology mesh, int samples, String view,
            NodeContext ctx, boolean reverse, int island, List<GeometryBundle> envelopes, int[] source) {
        int[] dense = new int[mesh.vertexIdBound()];
        PackedPoints points = mesh.packedPositions(dense);
        int[] faces = mesh.triangulate(TriangulationRule.FAN, null);
        for (int i = 0; i < faces.length; i++) {
            faces[i] = dense[faces[i]];
        }
        boolean uniform = FieldBroadcast.boolAt(ctx.getInputValue(UNIFORM.name), 0, false);
        boolean polygonal = FieldBroadcast.boolAt(ctx.getInputValue(POLYGONAL.name), 0, false);
        int[][] polygons = polygonal ? mesh.faceCornerBuffers(dense) : null;
        if (view.equals(RAW) || view.equals(CLOSED) || view.equals(GEODESIC)) {
            return TubeSections.contours(mesh, points, faces, samples, view, polygons, uniform).geometry();
        }
        int passes = Math.clamp(integer(ctx, SMOOTH), 0, 16);
        Object field = ctx.getInputValue(SURFACE.name);
        if (rings == null || passes != smoothing || rings.length != samples || !Arrays.equals(faces, triangles)
                || !Arrays.equals(points.array(), positions) || uniform != uniformLevels
                || !Arrays.deepEquals(polygonBuffers, polygons)) {
            TubeSections[] traced = TubeSections.aligned(TubeSections.contours(mesh, points, faces, samples, view, polygons, uniform), samples);
            surface = passes > 0 ? new TubeSurface(points, faces) : null;
            for (int pass = 0; pass < passes; pass++) {
                traced = surface.project(traced, null, null);
            }
            rings = traced;
            smoothing = passes;
            positions = points.toArray();
            triangles = faces;
            polygonBuffers = polygons;
            uniformLevels = uniform;
        }
        if (view.equals(RINGS)) {
            boolean[] closed = new boolean[samples];
            Arrays.fill(closed, true);
            return CurveGeometry.of(Arrays.stream(rings).map(TubeSections::ring).toList(), closed);
        }
        int count = integer(ctx, COUNT);
        if (count < 1 || (long) count * samples > Integer.MAX_VALUE / CurveGeometry.XYZ) {
            throw new IllegalArgumentException("Choose a positive strand count within the packed point limit.");
        }
        if (field != null && surface == null) {
            surface = new TubeSurface(points, faces);
        }
        TubeSections[] mapped = field == null ? null : surface.project(rings, field, source);
        boolean outer = view.equals(OUTER);
        int seed = integer(ctx, SEED) + island;
        Random distribution = new Random(seed);
        Random detail = new Random(~seed);
        float power = FieldBroadcast.numberInput(ctx, DENSITY).floatValue();
        float strays = FieldBroadcast.numberInput(ctx, STRAYS).floatValue();
        float ripple = FieldBroadcast.numberInput(ctx, RIPPLE).floatValue();
        float taper = FieldBroadcast.numberInput(ctx, TAPER).floatValue();
        TubeSites sites = new TubeSites(rings, integer(ctx, CLUMPS), seed);
        if (sites.count > 0) {
            envelopes.add(GeometryBundle.ofMesh(sites.envelopes(rings, taper)));
        }
        PackedPoints result = new PackedPoints(count * samples);
        int[] offsets = new int[count + 1];
        float[] radii = new float[count];
        float[] cells = new float[count];
        float[] loose = new float[count];
        FloatCurveKernel remap = ctx.getInput(RADIUS_MAP.name, FloatCurveKernel.class);
        FloatCurveKernel weights = ctx.getInput(STRAY_WEIGHT.name, FloatCurveKernel.class);
        float lift = FieldBroadcast.numberInput(ctx, LIFT).floatValue();
        float[] distance = new float[result.size()];
        float[][] channels = mapped == null ? null : new float[CurveGeometry.XYZ][result.size()];
        double[] turns = new double[count];
        for (int k = 0; k < count; k++) {
            float r = (float) Math.pow(Math.sqrt(distribution.nextDouble()), power);
            radii[k] = outer ? 1 : remap == null ? r : Math.clamp(remap.evaluate(r), 0f, 1f);
            turns[k] = outer ? (double) k / count : distribution.nextDouble();
        }
        if (weights != null && strays > 0) {
            int quota = Math.round(count * strays);
            Random rng = new Random(seed ^ 0x5DEECE66DL);
            double[] rank = new double[radii.length];
            List<Integer> candidates = new ArrayList<>();
            for (int i = 0; i < radii.length; i++) {
                float weight = weights.evaluate(radii[i]);
                double clock = -Math.log(1 - rng.nextDouble());
                if (weight > 0) {
                    rank[i] = clock / weight;
                    candidates.add(i);
                }
            }
            candidates.sort((a, b) -> Double.compare(rank[a], rank[b]));
            for (int k = 0; k < Math.min(quota, candidates.size()); k++) {
                loose[candidates.get(k)] = 1;
            }
        }
        Vector3f point = new Vector3f();
        Vector3f guide = new Vector3f();
        for (int strand = 0; strand < count; strand++) {
            float radius = radii[strand];
            double turn = turns[strand];
            rings[0].sample(turn, radius, point);
            int cell = sites.paths.nearest(point, 0, sites.count);
            boolean stray = weights == null ? detail.nextFloat() < strays : loose[strand] > 0;
            double phase = detail.nextDouble() * 2 * Math.PI;
            cells[strand] = cell;
            loose[strand] = stray ? 1 : 0;
            for (int i = 0; i < samples; i++) {
                float t = (float) i / (samples - 1);
                float scale = 1;
                if (ripple != 0 || stray) {
                    scale += ripple * t * Math.sin(phase + 2 * Math.PI * t * (1 + radius));
                    if (stray) {
                        scale += lift * Math.sin(Math.PI * t) * (1 + Math.cos(phase + 2 * Math.PI * t)) / 2;
                    }
                }
                rings[i].sample(turn, radius * scale, point);
                if (cell >= 0) {
                    point.lerp(sites.paths.get(i * sites.count + cell, guide), t * taper);
                }
                int index = offsets[strand] + (reverse ? samples - 1 - i : i);
                result.set(index, point);
                distance[index] = point.distance(rings[i].center());
                if (mapped != null) {
                    mapped[i].sample(turn, 1f, point);
                    for (int axis = 0; axis < CurveGeometry.XYZ; axis++) {
                        channels[axis][index] = point.get(axis);
                    }
                }
            }
            offsets[strand + 1] = offsets[strand] + samples;
        }
        float[] tubes = new float[count];
        float[] ids = new float[count];
        Arrays.fill(tubes, island);
        for (int k = 0; k < count; k++) {
            ids[k] = island * count + k;
        }
        Map<String, float[]> attributes = new TreeMap<>();
        attributes.put("axis_distance", distance);
        attributes.put("strand_factor", CurveProgress.factors(result, offsets));
        if (channels != null) {
            attributes.put("surface_x", channels[0]);
            attributes.put("surface_y", channels[1]);
            attributes.put("surface_z", channels[2]);
        }
        return new CurveGeometry(result, offsets, new boolean[count], attributes,
                Map.of("radial", radii, "cell", cells, "stray", loose, "tube_id", tubes, "strand_id", ids));
    }
}
