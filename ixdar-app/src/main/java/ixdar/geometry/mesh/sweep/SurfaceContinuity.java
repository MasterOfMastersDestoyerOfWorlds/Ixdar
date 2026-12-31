package ixdar.geometry.mesh.sweep;

import java.util.Arrays;
import java.util.function.BiFunction;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.patches.BezierFit;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;

/** Rational cross-derivative corrections for a four-sided Coons surface, including collapsed caps. */
public final class SurfaceContinuity {
    private static final int FIT_STEPS = 18;
    private static final int MIN_GRID = 6;
    private static final int SWEEPS = 3;
    private static final int FRAME_SWEEPS = 16;
    private static final float RELAX = 0.35f;
    private static final int LAST = EmbeddedPatch.SIDES - 1;
    private static final float DIFFERENCE_STEP = 0.001f;
    private static final float CUBIC_SECOND = 6f;
    private static final float RIBBON_SECOND = 4f;
    private static final float CORNER_WEIGHT = 0.1f;
    private final BiFunction<Float, Float, Vector3f> collar;
    private final Vector3f[][] boundary = new Vector3f[EmbeddedPatch.SIDES][EmbeddedPatch.SIDES];
    private final SurfaceContinuity[] adjacent = new SurfaceContinuity[EmbeddedPatch.SIDES];
    private final SurfaceContinuity[] reference = new SurfaceContinuity[EmbeddedPatch.SIDES];
    private final int[] referenceSide = new int[EmbeddedPatch.SIDES];
    private final boolean[] reverse = new boolean[EmbeddedPatch.SIDES];
    private final int[] opposite = new int[EmbeddedPatch.SIDES];
    private int pole = -1;
    private final Vector3f[] lift = new Vector3f[2];



    /**
     * Orient all cubics in perimeter order. A missing side is a constant curve.
     *
     * @param network solved network
     * @param patch cell to evaluate
     */
    private SurfaceContinuity(ProfileNetwork network, EmbeddedPatch patch) {
        collar = network.trims.get(patch.patchId);
        for (int side = 0; side <= LAST; side++) {
            int start = patch.cornerNodeId(side);
            var arcs = patch.sideArcIds.get(side);
            if (arcs.isEmpty()) {
                Arrays.fill(boundary[side], network.layout.nodes.get(start).position);
                pole = side;
            } else {
                int id = arcs.getFirst();
                var controls = network.curves.get(id);
                boolean forward = network.layout.arcs.get(id).startNodeId == start;
                for (int i = 0; i <= LAST; i++) {
                    boundary[side][i] = controls[forward ? i : LAST - i];
                }
            }
        }
        if (pole >= 0) {
            Vector3f origin = boundary[pole][0];
            Vector3f a = new Vector3f(boundary[(pole + LAST) % EmbeddedPatch.SIDES][2]).sub(origin);
            Vector3f b = new Vector3f(boundary[(pole + 1) % EmbeddedPatch.SIDES][1]).sub(origin);
            Vector3f normal = a.cross(b).normalize();
            if (!normal.isFinite()) {
                throw new IllegalArgumentException("Collinear handles at collapsed patch " + patch.patchId);
            }
            Vector3f[] far = boundary[(pole + 2) % EmbeddedPatch.SIDES];
            for (int i = 0; i < 2; i++) {
                Vector3f chord = new Vector3f(far[LAST]).lerp(far[0], (i + 1f) / LAST);
                lift[i] = new Vector3f(normal).mul(chord.sub(far[2 - i]).dot(normal));
            }
        }
    }

