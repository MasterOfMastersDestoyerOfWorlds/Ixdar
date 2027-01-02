package ixdar.geometry.mesh.sweep;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import org.joml.Vector3f;
import org.joml.Vector3d;

import ixdar.geometry.mesh.data.bundle.CurveArc;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.geometry.mesh.data.patches.BezierFit;
import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.embedding.ArcNetwork;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedArc;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedNode;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;

/** An arrangement of cubic boundaries. Node ids are also the first tessellation vertices. */
public final class ProfileNetwork {
    public static final int RAIL = 1;
    public static final int RING = 2;
    public static final int SPOKES = 8;
    public static final int ROOTS = 6;
    public static final int CIRCULAR = 3;
    public static final String PAIRED = "/paired";
    private static final int LAST_ROOT = ROOTS - 1;
    private static final String PREVIEW = "preview";
    private static final float THIRD = 1f / 3;
    private static final float TANGENT_STEP = 0.01f;
    private static final float HALF = 0.5f;
    private static final String SEPARATOR = "/";
    private static final String BASE = "base";
    private static final String TIP = "tip";

    public final Map<Integer, BiFunction<Float, Float, Vector3f>> bands = new HashMap<>();
    public final Set<Integer> circularCells = new HashSet<>();
    public final List<CurveArc> guides = new ArrayList<>();
    public final Map<Integer, ProfileSubdivision> subdivisions = new HashMap<>();
    public final ArcNetwork layout = new ArcNetwork(new HalfEdgeMesh());
    public final List<Vector3f[]> curves = new ArrayList<>();
    final Map<String, List<int[]>> insertLoops = new HashMap<>();
    final Set<Integer> splits = new HashSet<>();
    /** Junctions inserted for patch subdivision between the authored guide endpoints. */
    public final Set<Integer> guideSplits = Collections.unmodifiableSet(splits);
    final int[] bridge = new int[SPOKES];
    final Set<Integer> creases = new HashSet<>();
    public final Set<Integer> creaseArcs = Collections.unmodifiableSet(creases);
    final Map<String, Integer> rows = new HashMap<>();
    final Map<String, Integer> rails = new HashMap<>();
    final List<Vector3f> positions = new ArrayList<>();

    final List<Vector3f> base = new ArrayList<>();
    final int[][] ids;
    final Map<Integer, SurfaceContinuity> perimeter = new HashMap<>();
    final Map<Integer, Integer> perimeterSides = new HashMap<>();
    final Map<Integer, BiFunction<Float, Float, Vector3f>> trims = new HashMap<>();
    private final Map<Long, Integer> edges = new HashMap<>();
    private final Map<Integer, Vector3f> attachmentNormals = new HashMap<>();
    private final Map<Integer, Vector3f> attachmentTangents = new HashMap<>();
    private final Map<Long, Vector3f> spokeHandles = new HashMap<>();
    private final Set<Integer> centres = new HashSet<>();

    /** Start an empty network for an isolated guide set. */
    public ProfileNetwork() {
        ids = new int[1][0];
    }

