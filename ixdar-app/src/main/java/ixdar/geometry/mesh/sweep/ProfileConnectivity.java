package ixdar.geometry.mesh.sweep;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;

/** Resolve local quad edits and branch spokes against the named, unsampled carrier. */
public final class ProfileConnectivity {
    private static final String SPACE = "\\s+";
    private static final String SEPARATOR = "/";
    private static final String STATEMENT = ";";
    private static final String DEFAULT_LINKS = "ABBCDEFF";
    private final Map<String, Integer> named = new HashMap<>();

    /**
     * Replace a region without changing its oriented boundary.
     * @param grid profile before tangent solving
     * @param reflected reverse the winding on the opposite half
     * @param replaced occupied cells, shared with the insert pass
     * @param replace starting corners of the removed cells
     * @param junctions named fractions between existing points
     * @param patches ordered corner lists
     * @throws IllegalArgumentException for inconsistent junctions or patch boundaries
     */
    public ProfileConnectivity(ProfileNetwork grid, boolean reflected, boolean[][] replaced, String replace, String junctions, String patches) {
        var ids = grid.ids;
        var rows = grid.rows;
        var rails = grid.rails;
        var positions = grid.positions;
        int width = ids[0].length;
        for (var row : rows.entrySet()) {
            for (var rail : rails.entrySet()) {
                int col = rail.getValue();
                named.put(row.getKey() + SEPARATOR + rail.getKey(), ids[row.getValue()][reflected ? (width - col) % width : col]);
            }
        }
        if (replace.isEmpty() && patches.isEmpty() && junctions.isEmpty()) {
            return;
        }
        if (replace.isEmpty() || patches.isEmpty()) {
            throw new IllegalArgumentException("Supply both replaced cells and their new quads");
        }
        Set<Long> open = new HashSet<>();
        Set<Long> removed = new HashSet<>();
        Set<Integer> required = new HashSet<>();
        for (String key : replace.split(SPACE)) {
            String[] at = key.split(SEPARATOR);
            if (at.length != 2 || !named.containsKey(key)) {
                throw new IllegalArgumentException("Unknown cell " + key);
            }
            int row = rows.get(at[0]);
            int column = rails.get(at[1]);
            int c = reflected ? width - 1 - column : column;
            if (row == 0 || row >= ids.length - 2 || replaced[row][c]) {
                throw new IllegalArgumentException("Expected a free regular cell at " + key);
            }
            replaced[row][c] = true;
            int next = c + 1 == width ? 0 : c + 1;
            int[] reversed = {ids[row][c], ids[row + 1][c], ids[row + 1][next], ids[row][next]};
            int previous = reversed[reversed.length - 1];
            for (int corner : reversed) {
                required.add(corner);
                removed.add(EdgeKey.directed(previous, corner));
                previous = corner;
            }
        }
        for (long edge : removed) {
            if (!removed.contains(EdgeKey.directed(EdgeKey.maxVertex(edge), EdgeKey.minVertex(edge)))) {
                open.add(edge);
            }
        }
        Set<Integer> allowed = new HashSet<>(required);
        if (!junctions.isEmpty()) {
            for (String statement : junctions.split(STATEMENT)) {
                String[] parts = statement.strip().split(SPACE);
                if (parts.length != 4 || named.containsKey(parts[0]) || !named.containsKey(parts[1]) || !named.containsKey(parts[2])) {
                    throw new IllegalArgumentException("Expected a unique junction name, two endpoints and a fraction");
                }
                float t = Float.parseFloat(parts[3]);
                if (!(t > 0 && t < 1)) {
                    throw new IllegalArgumentException("Junction fraction must be interior");
                }
                int id = grid.add(new Vector3f(positions.get(named.get(parts[1]))).lerp(positions.get(named.get(parts[2])), t));
                named.put(parts[0], id);
                allowed.add(id);
                required.add(id);
            }
        }
        Set<Long> used = new HashSet<>();
        String[] faces = patches.split(STATEMENT);
        for (String face : faces) {
            String[] names = face.strip().split(SPACE);
            if (names.length != EmbeddedPatch.SIDES) {
                throw new IllegalArgumentException("Each patch needs four junctions");
            }
            int[] quad = new int[EmbeddedPatch.SIDES];
            Set<Integer> corners = new HashSet<>();
            for (int i = 0; i < names.length; i++) {
                int id = named.getOrDefault(names[i], -1);
                if (!allowed.contains(id) || !corners.add(id)) {
                    throw new IllegalArgumentException("Repeated or external corner " + names[i]);
                }
                required.remove(id);
                quad[reflected ? names.length - i - 1 : i] = id;
            }
            for (int i = 0; i < quad.length; i++) {
                int a = quad[i], b = quad[(i + 1) % quad.length];
                long edge = EdgeKey.directed(a, b);
                if (!used.add(edge)) {
                    throw new IllegalArgumentException("Repeated oriented patch edge");
                }
                if (!open.remove(EdgeKey.directed(b, a))) {
                    open.add(edge);
                }
            }
            grid.patch(quad[0], quad[1], quad[2], quad[3], 0, ProfileNetwork.RAIL, 0, ProfileNetwork.RAIL);
        }
        if (!open.isEmpty() || !required.isEmpty()) {
            throw new IllegalArgumentException("Replacement must preserve the perimeter and use every junction");
        }
    }