    /**
     * Cancel the opposite curve's normal contribution to the first derivative
     * at a collapsed side. The cubic vanishes on all four boundaries.
     * @param point Coons position
     * @param u first patch coordinate
     * @param v second patch coordinate
     * @return corrected position
     */
    public Vector3f constrainPole(Vector3f point, float u, float v) {
        if (pole < 0) {
            return point;
        }
        float t = pole == 0 ? u : pole == 1 ? v : pole == 2 ? 1 - u : 1 - v;
        float d = pole == 0 ? v : pole == 1 ? 1 - u : pole == 2 ? 1 - v : u;
        float w = LAST * t * (1 - t) * d * (1 - d) * (1 - d);
        return point.fma(w * (1 - t), lift[0]).fma(w * t, lift[1]);
    }

    /**
     * Trim four cells around a branch while preserving the guide chord lengths.
     * @param grid destination network
     * @param carrier original network
     * @param parents original patch evaluators
     * @param outer perimeter node indices
     * @param centre junction being subdivided
     * @param root footprint in parameter space
     * @param scale height and local half spans
     * @throws IllegalArgumentException for a missing branch footprint or patch
     */
    public static void attach(ProfileNetwork grid, ProfileNetwork carrier, SurfaceContinuity[] parents,
            int[] outer, int centre, PackedPoints root, Vector3f scale) {
        if (root == null) {
            throw new IllegalArgumentException("A branch needs an elliptical attachment");
        }
        var chart = chart(carrier, parents, outer, centre);
        BiFunction<Float, Float, Vector3f> sample = (x, y) -> {
            int q = x >= 0 ? (y < 0 ? 0 : 1) : (y < 0 ? 3 : 2);
            return chart[q].sample(x < 0 ? 1 + x : x, y < 0 ? 1 + y : y);
        };
        float[] x = new float[ProfileNetwork.ROOTS];
        float[] y = new float[ProfileNetwork.ROOTS];
        for (int[] pair : new int[][] {{0, 3}, {1, 2}, {5, 4}}) {
            int a = pair[0], b = pair[1];
            float width = a == 0 ? 0 : root.get(a, 0) * scale.x / scale.y;
            float chord = root.at(a).distance(root.at(b)) * scale.x;
            float low = 0, high = 1;
            if (Math.abs(width) >= 1 || sample.apply(width, -high).distance(sample.apply(width, high)) <= chord) {
                throw new IllegalArgumentException("Branch exceeds surrounding patches");
            }
            for (int step = 0; step < FIT_STEPS; step++) {
                float mid = (low + high) / 2;
                if (sample.apply(width, -mid).distance(sample.apply(width, mid)) < chord) {
                    low = mid;
                } else {
                    high = mid;
                }
            }
            x[a] = x[b] = width;
            y[a] = -high;
            y[b] = high;
        }
        int[] horizontal = {0, 1, 1, 1, 0, -1, -1, -1};
        int[] vertical = {-1, -1, 0, 1, 1, 1, 0, -1};
        for (int i = 0; i < grid.bridge.length; i++) {
            int start = i, end = (i + 1) % grid.bridge.length;
            int a = grid.bridge[start], b = grid.bridge[end];
            BiFunction<Float, Float, Vector3f> map = (u, v) -> {
                float outerX = horizontal[start] * (1 - u) + horizontal[end] * u;
                float outerY = vertical[start] * (1 - u) + vertical[end] * u;
                double angle = u * Math.PI / 2;
                float tx = x[a] == 0 ? (float) Math.sin(angle) : 1 - (float) Math.cos(angle);
                float ty = x[a] == x[b] ? u : x[a] == 0 ? 1 - (float) Math.cos(angle) : (float) Math.sin(angle);
                float innerX = x[a] + tx * (x[b] - x[a]);
                float innerY = y[a] + ty * (y[b] - y[a]);
                return sample.apply(outerX * (1 - v) + innerX * v, outerY * (1 - v) + innerY * v);
            };
            grid.subdivisions.put(grid.layout.patches.size() + i,
                    new ProfileSubdivision(chart[i / 2], i / 2, i % 2, map));
        }
    }