    /**
     * Declare all cells and shared vertices before solving cubic handles. A radial insert replaces
     * the four incident cells at a named crossing, preserving all eight outer edges.
     *
     * @param order positive half or complete cyclic rail names
     * @param names interior section names
     * @param silhouette lateral radius, elevation and depth at the poles and named sections
     * @param sections relative XYZ control points per section
     * @param mirror reflect the half sections
     * @param sockets section/rail junctions for inserts
     * @param profiles successive relative radii and axial reach, outside to centre
     * @param tops matching upper profiles, shared with the lower for symmetric inserts
     * @param boundaries optional normalized attachment loops on the original sections
     * @param guide original section cubics for transverse derivatives on the perimeter
     * @param carrier network before branch trimming, null during the first pass
     * @param links branch junction assignments in the authored half
     * @param replace regular cells to remove
     * @param junctions relative junction definitions
     * @param patches replacement quads
     * @param weight upper profile influence over the half span
     * @param lift optional section-relative lift of paired inserts
     * @param sweeps optional final insert swept from three circles
     * @throws IllegalArgumentException for inconsistent or collapsed boundaries
     */
    public ProfileNetwork(List<String> order, List<String> names, PackedPoints silhouette,
            CurveGeometry sections, boolean mirror, List<String> sockets, List<PackedPoints> profiles, List<PackedPoints> tops, CurveGeometry boundaries, ProfileNetwork guide, ProfileNetwork carrier, FloatCurveKernel sweeps, FloatCurveKernel weight, FloatCurveKernel lift,
            String links, String replace, String junctions, String patches) {
        requireCount("landmarks", order.size(), 3, true);
        requireCount("rows", names.size(), 2, true);
        requireCount("sections (one per row)", sections.curveCount(), names.size(), false);
        requireCount("silhouette controls (rows plus two poles)", silhouette.size(), names.size() + 2, false);
        requireCount("upper radial profiles", tops.size(), profiles.size(), false);
        var guides = guide == null ? null : SurfaceContinuity.connect(guide);
        var cycle = new ArrayList<>(order);
        for (int i = order.size() - 2; mirror && i > 0; i--) {
            cycle.add("-" + order.get(i));
        }
        int width = cycle.size();
        for (int c = 0; c < width; c++) {
            if (rails.put(cycle.get(c), c) != null) {
                throw new IllegalArgumentException("Repeated rail " + cycle.get(c));
            }
        }
        ids = new int[silhouette.size()][width];
        float scale = silhouette.get(ids.length - 1, 1) - silhouette.get(0, 1);
        for (int r = 0; r < ids.length; r++) {
            boolean pole = r == 0 || r == ids.length - 1;
            String name = pole ? (r == 0 ? BASE : TIP) : names.get(r - 1);
            Vector3f size = silhouette.at(r);
            if (rows.put(name, r) != null || !size.isFinite() || r > 0 && size.y <= silhouette.get(r - 1, 1)
                    || (pole ? size.x != 0 || size.z != 0 : size.x <= 0 || size.z <= 0)) {
                throw new IllegalArgumentException("Expected distinct ascending sections between two poles");
            }
            if (!pole) {
                requireCount("controls for " + name, sections.pointCount(r - 1), order.size(), false);
            }
            for (int c = 0; c < width; c++) {
                if (pole) {
                    ids[r][c] = c == 0 ? add(new Vector3f(0, size.y, 0)) : ids[r][0];
                } else {
                    int index = c < order.size() ? c : width - c;
                    Vector3f p = sections.curvePositions(r - 1).at(index);
                    if (mirror && (index == 0 || index == order.size() - 1 ? p.x != 0 : p.x <= 0)) {
                        throw new IllegalArgumentException("Half profiles must begin and end on the mirror plane");
                    }
                    ids[r][c] = add(p.mul(c == index ? size.x : -size.x, scale, size.z).add(0, size.y, 0));
                }
            }
        }
        var parents = carrier == null ? null : SurfaceContinuity.connect(carrier);
        base.addAll(positions.stream().map(Vector3f::new).toList());
        boolean[][] replaced = new boolean[ids.length - 1][width];
        var connectivity = new ProfileConnectivity(this, false, replaced, replace, junctions, patches);
        if (mirror && !replace.isEmpty()) {
            new ProfileConnectivity(this, true, replaced, replace, junctions, patches);
        }
        int insertCount = sockets.size() - (carrier == null && sweeps != null ? 1 : 0);
        for (int k = 0; k < insertCount; k++) {
            String[] target = sockets.get(k).split(SEPARATOR);
            boolean branch = target.length == 3 && target[2].equals("branch");
            if (branch != (sweeps != null && k == sockets.size() - 1) || (!branch && target.length != 2 && !(target.length == 3 && sockets.get(k).endsWith(PAIRED))) || !rows.containsKey(target[0]) || !rails.containsKey(target[1])) {
                throw new IllegalArgumentException("Unknown insert junction " + sockets.get(k));
            }
            int r = rows.get(target[0]);
            int column = rails.get(target[1]);
            PackedPoints profile = branch ? null : profiles.get(k);
            PackedPoints root = boundaries == null ? null : boundaries.curvePositions(k);
            if (r < 2 || r >= ids.length - 2 || !branch && profile.size() < 2) {
                throw new IllegalArgumentException("Radial insert needs four adjacent regular cells and a profile");
            }
            int reflected = (width - column) % width;
            for (int c : mirror && column != reflected ? new int[] {column, reflected} : new int[] {column}) {
                int left = (c + width - 1) % width;
                int right = (c + 1) % width;
                for (int row = r - 1; row <= r; row++) {
                    for (int col : new int[] {left, c}) {
                        if (replaced[row][col]) {
                            throw new IllegalArgumentException("Overlapping radial inserts");
                        }
                        replaced[row][col] = true;
                    }
                }
                int[] outer = {ids[r - 1][c], ids[r - 1][right], ids[r][right], ids[r + 1][right],
                        ids[r + 1][c], ids[r + 1][left], ids[r][left], ids[r - 1][left]};
                int centre = ids[r][c];
                centres.add(centre);
                Vector3f origin = positions.get(centre);
                Vector3f horizontal = positions.get(outer[2]).sub(positions.get(outer[6]), new Vector3f()).mul(HALF);
                Vector3f vertical = positions.get(outer[4]).sub(positions.get(outer[0]), new Vector3f()).mul(HALF);
                Vector3f axis = horizontal.cross(vertical, new Vector3f()).normalize(horizontal.length());
                if (branch) {
                    connectivity.bind(links, outer, c != column, bridge);
                    axis.normalize();
                    SurfaceContinuity.attach(this, carrier, parents, outer, centre, root, new Vector3f(scale, horizontal.length(), vertical.length()));
                    int[] loop = new int[ROOTS];
                    loop[0] = centre;
                    for (int i = 1; i < ROOTS; i++) {
                        loop[i] = add(new Vector3f(origin));
                    }
                    circular(loop, axis, sweeps, outer);
                    insertLoops.computeIfAbsent(sockets.get(k) + SEPARATOR + 0, ignored -> new ArrayList<>()).add(loop);
                    continue;
                }
                int[] frame = outer;
                var chart = root == null ? null : SurfaceContinuity.chart(guide, guides, outer, centre);
                horizontal.normalize();
                var bend = sockets.get(k).endsWith(PAIRED) ? lift : null;
                for (int station = root == null ? 0 : -1; station < profile.size(); station++) {
                    int level = root == null ? station : station + 1;
                    Vector3f p = station < 0 ? null : profile.at(station);
                    if (station == profile.size() - 1) {
                        origin.set(bend == null ? origin.fma(p.z, axis) : ProfileConnectivity.sectionPoint(chart, horizontal,
                                vertical.normalize(new Vector3f()), axis, 0, bend.evaluate(0) * vertical.length(), p.z));
                        for (int i = 0; i < SPOKES; i += 2) {
                            patch(outer[i], outer[i + 1], outer[(i + 2) % SPOKES], centre, RING, RING, RAIL, RAIL);
                        }
                    } else {
                        int[] inner = station < 0 ? new int[SPOKES]
                                : ProfileConnectivity.ring(this, frame, origin, horizontal, axis, p, tops.get(k).at(station), weight, chart, bend);
                        for (int i = 0; station < 0 && i < SPOKES; i++) {
                            var sector = chart[i / 2];
                            int corner = (i / 2 + i % 2) % EmbeddedPatch.SIDES;
                            sector.trim(this, root, i, corner);
                            float u = Math.clamp(root.get(i, 0) + (i >= 4 ? 1 : 0), 0, 1);
                            float v = Math.clamp(root.get(i, 2) + (i < 2 || i >= 6 ? 1 : 0), 0, 1);
                            inner[i] = add(sector.sample(u, v));
                            Vector3f across = sector.sample(Math.min(1, u + TANGENT_STEP), v).sub(sector.sample(Math.max(0, u - TANGENT_STEP), v));
                            Vector3f along = sector.sample(u, Math.min(1, v + TANGENT_STEP)).sub(sector.sample(u, Math.max(0, v - TANGENT_STEP)));
                            attachmentNormals.put(inner[i], across.cross(along, new Vector3f()).normalize());
                            int next = (i + 1) % SPOKES, prior = (i + SPOKES - 1) % SPOKES;
                            float dx = (root.get(next, 0) - root.get(prior, 0)) / (Math.min(1, u + TANGENT_STEP) - Math.max(0, u - TANGENT_STEP));
                            float dy = (root.get(next, 2) - root.get(prior, 2)) / (Math.min(1, v + TANGENT_STEP) - Math.max(0, v - TANGENT_STEP));
                            attachmentTangents.put(inner[i], across.mul(dx).fma(dy, along));
                            float x = corner == 1 || corner == 2 ? 1 : 0, y = corner >= 2 ? 1 : 0;
                            spokeHandles.put(EdgeKey.directed(outer[i], inner[i]), sector.inward(x, y, u, v));
                            spokeHandles.put(EdgeKey.directed(inner[i], outer[i]), sector.inward(u, v, x, y));
                        }
                        for (int i = 0; i < SPOKES; i++) {
                            int next = (i + 1) % SPOKES;
                            patch(outer[i], outer[next], inner[next], inner[i], level > 0 ? RING : (i / 2 + i) % 2, RAIL, RING, RAIL);
                        }
                        insertLoops.computeIfAbsent(sockets.get(k) + SEPARATOR + level, ignored -> new ArrayList<>()).add(inner);
                        outer = inner;
                    }
                }
            }
        }
        for (int r = 0; r < replaced.length; r++) {
            for (int c = 0; c < width; c++) {
                if (!replaced[r][c]) {
                    int next = (c + 1) % width;
                    patch(ids[r][c], ids[r][next], ids[r + 1][next], ids[r + 1][c], 0, RAIL, 0, RAIL);
                }
            }
        }
    }

