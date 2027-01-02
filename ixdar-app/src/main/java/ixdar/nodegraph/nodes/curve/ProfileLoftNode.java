package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import org.joml.Vector3f;
import ixdar.geometry.mesh.data.patches.CoonsEvaluator;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.IntIdList;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.sweep.ProfileNetwork;
import ixdar.geometry.mesh.sweep.ProfileRegions;
import ixdar.geometry.mesh.sweep.SurfaceContinuity;
import ixdar.geometry.mesh.sweep.SurfaceQuality;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.FloatField;

/** Loft horizontal curves by corresponding landmarks, with one shared vertex at either pole. */
@MeshNodeAnnotation(id = "profile_loft", category = NodeCategory.CURVE_OPERATIONS)
public final class ProfileLoftNode implements MeshNode {
    public static final String QUALITY = "_loft_quality";
    public static final String PATCH_NETWORK = "_loft_network";
    public static final String GUIDE_SPLITS = "_loft_guide_splits";
    public static final String PATCH_IDS = "_loft_patch_ids";
    public static final String VERTEX_FIELD = "_loft_vertex";
    public static final String PATCH_DOMAIN = "_loft_domain";
    public static final String PATHS = "_loft_paths";
    public static final int DEFAULT_SAMPLES = 6;
    public static final int MAX_SAMPLES = 64;
    public static final InputPort NETWORK = new InputPort("network", PortType.PROFILE_NETWORK, null);
    public static final InputPort SAMPLES = new InputPort("samples", PortType.INT, DEFAULT_SAMPLES, 1f, (float) MAX_SAMPLES);
    public static final InputPort LABELS = new InputPort("labels", PortType.STRING, "");
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);


    @Override
    public String description() {
        return "Tessellate the cubic network with Coons patches sharing one sample chain per arc.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(NETWORK.name, "Connected sections and rails from profile_network.",
                SAMPLES.name, "Intervals per landmark span and per profile gap.",
                LABELS.name, "Space-separated radial regions, each from a named loop inward, e.g. row/rail/1. Use row/rail/paired/upper for the upper half of a paired insert.",
                GEOMETRY.name, "Closed loft with shared edges and requested regions available through input_label.");
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(NETWORK, SAMPLES, LABELS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        ProfileNetwork grid = ctx.getInput(NETWORK.name, ProfileNetwork.class);
        int samples = FieldBroadcast.intAt(FieldBroadcast.getInputOrDefault(ctx, SAMPLES.name, DEFAULT_SAMPLES), 0, DEFAULT_SAMPLES);
        if (grid == null || samples < 1 || samples > MAX_SAMPLES) {
            throw new IllegalArgumentException("Provide a profile network and a supported sample count");
        }
        var layout = grid.layout;
        PackedPoints points = new PackedPoints();
        for (var node : layout.nodes) {
            points.append(node.position);
        }
        int[][] paths = new int[layout.arcs.size()][samples + 1];
        for (var arc : layout.arcs) {
            int[] path = paths[arc.arcId];
            path[0] = arc.startNodeId;
            path[samples] = arc.endNodeId;
            for (int i = 1; i < samples; i++) {
                path[i] = points.append(grid.evaluateArc(arc, i / (float) samples, new Vector3f()));
            }
        }
        int cells = Math.multiplyExact(layout.patches.size(), samples * samples);
        int[] owners = new int[cells];
        int[] sizes = new int[cells];
        IntIdList corners = new IntIdList(cells * EmbeddedPatch.SIDES);
        int face = 0;
        int[][][] strips = new int[paths.length][EmbeddedPatch.SIDES][samples + 1];
        int fixed = points.size();
        var solvers = SurfaceContinuity.connect(grid);
        for (EmbeddedPatch patch : layout.patches) {
            int[][] ids = new int[samples + 1][samples + 1];
            Vector3f[][] sides = new Vector3f[EmbeddedPatch.SIDES][samples + 1];
            for (int side = 0; side < EmbeddedPatch.SIDES; side++) {
                var arcs = patch.sideArcIds.get(side);
                int start = patch.cornerNodeId(side);
                int[] path = arcs.isEmpty() ? null : paths[arcs.getFirst()];
                for (int i = 0; i <= samples; i++) {
                    int v = path == null ? start : path[path[0] == start ? i : samples - i];
                    int x = switch (side) {
                        case 0 -> i;
                        case 1 -> samples;
                        case 2 -> samples - i;
                        default -> 0;
                    };
                    int y = switch (side) {
                        case 0 -> 0;
                        case 1 -> i;
                        case 2 -> samples;
                        default -> samples - i;
                    };
                    ids[y][x] = v;
                    Vector3f boundary = points.at(v);
                    sides[side][side < 2 ? i : samples - i] = boundary;
                }
            }
            var sub = grid.subdivisions.get(patch.patchId);
            var band = grid.bands.get(patch.patchId);
            boolean circular = grid.circularCells.contains(patch.patchId);
            PackedPoints surface = sub == null ? CoonsEvaluator.blendGrid(sides[0], sides[2], sides[EmbeddedPatch.SIDES - 1], sides[1]) : null;
            var solver = solvers[patch.patchId];
            boolean trimmed = solver.trimmed();
            Vector3f[][] bend = new Vector3f[EmbeddedPatch.SIDES][samples];
            Vector3f[][] delta = new Vector3f[EmbeddedPatch.SIDES][samples];
            for (int i = 1; sub == null && !circular && !trimmed && i < samples; i++) {
                for (int side = 0; side < EmbeddedPatch.SIDES; side++) {
                    bend[side][i] = new Vector3f();
                    delta[side][i] = solver.correction(side, i / (float) samples, bend[side][i], null, null);
                }
            }
            for (int y = 1; y < samples; y++) {
                for (int x = 1; x < samples; x++) {
                    float u = x / (float) samples;
                    float v = y / (float) samples;
                    if (circular) {
                        ids[y][x] = points.append(band == null ? surface.at(y * (samples + 1) + x) : band.apply(u, v));
                        continue;
                    }
                    if (sub != null || trimmed) {
                        ids[y][x] = points.append(trimmed ? solver.sample(u, v) : sub.point(u, v));
                        continue;
                    }
                    Vector3f point = surface.at(y * (samples + 1) + x);
                    SurfaceContinuity.blend(point, delta[0][x], bend[0][x], u, v);
                    SurfaceContinuity.blend(point, delta[1][y], bend[1][y], v, 1 - u);
                    SurfaceContinuity.blend(point, delta[EmbeddedPatch.SIDES - 2][samples - x], bend[EmbeddedPatch.SIDES - 2][samples - x], 1 - u, 1 - v);
                    SurfaceContinuity.blend(point, delta[EmbeddedPatch.SIDES - 1][samples - y], bend[EmbeddedPatch.SIDES - 1][samples - y], 1 - v, u);
                    ids[y][x] = points.append(solver.constrainPole(point, u, v));
                }
            }
            for (int side = 0; side < EmbeddedPatch.SIDES && samples > 2; side++) {
                var arcs = patch.sideArcIds.get(side);
                if (arcs.isEmpty()) {
                    continue;
                }
                var arc = layout.arcs.get(arcs.getFirst());
                boolean forward = arc.startNodeId == patch.cornerNodeId(side);
                int[][] strip = strips[arc.arcId];
                for (int i = 0; i <= samples; i++) {
                    for (int j = 1; j <= 2; j++) {
                        int vertex = switch (side) {
                            case 0 -> ids[j][i];
                            case 1 -> ids[i][samples - j];
                            case 2 -> ids[samples - j][samples - i];
                            default -> ids[samples - i][j];
                        };
                        boolean fixedInterior = vertex < fixed && i > 0 && i < samples;
                        strip[(forward ? 0 : 2) + j - 1][forward ? i : samples - i] = fixedInterior ? 0 : vertex;
                    }
                }
            }
            for (int y = 0; y < samples; y++) {
                for (int x = 0; x < samples; x++) {
                    int[] quad = {ids[y][x], ids[y][x + 1], ids[y + 1][x + 1], ids[y + 1][x]};
                    for (int i = 0; i < quad.length; i++) {
                        if (quad[i] != quad[(i + 1) % quad.length]) {
                            corners.add(quad[i]);
                            sizes[face]++;
                        }
                    }
                    owners[face++] = patch.patchId;
                }
            }
        }
        SurfaceContinuity.couple(grid, points, strips, paths);
        var mesh = HalfEdgeMeshOps.bulkAllocateMixed(points, sizes, corners.toArray());
        mesh.computeNormals();
        float[] source = new float[points.size()];
        for (int i = 0; i < source.length; i++) {
            source[i] = i + 1;
        }
        String requested = FieldBroadcast.getInputOrDefault(ctx, LABELS.name, "").toString().strip();
        var labels = new ProfileRegions(grid, mesh, samples, requested).labels;
        ctx.setOutput(GEOMETRY.name, GeometryBundle.ofMesh(mesh).withSlot(MeshLabels.SLOT, labels)
                .withSlot(QUALITY, new SurfaceQuality(grid, mesh, paths, owners)).withSlot(PATCH_NETWORK, layout)
                .withSlot(PATCH_DOMAIN, mesh).withSlot(PATHS, paths).withSlot(PATCH_IDS, owners)
                .withSlot(GUIDE_SPLITS, grid.guideSplits).withSlot(VERTEX_FIELD, new FloatField(source)));
    }
}