    /** Collect the four section sectors that share an attachment crossing.
     * @param carrier section network
     * @param parents aligned cubic evaluators
     * @param outer perimeter junctions
     * @param centre shared crossing
     * @return sectors in attachment order
     * @throws IllegalArgumentException for missing sectors
     */
    public static SurfaceContinuity[] chart(ProfileNetwork carrier, SurfaceContinuity[] parents, int[] outer, int centre) {
        SurfaceContinuity[] chart = new SurfaceContinuity[EmbeddedPatch.SIDES];
        for (int quadrant = 0; quadrant < chart.length; quadrant++) {
            int corner = (quadrant + LAST) % EmbeddedPatch.SIDES;
            for (var cell : carrier.layout.patches) {
                if (cell.cornerNodeId(corner) == centre && cell.cornerNodeId((corner + 2) % EmbeddedPatch.SIDES) == outer[2 * quadrant + 1]) {
                    chart[quadrant] = parents[cell.patchId];
                    break;
                }
            }
            if (chart[quadrant] == null) {
                throw new IllegalArgumentException("Missing parent patch for attachment");
            }
        }
        return chart;
    }

    /** Estimate an endpoint derivative along an attachment spoke using a one-sided stencil.
     * @param u origin along the section
     * @param v origin along the rail
     * @param x destination along the section
     * @param y destination along the rail
     * @return derivative with respect to the full spoke interval
     */
    public Vector3f inward(float u, float v, float x, float y) {
        float step = 0.01f;
        float dx = (x - u) * step;
        float dy = (y - v) * step;
        return sample(u + dx, v + dy).mul(4).fma(-3, sample(u, v))
                .sub(sample(u + 2 * dx, v + 2 * dy)).div(2 * step);
    }

    /**
     * Evaluate the section directly, snapping rounded endpoints. Cubic weighting keeps
     * the inner arc's slope and bending off the outer seam.
     * @param u horizontal parameter
     * @param v vertical parameter
     * @return point on the original patch
     */
    public Vector3f sample(float u, float v) {
        if (1 - u == 1) {
            u = 0;
        }
        if (1 - v == 1) {
            v = 0;
        }
        float[] along = {u, v, 1 - u, 1 - v};
        Vector3f point = new Vector3f();
        if (u == 0 || u == 1 || v == 0 || v == 1) {
            int edge = v == 0 ? 0 : u == 1 ? 1 : v == 1 ? 2 : LAST;
            return BezierFit.eval(boundary[edge], along[edge], point);
        }
        if (trimmed()) {
            point.set(collar.apply(u, v));
            for (int side = 1; side <= LAST; side++) {
                float t = along[side];
                float weight = side == 1 ? u : side == 2 ? v * v * v : 1 - u;
                var base = side == 2 ? collar.apply(u, 1f) : collar.apply(side == 1 ? 1f : 0f, v);
                point.fma(weight, BezierFit.eval(boundary[side], t, new Vector3f()).sub(base));
            }
            return point;
        }
        Vector3f bend = new Vector3f();
        for (int side = 0; side <= LAST; side++) {
            float t = along[side];
            float d = along[(side + 1) % EmbeddedPatch.SIDES];
            point.fma(1 - d, BezierFit.eval(boundary[side], t, new Vector3f()))
                    .fma(-(1 - d) * (1 - t), boundary[side][0]);
            if (adjacent[side] != null) {
                blend(point, jet(side, t, bend, null, null, null), bend, t, d);
            }
        }
        return constrainPole(point, u, v);
    }

    /**
     * Identify the section outside an insert.
     * @return whether to evaluate the trimmed domain
     */
    public boolean trimmed() {
        return collar != null;
    }