    private static void requireCount(String input, int actual, int expected, boolean minimum) {
        if (minimum ? actual < expected : actual != expected) {
            throw new IllegalArgumentException("profile_network " + input + ": got " + actual + ", expected "
                    + (minimum ? "at least " : "") + expected);
        }
    }

    /**
     * Span three circular guides between opposite ends and the two pairs of side landmarks.
     *
     * @param loop six ordered attachment nodes
     * @param axis outward unit direction
     * @param sweeps rim and two side angles in turns
     * @param outer optional skull frame
     * @throws IllegalArgumentException if a sweep does not define an open circular arc
     */
    public void circular(int[] loop, Vector3f axis, FloatCurveKernel sweeps, int[] outer) {
        if (outer != null) {
            int previous = 0;
            for (int i = 0; i < SPOKES; i++) {
                int next = (i + 1) % SPOKES;
                int kind = (previous / 2 + previous) % 2;
                patch(outer[previous], outer[next], loop[bridge[next]], loop[bridge[previous]], kind, RAIL, RING, RAIL);
                previous = next;
            }
        }
        int perimeter = layout.patches.size() - SPOKES;
        int[][] paths = {{loop[0], 0, 0, loop[3]}, {loop[1], 0, 0, loop[2]},
                {loop[LAST_ROOT], 0, 0, loop[ROOTS - 2]}};
        int first = guides.size();
        for (int i = 0; i < paths.length; i++) {
            int[] path = paths[i];
            double turns = sweeps.evaluate(i * HALF);
            if (!(turns > 0 && turns < 1)) {
                throw new IllegalArgumentException("Circular sweeps must be strictly between zero and one turn");
            }
            Vector3d a = new Vector3d(positions.get(path[0]));
            Vector3d b = new Vector3d(positions.get(path[3]));
            double height = HALF * a.distance(b) * Math.tan(Math.PI * turns * HALF);
            Vector3d chord = new Vector3d(b).sub(a).normalize();
            Vector3d up = new Vector3d(axis).fma(-chord.dot(new Vector3d(axis)), chord).normalize();
            Vector3d mid = new Vector3d(a).lerp(b, HALF).fma(height, up);
            CurveArc guide = CurveArc.throughThreePoints(a, mid, b);
            guides.add(guide);
            for (int j = 1; j < 3; j++) {
                path[j] = add(new Vector3f(guide.pointAt(guide.sweep * j / 3, new Vector3d())));
                splits.add(path[j]);
            }
        }
        CurveArc rim = guides.get(first);
        int[] centre = paths[0];
        for (int face = 1; face <= 2; face++) {
            int[] side = paths[face];
            CurveArc inner = guides.get(first + face);
            boolean front = face == 1;
            for (int section = 0; section < 3; section++) {
                int start = section;
                int id = layout.patches.size();
                circularCells.add(id);
                BiFunction<Float, Float, Vector3f> sweep = (u, v) -> {
                    double fraction = (start + (double) v) / 3;
                    double t = (front ? u : 1 - u) * CurveArc.QUARTER_TURN;
                    Vector3d edge = rim.pointAt(rim.sweep * fraction, new Vector3d());
                    Vector3d delta = inner.pointAt(inner.sweep * fraction, new Vector3d()).sub(edge);
                    Vector3d normal = new Vector3d(axis).cross(new Vector3d(positions.get(centre[3])).sub(positions.get(centre[0]))).normalize();
                    double offset = delta.dot(normal);
                    return new Vector3f(edge.fma(1 - Math.cos(t), delta.fma(-offset, normal)).fma(offset * Math.sin(t), normal));
                };
                if (outer == null || start == 1) {
                    bands.put(id, sweep);
                } else {
                    int sector = front ? (start == 0 ? 0 : 3) : (start == 0 ? SPOKES - 1 : 4);
                    var foot = subdivisions.get(perimeter + sector);
                    bands.put(id, (u, v) -> {
                        float d = start == 0 ? v : 1 - v;
                        Vector3f offset = foot.point(start == 0 ? u : 1 - u, 1).sub(sweep.apply(u, start == 0 ? 0f : 1f));
                        return sweep.apply(u, v).fma((1 - d) * (1 - d) * (1 + 2 * d), offset);
                    });
                }
                int[] left = front ? centre : side;
                int[] right = front ? side : centre;
                patch(left[start], right[start], right[start + 1], left[start + 1], RAIL, CIRCULAR, RAIL, CIRCULAR);
            }
            circularCells.add(layout.patches.size());
            if (front) {
                patch(side[0], side[3], side[2], side[1], RING, CIRCULAR, CIRCULAR, CIRCULAR);
            } else {
                patch(side[0], side[1], side[2], side[3], CIRCULAR, CIRCULAR, CIRCULAR, RING);
            }
        }
        if (outer == null) {
            insertLoops.put(PREVIEW, List.of(loop));
            patch(loop[3], loop[2], loop[1], loop[0], RING, RING, RING, RAIL);
            patch(loop[0], loop[LAST_ROOT], loop[ROOTS - 2], loop[3], RING, RING, RING, RAIL);
            solveTangents(List.of(PREVIEW));
        }
    }

