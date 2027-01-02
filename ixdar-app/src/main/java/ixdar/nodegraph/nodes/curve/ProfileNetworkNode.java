package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.sweep.ProfileNetwork;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.nodegraph.field.FieldBroadcast;

/** Loft horizontal curves by corresponding landmarks, with one shared vertex at either pole. */
@MeshNodeAnnotation(id = "profile_network", category = NodeCategory.CURVE_OPERATIONS)
public final class ProfileNetworkNode implements MeshNode {
    public static final InputPort SECTIONS = new InputPort("sections", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort LANDMARKS = new InputPort("landmarks", PortType.STRING, "");
    public static final InputPort ROWS = new InputPort("rows", PortType.STRING, "");
    public static final InputPort SILHOUETTE = new InputPort("silhouette", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort INSERTS = new InputPort("inserts", PortType.STRING, "");
    public static final InputPort PROFILES = new InputPort("profiles", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort BOUNDARIES = new InputPort("boundaries", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort CREASES = new InputPort("creases", PortType.STRING, "");
    public static final InputPort SWEEPS = new InputPort("sweeps", PortType.CLOSURE, null);
    public static final InputPort UPPER_WEIGHT = new InputPort("upper_weight", PortType.CLOSURE, null);
    public static final InputPort PAIRED_LIFT = new InputPort("paired_lift", PortType.CLOSURE, null);
    public static final InputPort REPLACE = new InputPort("replace", PortType.STRING, "");
    public static final InputPort JUNCTIONS = new InputPort("junctions", PortType.STRING, "");
    public static final InputPort PATCHES = new InputPort("patches", PortType.STRING, "");
    public static final InputPort BRANCH_LINKS = new InputPort("branch_links", PortType.STRING, "");
    public static final InputPort MIRROR = new InputPort("mirror", PortType.BOOLEAN, false);
    public static final OutputPort NETWORK = new OutputPort("network", PortType.PROFILE_NETWORK);

    private static final String SPACE = "\\s+";

    @Override
    public String description() {
        return "Build a cubic patch network from a silhouette, named sections, rails and optional radial inserts.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.ofEntries(
                Map.entry(SECTIONS.name, "One relative XYZ curve per named row, with one control per landmark before mirroring. X and Z scale by silhouette radii, Y offsets by a fraction of total height. Use resolution 1."),
                Map.entry(LANDMARKS.name, "At least three space-separated rail names in cyclic order."),
                Map.entry(ROWS.name, "At least two space-separated names between base and tip. Omit both poles."),
                Map.entry(SILHOUETTE.name, "One control per named row plus two poles: width, ascending elevation, depth. Zero radii at poles."),
                Map.entry(INSERTS.name, "Space-separated row/rail crossings. Each replaces four incident cells, mirrored with the network. Append /branch on the final insert for three circular guides with a six-point attachment. Radial stations define junctions in a local frame. Shared cubic edges bound the resulting patches."),
                Map.entry(PROFILES.name, "One curve per radial insert, outside to centre: lateral and vertical radius fractions and normal offset in lateral spans. End with zero radii. Use /paired for consecutive lower and upper profiles sharing widths and a closing point."),
                Map.entry(BOUNDARIES.name, "Closed XZ loops starting at -Z toward +X. Eight points for radial inserts. A final six-point ellipse with sweeps uses fractions of height and needs no radial profile."),
                Map.entry(SWEEPS.name, "Three circular sweeps in turns, sampled at 0, half and 1 for A-D, B-C and F-E. Supply only a six-point boundary and sweeps to preview the closed part."),
                Map.entry(CREASES.name, "Sharp intact section names or insert paths followed by a zero-based loop index. The attachment loop is zero."),
                Map.entry(UPPER_WEIGHT.name, "Optional normalized influence of the upper paired profile by absolute lateral fraction from centre to edge."),
                Map.entry(PAIRED_LIFT.name, "Follow the section cubic for paired inserts. Lift by fractions of the vertical half-span versus absolute section fraction. A zero curve follows the section exactly. Requires boundaries."),
                Map.entry(REPLACE.name, "Regular cells to replace, named by their lower starting row/rail corner. Mirrored with the sections."),
                Map.entry(JUNCTIONS.name, "Local points as name first second fraction, separated by semicolons. References are row/rail or earlier names."),
                Map.entry(PATCHES.name, "Four junctions in winding order per replacement quad, separated by semicolons. Keep the original perimeter and pair shared edges in reverse."),
                Map.entry(BRANCH_LINKS.name, "Eight row/rail=letter links from the surrounding junctions to the six branch roots A through F. Use positive half names for mirrored sections."),
                Map.entry(MIRROR.name, "Supply the positive X half from centre to centre. Reflected rail names have a minus prefix."),
                Map.entry(NETWORK.name, "Shared junctions and patch boundaries for profile_anchor and profile_loft."));
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(SECTIONS, LANDMARKS, ROWS, SILHOUETTE, INSERTS, PROFILES, MIRROR, CREASES, BOUNDARIES, SWEEPS, UPPER_WEIGHT, PAIRED_LIFT, REPLACE, JUNCTIONS, PATCHES, BRANCH_LINKS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(NETWORK);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        CurveGeometry curves = CurveGeometry.of(ctx.getInput(SECTIONS.name, GeometryBundle.class));
        boolean mirror = Boolean.TRUE.equals(ctx.getInput(MIRROR.name, Boolean.class));
        String names = ctx.getInput(LANDMARKS.name, String.class);
        FloatCurveKernel sweeps = ctx.getInput(SWEEPS.name, FloatCurveKernel.class);
        CurveGeometry silhouette = CurveGeometry.of(ctx.getInput(SILHOUETTE.name, GeometryBundle.class));
        CurveGeometry profiles = CurveGeometry.of(ctx.getInput(PROFILES.name, GeometryBundle.class));
        CurveGeometry boundaries = CurveGeometry.of(ctx.getInput(BOUNDARIES.name, GeometryBundle.class));
        String inserts = ctx.getInput(INSERTS.name, String.class);
        List<String> sockets = inserts == null || inserts.isBlank() ? List.of() : List.of(inserts.strip().split(SPACE));
        int radial = sockets.size() - (sweeps == null || sockets.isEmpty() ? 0 : 1);
        if (boundaries != null) {
            if (boundaries.curveCount() != radial + (sweeps == null ? 0 : 1)) {
                throw new IllegalArgumentException("Supply one boundary per insert");
            }
            for (int i = 0; i < boundaries.curveCount(); i++) {
                if (!boundaries.closed[i] || boundaries.pointCount(i) != (i == radial ? ProfileNetwork.ROOTS : ProfileNetwork.SPOKES)) {
                    throw new IllegalArgumentException("Check the number of attachment points and close each loop");
                }
            }
        }
        if (curves == null && boundaries != null && boundaries.curveCount() == 1 && sweeps != null) {
            var preview = new ProfileNetwork();
            var loop = new int[ProfileNetwork.ROOTS];
            var root = boundaries.curvePositions(0);
            for (int i = 0; i < loop.length; i++) {
                loop[i] = preview.add(root.at((loop.length - i) % loop.length));
            }
            preview.circular(loop, new Vector3f(0, 1, 0), sweeps, null);
            ctx.setOutput(NETWORK.name, preview);
            return;
        }
        if (curves == null || names == null || names.isBlank() || sweeps != null && boundaries == null) {
            throw new IllegalArgumentException("Provide section curves, rail names and boundaries for sweeps");
        }
        String rows = ctx.getInput(ROWS.name, String.class);
        if (silhouette == null || silhouette.curveCount() != 1 || rows == null || rows.isBlank()) {
            throw new IllegalArgumentException("Supply one silhouette and its named interior rows");
        }
        List<PackedPoints> lower = new ArrayList<>();
        List<PackedPoints> upper = new ArrayList<>();
        int index = 0;
        for (int i = 0; i < radial; i++) {
            boolean paired = sockets.get(i).endsWith(ProfileNetwork.PAIRED);
            if (profiles == null || index + (paired ? 2 : 1) > profiles.curveCount()) {
                throw new IllegalArgumentException("Missing radial profile for " + sockets.get(i));
            }
            var a = profiles.curvePositions(index++);
            var b = paired ? profiles.curvePositions(index++) : a;
            if (a.size() != b.size()) {
                throw new IllegalArgumentException("Paired profiles must have matching stations");
            }
            for (int row = 0; row < a.size(); row++) {
                boolean cap = row == a.size() - 1;
                if (!a.at(row).isFinite() || (cap ? a.get(row, 0) != 0 || a.get(row, 1) != 0
                        : a.get(row, 0) <= 0 || a.get(row, 1) <= 0)) {
                    throw new IllegalArgumentException("Use positive radii ending at zero");
                }
                if (a.get(row, 0) != b.get(row, 0) || !b.at(row).isFinite()
                        || (row == a.size() - 1 ? a.get(row, 1) != b.get(row, 1) || a.get(row, 2) != b.get(row, 2) : b.get(row, 1) <= 0)) {
                    throw new IllegalArgumentException("Paired profiles share widths and a closing point");
                }
            }
            lower.add(a);
            upper.add(b);
        }
        if (profiles != null && index != profiles.curveCount()) {
            throw new IllegalArgumentException("Unused radial profiles");
        }
        String sharp = ctx.getInput(CREASES.name, String.class);
        List<String> creases = sharp == null || sharp.isBlank() ? List.of() : List.of(sharp.strip().split(SPACE));
        String replace = FieldBroadcast.getInputOrDefault(ctx, REPLACE.name, "").toString().strip();
        String junctions = FieldBroadcast.getInputOrDefault(ctx, JUNCTIONS.name, "").toString().strip();
        String patches = FieldBroadcast.getInputOrDefault(ctx, PATCHES.name, "").toString().strip();
        String links = FieldBroadcast.getInputOrDefault(ctx, BRANCH_LINKS.name, "").toString().strip();
        if (!links.isEmpty() && sweeps == null) {
            throw new IllegalArgumentException("Branch links need a swept branch");
        }
        ProfileNetwork grid = null;
        FloatCurveKernel weight = ctx.getInput(UPPER_WEIGHT.name, FloatCurveKernel.class);
        FloatCurveKernel lift = ctx.getInput(PAIRED_LIFT.name, FloatCurveKernel.class);
        if (lift != null && (boundaries == null || sockets.stream().noneMatch(name -> name.endsWith(ProfileNetwork.PAIRED)))) {
            throw new IllegalArgumentException("Section lift needs a paired insert with a boundary");
        }
        ProfileNetwork guide = null;
        if (boundaries != null && radial > 0) {
            guide = new ProfileNetwork(List.of(names.strip().split(SPACE)), List.of(rows.strip().split(SPACE)),
                    silhouette.curvePositions(0), curves, mirror, List.of(), List.of(), List.of(), null, null, null, null, null, null, "", replace, junctions, patches);
            guide.solveTangents(creases.stream().filter(name -> name.indexOf('/') < 0).toList());
        }
        int passes = sweeps == null ? 1 : 2;
        for (int pass = 0; pass < passes; pass++) {
            grid = new ProfileNetwork(List.of(names.strip().split(SPACE)), List.of(rows.strip().split(SPACE)),
                    silhouette.curvePositions(0), curves, mirror, sockets, lower, upper, boundaries, guide, grid, sweeps, weight, lift, links, replace, junctions, patches);
            grid.solveTangents(pass == 0 && sweeps != null
                    ? creases.stream().filter(name -> !name.startsWith(sockets.getLast() + "/")).toList() : creases);
        }
        ctx.setOutput(NETWORK.name, grid);
    }
}