    /**
     * Restrict the original section to the strip outside the insert. Preserve the
     * shared boundary cubics by interpolating their residuals in sample().
     * @param grid receiving network
     * @param root footprint in local section coordinates
     * @param i starting spoke
     * @param corner outer edge in this section
     */
    public void trim(ProfileNetwork grid, PackedPoints root, int i, int corner) {
        int id = grid.layout.patches.size() + i;
        grid.perimeter.put(id, this);
        grid.perimeterSides.put(id, corner);
        int next = (i + 1) % ProfileNetwork.SPOKES;
        double angle = 2 * Math.PI / ProfileNetwork.SPOKES;
        grid.trims.put(id, (u, v) -> {
            float a = (float) (Math.sin((1 - u) * angle) / Math.sin(angle));
            float b = (float) (Math.sin(u * angle) / Math.sin(angle));
            float x = a * root.get(i, 0) + b * root.get(next, 0) + (i >= 4 ? 1 : 0);
            float y = a * root.get(i, 2) + b * root.get(next, 2) + (i < 2 || i >= 6 ? 1 : 0);
            float[] edge = {u, 1, 1 - u, 0};
            float outerX = edge[corner];
            float outerY = edge[(corner + LAST) % EmbeddedPatch.SIDES];
            return sample(Math.clamp(outerX * (1 - v) + x * v, 0, 1), Math.clamp(outerY * (1 - v) + y * v, 0, 1));
        });
    }

    /**
     * Connect the two derivative evaluators incident to each regular arc.
     *
     * @param network complete cubic arrangement
     * @return evaluators indexed by patch id
     */
    public static SurfaceContinuity[] connect(ProfileNetwork network) {
        var layout = network.layout;
        var cells = new SurfaceContinuity[layout.patches.size()];
        var subdivisions = network.subdivisions;
        int[] first = new int[layout.arcs.size()];
        for (var patch : layout.patches) {
            var cell = new SurfaceContinuity(network, patch);
            cells[patch.patchId] = cell;
            for (int i = 0; i <= LAST; i++) {
                var ids = patch.sideArcIds.get(i);
                if (ids.isEmpty()) {
                    continue;
                }
                int id = ids.getFirst();
                var arc = layout.arcs.get(id);
                var other = cells[arc.leftPatchId == patch.patchId ? arc.rightPatchId : arc.leftPatchId];
                if (other == null) {
                    first[id] = i;
                } else {
                    if (!network.smoothCubic(arc)) {
                        continue;
                    }
                    var sub = subdivisions.get(patch.patchId);
                    var prior = subdivisions.get(arc.leftPatchId == patch.patchId ? arc.rightPatchId : arc.leftPatchId);
                    if (sub != null || prior != null) {
                        if (sub == null || prior == null) {
                            var child = sub == null ? prior : sub;
                            int parentSide = (child.quadrant() + child.half()) % EmbeddedPatch.SIDES;
                            var neighbour = sub == null ? cell : other;
                            int side = sub == null ? i : first[id];
                            neighbour.adjacent[side] = child.parent();
                            neighbour.opposite[side] = parentSide;
                        }
                        continue;
                    }
                    int neighbourId = arc.leftPatchId == patch.patchId ? arc.rightPatchId : arc.leftPatchId;
                    int source = i == 0 && network.perimeter.containsKey(patch.patchId) ? patch.patchId : neighbourId;
                    if ((source == patch.patchId || first[id] == 0) && network.perimeter.containsKey(source)) {
                        cell.reference[i] = other.reference[first[id]] = network.perimeter.get(source);
                        cell.referenceSide[i] = other.referenceSide[first[id]] = network.perimeterSides.get(source);
                        cell.reverse[i] = source != patch.patchId;
                        other.reverse[first[id]] = source == patch.patchId;
                    }
                    cell.adjacent[i] = other;
                    cell.opposite[i] = first[id];
                    other.adjacent[first[id]] = cell;
                    other.opposite[first[id]] = i;
                }
            }
        }
        return cells;
    }