    /**
     * Fit each cubic once in the shared tangent plane at its endpoints.
     * Keep the original four-way frame wherever insert spokes split an existing sector.
     *
     * @param sharpRows section loops with independent incoming and outgoing tangents
     * @throws IllegalArgumentException for a collapsed arc or inconsistent fan
     */
    public void solveTangents(List<String> sharpRows) {
        creases.clear();
        var sharp = new HashSet<Integer>();
        for (String name : sharpRows) {
            List<int[]> loops = insertLoops.get(name);
            if (loops == null) {
                Integer row = rows.get(name);
                if (row == null || row == 0 || row == ids.length - 1) {
                    throw new IllegalArgumentException("Expected an interior crease row or insert loop " + name);
                }
                loops = List.of(ids[row]);
            }
            for (int[] loop : loops) {
                for (int i = 0; i < loop.length; i++) {
                    Integer edge = edges.get(EdgeKey.undirected(loop[i], loop[(i + 1) % loop.length]));
                    if (edge == null) {
                        throw new IllegalArgumentException("Crease crosses a radial insert at " + name);
                    }
                    creases.add(edge);
                    sharp.add(loop[i]);
                }
            }
        }
        curves.clear();
        var fans = new ArrayList<Map<Integer, Integer>>();
        for (int i = 0; i < positions.size(); i++) {
            fans.add(new HashMap<>());
        }
        for (EmbeddedPatch cell : layout.patches) {
            var corners = new ArrayList<Integer>();
            for (int side = 0; side < EmbeddedPatch.SIDES; side++) {
                if (!cell.sideArcIds.get(side).isEmpty()) {
                    corners.add(cell.cornerNodeId(side));
                }
            }
            int n = corners.size();
            for (int i = 0; i < n; i++) {
                fans.get(corners.get(i)).put(corners.get((i + 1) % n), corners.get((i + n - 1) % n));
            }
        }
        int width = ids[0].length;
        var regular = new HashMap<Integer, int[]>();
        for (int r = 1; r < ids.length - 1; r++) {
            for (int c = 0; c < width; c++) {
                regular.put(ids[r][c], new int[] {ids[r][(c + 1) % width], ids[r + 1][c],
                        ids[r][(c + width - 1) % width], ids[r - 1][c]});
            }
        }
        regular.keySet().removeAll(centres);
        for (var entry : regular.entrySet()) {
            var fan = fans.get(entry.getKey());
            int[] cycle = entry.getValue();
            fan.clear();
            for (int i = 0; i < cycle.length; i++) {
                fan.put(cycle[i], cycle[(i + 1) % cycle.length]);
            }
        }
        for (EmbeddedArc arc : layout.arcs) {
            if (arc.leftPatchId == arc.rightPatchId) {
                throw new IllegalArgumentException("Open or inconsistent profile network");
            }
            Vector3f[] cubic = new Vector3f[EmbeddedPatch.SIDES];
            for (int end = 0; end < 2; end++) {
                int id = end == 0 ? arc.startNodeId : arc.endNodeId;
                int other = arc.otherNode(id);
                Vector3f origin = positions.get(id);
                Vector3f chord = new Vector3f(positions.get(other)).sub(origin);
                var fan = fans.get(id);
                var frame = regular.containsKey(id) ? base : positions;
                Vector3f normal = new Vector3f();
                for (var pair : fan.entrySet()) {
                    Vector3f a = new Vector3f(frame.get(pair.getKey())).sub(origin).normalize();
                    Vector3f b = new Vector3f(frame.get(pair.getValue())).sub(origin).normalize();
                    if (fan.size() == EmbeddedPatch.SIDES && regular.containsKey(id)) {
                        Vector3f previous = new Vector3f(origin).sub(frame.get(fan.get(fan.get(pair.getKey()))));
                        Vector3f prior = new Vector3f(origin).sub(frame.get(fan.get(fan.get(pair.getValue()))));
                        a.fma(origin.distance(frame.get(pair.getKey())) / previous.lengthSquared(), previous).normalize();
                        b.fma(origin.distance(frame.get(pair.getValue())) / prior.lengthSquared(), prior).normalize();
                    }
                    normal.add(a.cross(b));
                }
                normal = attachmentNormals.getOrDefault(id, normal.normalize());
                Vector3f tangent = new Vector3f(chord).normalize();
                if (fan.size() == EmbeddedPatch.SIDES && fan.containsKey(other) && !centres.contains(other)) {
                    int opposite = fan.get(fan.get(other));
                    tangent.add(new Vector3f(origin).sub(frame.get(opposite)).normalize());
                }
                if (arc.traceId == RING && attachmentTangents.containsKey(id)) {
                    tangent.set(attachmentTangents.get(id));
                    if (tangent.dot(chord) < 0) {
                        tangent.negate();
                    }
                }
                if (!creases.contains(arc.arcId)) {
                    tangent.fma(-normal.dot(tangent), normal);
                }
                var handle = spokeHandles.get(EdgeKey.directed(id, other));
                if (handle == null) {
                    tangent.normalize(chord.length() * THIRD);
                } else {
                    tangent.set(handle).fma(-normal.dot(handle), normal).mul(THIRD);
                }
                if (sharp.contains(id) && (!creases.contains(arc.arcId) || circularCells.contains(arc.leftPatchId) || circularCells.contains(arc.rightPatchId))) {
                    tangent.set(chord).mul(THIRD);
                }

                if (!tangent.isFinite() || tangent.dot(chord) <= 0) {
                    throw new IllegalArgumentException("Collapsed tangent at " + origin);
                }
                cubic[end == 0 ? 0 : cubic.length - 1] = origin;
                cubic[end + 1] = tangent.add(origin);
            }
            curves.add(cubic);
        }
    }