    /**
     * Assign each outside spoke to a root in cyclic order.
     * @param links explicit branch assignments, or empty for the standard symmetric layout
     * @param outer carrier perimeter
     * @param reflected reverse the preceding assignment for the mirrored half
     * @param bridge shared indices for both the topology and surface evaluation
     * @throws IllegalArgumentException for missing or inconsistent assignments
     */
    public void bind(String links, int[] outer, boolean reflected, int[] bridge) {
        if (reflected) {
            int[] forward = bridge.clone();
            for (int i = 0; i < ProfileNetwork.SPOKES; i++) {
                bridge[i] = (ProfileNetwork.ROOTS - forward[(ProfileNetwork.SPOKES - i) % ProfileNetwork.SPOKES]) % ProfileNetwork.ROOTS;
            }
            return;
        }
        if (links.isEmpty()) {
            for (int i = 0; i < ProfileNetwork.SPOKES; i++) {
                bridge[i] = DEFAULT_LINKS.charAt(i) - 'A';
            }
            return;
        }
        Map<Integer, Integer> assignments = new HashMap<>();
        for (String link : links.split(SPACE)) {
            String[] pair = link.split("=");
            if (pair.length != 2 || pair[1].length() != 1 || !named.containsKey(pair[0])
                    || assignments.put(named.get(pair[0]), pair[1].charAt(0) - 'A') != null) {
                throw new IllegalArgumentException("Expected one row/rail=letter per branch neighbour");
            }
        }
        for (int i = 0; i < ProfileNetwork.SPOKES; i++) {
            int root = assignments.getOrDefault(outer[i], -1);
            int expected = DEFAULT_LINKS.charAt(i) - 'A';
            boolean side = i == 2 || i == 6;
            if (assignments.size() != ProfileNetwork.SPOKES || (side
                    ? root != bridge[i - 1] && root != bridge[i - 1] + 1 : root != expected)) {
                throw new IllegalArgumentException("Branch links must walk A through F once with the poles at A and D");
            }
            bridge[i] = root;
        }
    }


    /**
     * Transport the centre frame along the section cubic shared by the two adjacent rows.
     * @param chart four surrounding sections
     * @param across lateral direction
     * @param up vertical direction
     * @param axis scaled depth direction
     * @param t signed section fraction
     * @param height vertical displacement
     * @param depth relative normal offset
     * @return junction on the transported frame
     * @throws IllegalArgumentException when the station extends beyond the section
     */
    public static Vector3f sectionPoint(SurfaceContinuity[] chart, Vector3f across, Vector3f up, Vector3f axis,
            float t, float height, float depth) {
        if (Math.abs(t) > 1) {
            throw new IllegalArgumentException("Section-relative width exceeds the adjacent rail");
        }
        var section = chart[t < 0 ? 2 : 1];
        float u = t < 0 ? 1 + t : t;
        float step = 0.001f;
        var tangent = section.sample(Math.min(1, u + step), 0).sub(section.sample(Math.max(0, u - step), 0)).normalize();
        var rotation = new Quaternionf().rotationTo(across, tangent);
        return section.sample(u, 0).add(new Vector3f(up).mul(height).fma(depth, axis).rotate(rotation));
    }

    /**
     * Resolve a station in a fixed or transported frame, using the signed spans to
     * the original four neighbours even after the outer loop has been replaced.
     * @param grid network receiving junctions
     * @param frame original neighbours in cyclic order
     * @param origin centre of the station
     * @param across lateral chord
     * @param axis scaled normal
     * @param lower lower profile station
     * @param upper upper profile station
     * @param weight optional angular influence
     * @param chart original section sectors
     * @param lift optional vertical adjustment along the section
     * @return ordered junctions on the new ring
     */
    public static int[] ring(ProfileNetwork grid, int[] frame, Vector3f origin, Vector3f across, Vector3f axis,
            Vector3f lower, Vector3f upper, FloatCurveKernel weight, SurfaceContinuity[] chart, FloatCurveKernel lift) {
        Vector3f up = new Vector3f(grid.base.get(frame[4])).sub(grid.base.get(frame[0])).normalize();
        int[] ring = new int[ProfileNetwork.SPOKES];
        for (int i = 0; i < ring.length; i++) {
            double angle = i * Math.PI * 2 / ring.length;
            float x = (float) Math.sin(angle);
            float y = -(float) Math.cos(angle);
            float blend = Math.max(0, y) * (weight == null ? 1 : weight.evaluate(Math.abs(x)));
            float height = lower.y + blend * (upper.y - lower.y);
            float depth = lower.z + blend * blend * (upper.z - lower.z);
            Vector3f lateral = new Vector3f(grid.base.get(frame[x < 0 ? 6 : 2])).sub(origin);
            Vector3f vertical = new Vector3f(grid.base.get(frame[y < 0 ? 0 : 4])).sub(origin);
            if (lift != null) {
                float t = x * lower.x;
                float halfSpan = grid.base.get(frame[4]).distance(grid.base.get(frame[0])) / 2;
                float rise = Math.abs(y) * height * vertical.dot(up) + halfSpan * lift.evaluate(Math.abs(t));
                ring[i] = grid.add(sectionPoint(chart, across, up, axis, t, rise, depth));
                continue;
            }
            ring[i] = grid.add(new Vector3f(origin).fma(Math.abs(x) * lower.x * lateral.dot(across), across)
                    .fma(Math.abs(y) * height * vertical.dot(up), up).fma(depth, axis));
        }
        return ring;
    }
}