    /**
     * Start with the width-weighted frame. Equalize the two normal accelerations
     * in physical distance units using the Hermite ribbon's second derivative at zero.
     * Use a second-order ribbon so the endpoint tangent planes remain unchanged.
     *
     * @param side perimeter index
     * @param t fraction along that side
     * @param acceleration optional normal acceleration correction
     * @param raw optional uncorrected surface normal
     * @param solved optional final surface normal
     * @return change to the inward derivative
     * @throws IllegalArgumentException if the two transverse derivatives cannot define a plane
     */
    public Vector3f correction(int side, float t, Vector3f acceleration, Vector3f raw, Vector3f solved) {
        return jet(side, t, acceleration, raw, solved, null);
    }

    private Vector3f jet(int side, float t, Vector3f acceleration, Vector3f raw, Vector3f solved, float[] curvatureOut) {
        Vector3f[] edge = boundary[side];
        float s = 1 - t;
        Vector3f tangent = new Vector3f(edge[1]).sub(edge[0]).mul(s * s)
                .fma(2 * s * t, new Vector3f(edge[2]).sub(edge[1]))
                .fma(t * t, new Vector3f(edge[LAST]).sub(edge[2]));
        if (adjacent[side] == null || tangent.lengthSquared() == 0) {
            return new Vector3f();
        }
        float speed = LAST * tangent.length();
        tangent.normalize();
        Vector3f[] derivatives = new Vector3f[2];
        Vector3f[] second = new Vector3f[2];
        for (int i = 0; i < derivatives.length; i++) {
            SurfaceContinuity cell = i == 0 ? this : adjacent[side];
            Vector3f[][] curves = cell.boundary;
            int index = i == 0 ? side : opposite[side];
            float u = i == 0 ? t : s;
            float v = 1 - u;
            if (cell.trimmed() && index == 2) {
                float step = 0.02f;
                var at = cell.sample(v, 1);
                var near = cell.sample(v, 1 - step).sub(at);
                var farSample = cell.sample(v, 1 - 2 * step).sub(at);
                derivatives[i] = new Vector3f(near).mul(4).sub(farSample).div(2 * step);
                second[i] = farSample.fma(-2, near).div(step * step);
                continue;
            }
            Vector3f[] before = curves[(index + LAST) % EmbeddedPatch.SIDES];
            Vector3f[] after = curves[(index + 1) % EmbeddedPatch.SIDES];
            Vector3f[] far = curves[(index + 2) % EmbeddedPatch.SIDES];
            second[i] = new Vector3f(before[1]).sub(before[2]).sub(before[2]).add(before[LAST]).mul(CUBIC_SECOND * v)
                    .fma(CUBIC_SECOND * u, new Vector3f(after[2]).sub(after[1]).sub(after[1]).add(after[0]));
            derivatives[i] = BezierFit.eval(far, v, new Vector3f()).sub(BezierFit.eval(curves[index], u, new Vector3f()))
                    .fma(v * LAST, new Vector3f(before[LAST - 1]).sub(before[LAST]))
                    .fma(u * LAST, new Vector3f(after[1]).sub(after[0]))
                    .fma(-v, new Vector3f(before[0]).sub(before[LAST]))
                    .fma(-u, new Vector3f(after[LAST]).sub(after[0]));
            if (cell.pole >= 0) {
                int relative = (index - cell.pole + EmbeddedPatch.SIDES) % EmbeddedPatch.SIDES;
                if (relative == 2) {
                    second[i].fma(CUBIC_SECOND * u * v * u, cell.lift[0]).fma(CUBIC_SECOND * u * v * v, cell.lift[1]);
                } else {
                    int near = relative == 1 ? 1 : 0;
                    float weight = near == 1 ? u * v * v : v * u * u;
                    derivatives[i].fma(LAST * weight, cell.lift[near]);
                    second[i].fma(CUBIC_SECOND * weight, cell.lift[1 - near]).fma(-2 * CUBIC_SECOND * weight, cell.lift[near]);
                }
            }
        }
        Vector3f inward = derivatives[0];
        Vector3f normal = tangent.cross(new Vector3f(inward).sub(derivatives[1]), new Vector3f()).normalize();
        boolean rim = collar != null && side == 2;
        boolean inner = adjacent[side].collar != null && opposite[side] == 2;
        if (rim || inner) {
            tangent.cross(rim ? inward : derivatives[1], normal).normalize();
        }
        float[] target = null;
        if (reference[side] != null) {
            target = new float[1];
            reference[side].jet(referenceSide[side], reverse[side] ? s : t,
                    acceleration == null ? null : new Vector3f(), normal, normal, target);
        }
        if (!normal.isFinite()) {
            throw new IllegalArgumentException("Collapsed transverse frame on side " + side);
        }
        if (acceleration != null) {
            Vector3f across = normal.cross(tangent, new Vector3f());
            Vector3f low = new Vector3f();
            Vector3f high = new Vector3f();
            float step = Math.min(DIFFERENCE_STEP, Math.min(t, s) / 2);
            jet(side, t - step, null, low, low, null);
            jet(side, t + step, null, high, high, null);
            Vector3f change = high.sub(low).div(2 * step);
            float curvature = -change.dot(tangent) * speed;
            float h = across.dot(inward);
            float k = across.dot(derivatives[1]);
            float first = 0;
            float total = 0;
            float own = 0;
            for (int i = 0; i < derivatives.length; i++) {
                Vector3f direction = derivatives[i];
                float slide = tangent.dot(direction) / speed;
                float bend = normal.dot(second[i]) + RIBBON_SECOND * normal.dot(direction)
                        + slide * (2 * change.dot(direction) + slide * curvature);
                total += bend;
                if (i == 0) {
                    own = bend;
                }
                first += i == 0 ? -bend * k * k : bend * h * h;
            }
            if (curvatureOut != null) {
                curvatureOut[0] = total / (h * h + k * k);
            }
            float correction = first / (h * h + k * k);
            if (rim || inner) {
                correction = rim ? 0 : first / (k * k);
            }
            acceleration.set(normal).mul(target == null ? correction : target[0] * h * h - own);
        }
        Vector3f delta = normal.mul(-inward.dot(normal));
        if (raw != null && solved != null) {
            tangent.cross(inward, raw).normalize();
            tangent.cross(inward.add(delta), solved).normalize();
        }
        return delta;
    }