    /**
     * Register one shared junction before constructing incident patches.
     * @param point resolved position
     * @return junction index
     */
    public int add(Vector3f point) {
        int id = positions.size();
        positions.add(point);
        layout.nodes.add(new EmbeddedNode(id, id, ArcNetwork.NONE, 0, 0, 0, point));
        layout.arcEndsByNode.add(new ArrayList<>());
        return id;
    }

    /** Add one quad, reusing the arc already registered by its neighbour.
     * @param a first junction
     * @param b second junction
     * @param c third junction
     * @param d fourth junction
     * @param ab first edge kind
     * @param bc second edge kind
     * @param cd third edge kind
     * @param da fourth edge kind
     */
    public void patch(int a, int b, int c, int d, int ab, int bc, int cd, int da) {
        var sub = subdivisions.get(layout.patches.size());
        if (sub != null) {
            positions.get(a).set(sub.point(0, 0));
            positions.get(b).set(sub.point(1, 0));
            positions.get(c).set(sub.point(1, 1));
            positions.get(d).set(sub.point(0, 1));
        }
        int[] corners = {a, b, c, d};
        int[] kinds = {ab, bc, cd, da};
        var sides = new ArrayList<List<Integer>>();
        for (int i = 0; i < corners.length; i++) {
            int start = corners[i];
            int end = corners[(i + 1) % corners.length];
            if (start == end) {
                sides.add(List.of());
                continue;
            }
            int kind = kinds[i];
            int edge = edges.computeIfAbsent(EdgeKey.undirected(start, end), ignored -> {
                int index = layout.arcs.size();
                layout.arcs.add(new EmbeddedArc(index, kind, start, end, positions.get(start).distance(positions.get(end))));
                layout.arcEndsByNode.get(start).add(index);
                layout.arcEndsByNode.get(end).add(index);
                return index;
            });
            sides.add(List.of(edge));
        }
        layout.addPatch(ArcNetwork.NONE, sides, a);
    }

    /**
     * Select seams that need cubic cross-derivative coupling.
     * @param arc shared boundary
     * @return whether both sides use the cubic solver
     */
    public boolean smoothCubic(EmbeddedArc arc) {
        return !creases.contains(arc.arcId) && !circularCells.contains(arc.leftPatchId)
                && !circularCells.contains(arc.rightPatchId);
    }

    /**
     * Evaluate each shared path in its authoritative domain.
     * @param arc oriented arc
     * @param t fraction from the start node
     * @param out result buffer
     * @return the filled buffer
     * @throws IllegalArgumentException for inconsistent arc incidence
     */
    public Vector3f evaluateArc(EmbeddedArc arc, float t, Vector3f out) {
        int owner = subdivisions.containsKey(arc.leftPatchId) ? arc.leftPatchId
                : subdivisions.containsKey(arc.rightPatchId) || bands.containsKey(arc.rightPatchId) ? arc.rightPatchId : arc.leftPatchId;
        var band = bands.get(owner);
        var sub = subdivisions.get(owner);
        if (sub == null && band == null) {
            BezierFit.eval(curves.get(arc.arcId), t, out);
            return out;
        }
        var patch = layout.patches.get(owner);
        for (int side = 0; side < EmbeddedPatch.SIDES; side++) {
            if (patch.sideArcIds.get(side).contains(arc.arcId)) {
                float s = patch.cornerNodeId(side) == arc.startNodeId ? t : 1 - t;
                float u = side == 0 ? s : side == 1 ? 1 : side == 2 ? 1 - s : 0;
                float v = side == 1 ? s : side == 2 ? 1 : side == 3 ? 1 - s : 0;
                return out.set(band == null ? sub.point(u, v) : band.apply(u, v));
            }
        }
        throw new IllegalArgumentException("Arc missing from subdivision");
    }

    /**
     * Resolve the position at a named crossing.
     *
     * @param section section or pole
     * @param rail rail name
     * @return junction position
     * @throws IllegalArgumentException for an unknown name
     */
    public Vector3f anchor(String section, String rail) {
        if (insertLoops.containsKey(section)) {
            int spoke = Integer.parseInt(rail);
            int[] loop = insertLoops.get(section).getFirst();
            if (spoke < 0 || spoke >= loop.length) {
                throw new IllegalArgumentException("Unknown spoke " + rail);
            }
            return new Vector3f(positions.get(loop[spoke]));
        }
        if (!rows.containsKey(section) || !rails.containsKey(rail)) {
            throw new IllegalArgumentException("Unknown junction " + section + SEPARATOR + rail);
        }
        return new Vector3f(positions.get(ids[rows.get(section)][rails.get(rail)]));
    }
}