    /**
     * Couple the two finite transverse stencils at each smooth arc before emitting faces.
     * A shared slope increment moves the first samples in opposite directions in proportion
     * to their physical spans. Reconcile shared corners after crossing spokes,
     * then minimize measured quad bending while keeping boundary positions fixed.
     *
     * @param network solved network
     * @param points pending tessellation
     * @param strips two inward rows indexed by arc, oriented in canonical order
     * @param paths canonical boundary samples
     */
    public static void couple(ProfileNetwork network, PackedPoints points, int[][][] strips, int[][] paths) {
        int samples = paths[0].length - 1;
        if (samples < MIN_GRID) {
            return;
        }
        var perimeter = network.layout.arcs.stream().filter(network::smoothCubic).filter(arc ->
                network.perimeter.containsKey(arc.leftPatchId)
                        && network.layout.patches.get(arc.leftPatchId).sideArcIds.getFirst().contains(arc.arcId)
                || network.perimeter.containsKey(arc.rightPatchId)
                        && network.layout.patches.get(arc.rightPatchId).sideArcIds.getFirst().contains(arc.arcId)).toList();
        for (int sweep = 0; sweep < 2 * SWEEPS; sweep++) {
            for (var arc : sweep < SWEEPS ? network.layout.arcs : perimeter) {
                int id = arc.arcId;
                if (!network.smoothCubic(arc) || network.subdivisions.containsKey(arc.leftPatchId)
                        && network.subdivisions.containsKey(arc.rightPatchId)) {
                    continue;
                }
                int[][] rows = strips[id];
                int[] path = paths[id];
                for (int i = 1; i < samples; i++) {
                    if (rows[0][i] < network.layout.nodes.size() || rows[2][i] < network.layout.nodes.size()) {
                        continue;
                    }
                    Vector3f p = points.at(path[i]);
                    Vector3f a = points.at(rows[0][i]).sub(p);
                    Vector3f b = points.at(rows[2][i]).sub(p);
                    Vector3f tangent = points.at(path[i + 1]).sub(points.at(path[i - 1]));
                    Vector3f normal = tangent.cross(new Vector3f(a).sub(b)).normalize();
                    float h = a.length();
                    float k = b.length();
                    if (!normal.isFinite() || h * k == 0) {
                        continue;
                    }
                    float left = normal.dot(points.at(rows[1][i]).sub(p).fma(-2, a)) / (h * h);
                    float right = normal.dot(points.at(rows[LAST][i]).sub(p).fma(-2, b)) / (k * k);
                    float slope = RELAX * (left - right) * h * k / (h + k);
                    points.set(rows[0][i], a.add(p).fma(slope * h, normal));
                    points.set(rows[2][i], b.add(p).fma(-slope * k, normal));
                }
            }
        }
        for (int sweep = 0; sweep < FRAME_SWEEPS; sweep++) {
            for (var arc : perimeter) {
                int[][] strip = strips[arc.arcId];
                int[] path = paths[arc.arcId];
                for (int i = 0; i < samples; i++) {
                    Vector3f p = points.at(path[i]), q = points.at(path[i + 1]);
                    Vector3f normal = new Vector3f();
                    float jump = 0;
                    float[] spans = new float[2];
                    for (int side = 0; side < 2; side++) {
                        int[] first = strip[2 * side], second = strip[2 * side + 1];
                        var a = points.at(first[i]);
                        var b = points.at(first[i + 1]);
                        var c = points.at(second[i]);
                        var d = points.at(second[i + 1]);
                        Vector3f near = new Vector3f(b).sub(p).cross(new Vector3f(a).sub(q)).normalize();
                        Vector3f far = new Vector3f(d).sub(a).cross(new Vector3f(c).sub(b)).normalize();
                        var step = c.add(d).sub(p).sub(q).mul(0.25f);
                        spans[side] = step.lengthSquared();
                        normal.fma(side == 0 ? 1 : -1, near);
                        jump += far.sub(near).dot(step) / spans[side];
                    }
                    if (!normal.normalize().isFinite() || !Float.isFinite(jump)) {
                        continue;
                    }
                    for (int j = Math.max(i, 1); j <= Math.min(i + 1, samples - 1); j++) {
                        for (int side = 0; side < 2; side++) {
                            int id = strip[2 * side][j];
                            if (id < network.layout.nodes.size()) {
                                continue;
                            }
                            float offset = (side == 0 ? -1 : 1) * jump * spans[side] / 8;
                            points.set(id, points.at(id).fma(offset, normal));
                        }
                    }
                }
            }
        }
    }

    /**
     * Apply a Hermite ribbon with rational corner attenuation. Its transverse derivative
     * is one at this side and zero at all three others, without requiring compatible twists.
     *
     * @param point Coons position, modified in place
     * @param delta derivative correction
     * @param acceleration second derivative correction
     * @param t along-edge parameter
     * @param d inward parameter
     */
    public static void blend(Vector3f point, Vector3f delta, Vector3f acceleration, float t, float d) {
        float span = t * (1 - t);
        float weight = span * span / (span * span + CORNER_WEIGHT * d * d);
        float basis = weight * d * (1 - d) * (1 - d);
        point.fma(basis * (1 - d * d), delta).fma(basis * d * (1 - d) * (1 - d) * (1 - d) * weight / 2, acceleration);
    }
}
