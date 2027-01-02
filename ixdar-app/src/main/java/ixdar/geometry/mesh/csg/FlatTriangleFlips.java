package ixdar.geometry.mesh.csg;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;

/**
 * Cleans a boolean's output of what its float cast leaves: {@link #weld} merges vertices one float
 * apart and {@link #flip} turns each flat triangle across its longest edge.
 */
public final class FlatTriangleFlips {

    /** The kernel's output, whose triangle corners are rewritten in place. */
    public final ManifoldMeshExport solved;

    /** One unit in the last place of the output's largest coordinate: the least two float positions differ by. */
    public final double resolution;

    /**
     * Prepare the cleanup of one output.
     *
     * @param solved the kernel's output, whose {@code triangleCorners} are rewritten in place
     */
    public FlatTriangleFlips(ManifoldMeshExport solved) {
        this.solved = solved;
        double extent = 0;
        for (int slot = 0; slot < solved.vertexProperties.length; slot += solved.propertiesPerVertex) {
            for (int axis = 0; axis < HalfEdgeMesh.TRIANGLE_CORNERS; axis++) {
                extent = Math.max(extent, Math.abs(solved.vertexProperties[slot + axis]));
            }
        }
        resolution = Math.ulp((float) extent);
    }

    /**
     * Merges every pair of vertices within the float resolution of the output's extent when the
     * merge keeps every directed edge unique; the triangles a merge collapses are dropped.
     *
     * @return per triangle, whether a merge dropped it
     */
    public boolean[] weld() {
        int triangleCount = solved.triangleCount();
        long[] corners = solved.triangleCorners;
        int stride = solved.propertiesPerVertex;
        double[] positions = solved.vertexProperties;
        int corner3 = HalfEdgeMesh.TRIANGLE_CORNERS;
        boolean[] dropped = new boolean[triangleCount];
        double weldDistance = resolution * Math.sqrt(corner3);
        Set<Long> used = new HashSet<>();
        for (long vertex : corners) {
            used.add(vertex);
        }
        long[] byX = used.stream().sorted((first, second) -> Float.compare(coordinate(positions, stride, first, 0),
                coordinate(positions, stride, second, 0))).mapToLong(Long::longValue).toArray();
        Map<Long, Long> weldedInto = new HashMap<>();
        for (int first = 0; first < byX.length; first++) {
            for (int second = first + 1; second < byX.length && coordinate(positions, stride, byX[second], 0)
                    - coordinate(positions, stride, byX[first], 0) <= weldDistance; second++) {
                long keep = Math.min(byX[first], byX[second]);
                long drop = Math.max(byX[first], byX[second]);
                while (weldedInto.containsKey(keep)) {
                    keep = weldedInto.get(keep);
                }
                while (weldedInto.containsKey(drop)) {
                    drop = weldedInto.get(drop);
                }
                boolean sameProperties = true;
                for (int channel = corner3; channel < stride; channel++) {
                    sameProperties &= positions[(int) keep * stride + channel] == positions[(int) drop * stride + channel];
                }
                if (keep == drop || !sameProperties
                        || distance(positions, stride, byX[first], byX[second]) > weldDistance) {
                    continue;
                }
                Set<Long> after = new HashSet<>();
                List<Integer> touched = new ArrayList<>();
                boolean unique = true;
                for (int triangle = 0; triangle < triangleCount && unique; triangle++) {
                    long[] renamed = new long[corner3];
                    boolean touches = false;
                    for (int corner = 0; corner < corner3; corner++) {
                        long vertex = corners[triangle * corner3 + corner];
                        renamed[corner] = vertex == drop ? keep : vertex;
                        touches |= vertex == drop || vertex == keep;
                    }
                    if (dropped[triangle] || !touches) {
                        continue;
                    }
                    touched.add(triangle);
                    boolean collapsed = renamed[0] == renamed[1] || renamed[1] == renamed[2]
                            || renamed[0] == renamed[2];
                    for (int corner = 0; corner < corner3 && !collapsed; corner++) {
                        unique &= after.add(edgeKey(renamed[corner], renamed[(corner + 1) % corner3]));
                    }
                }
                if (!unique) {
                    continue;
                }
                weldedInto.put(drop, keep);
                for (int triangle : touched) {
                    for (int corner = 0; corner < corner3; corner++) {
                        if (corners[triangle * corner3 + corner] == drop) {
                            corners[triangle * corner3 + corner] = keep;
                        }
                    }
                    dropped[triangle] = corners[triangle * corner3] == corners[triangle * corner3 + 1]
                            || corners[triangle * corner3 + 1] == corners[triangle * corner3 + 2]
                            || corners[triangle * corner3] == corners[triangle * corner3 + 2];
                }
            }
        }
        return dropped;
    }

    /**
     * Flips every flat triangle across its longest edge that has a neighbour whose flip gives both
     * triangles area and joins no corners already joined. The two new triangles cover the
     * neighbour's surface, so both inherit its finish even across a material seam.
     *
     * @param dropped per triangle, whether {@link #weld} dropped it
     * @param provenance original faces and operands, updated for each changed diagonal
     */
    public void flip(boolean[] dropped, BooleanFaceProvenance provenance) {
        int triangleCount = solved.triangleCount();
        long[] corners = solved.triangleCorners;
        int stride = solved.propertiesPerVertex;
        double[] positions = solved.vertexProperties;
        int corner3 = HalfEdgeMesh.TRIANGLE_CORNERS;
        Map<Long, Integer> across = new HashMap<>();
        for (int triangle = 0; triangle < triangleCount; triangle++) {
            for (int corner = 0; !dropped[triangle] && corner < corner3; corner++) {
                across.put(edgeKey(corners[triangle * corner3 + corner],
                        corners[triangle * corner3 + (corner + 1) % corner3]), triangle);
            }
        }
        boolean flipped = true;
        while (flipped) {
            flipped = false;
            for (int triangle = 0; triangle < triangleCount; triangle++) {
                if (dropped[triangle] || !isFlat(positions, stride, resolution, corners[triangle * corner3],
                        corners[triangle * corner3 + 1], corners[triangle * corner3 + 2])) {
                    continue;
                }
                int longest = 0;
                double longestLength = -1;
                for (int corner = 0; corner < corner3; corner++) {
                    double length = distance(positions, stride, corners[triangle * corner3 + corner],
                            corners[triangle * corner3 + (corner + 1) % corner3]);
                    if (length > longestLength) {
                        longestLength = length;
                        longest = corner;
                    }
                }
                for (int step = 0; step < corner3; step++) {
                    int edge = (longest + step) % corner3;
                    long from = corners[triangle * corner3 + edge];
                    long to = corners[triangle * corner3 + (edge + 1) % corner3];
                    long apex = corners[triangle * corner3 + (edge + 2) % corner3];
                    Integer neighbour = across.get(edgeKey(to, from));
                    long opposite = -1;
                    for (int corner = 0; neighbour != null && corner < corner3; corner++) {
                        long vertex = corners[neighbour * corner3 + corner];
                        if (vertex != from && vertex != to) {
                            opposite = vertex;
                        }
                    }
                    if (neighbour == null || across.containsKey(edgeKey(apex, opposite))
                            || across.containsKey(edgeKey(opposite, apex))
                            || isFlat(positions, stride, resolution, apex, from, opposite)
                            || isFlat(positions, stride, resolution, opposite, to, apex)) {
                        continue;
                    }
                    double[] facing = normal(positions, stride, to, from, opposite);
                    double[] first = normal(positions, stride, apex, from, opposite);
                    double[] second = normal(positions, stride, opposite, to, apex);
                    if (first[0] * facing[0] + first[1] * facing[1] + first[2] * facing[2] <= 0
                            || second[0] * facing[0] + second[1] * facing[1] + second[2] * facing[2] <= 0) {
                        continue;
                    }
                    provenance.faceSourceQuad[triangle] = provenance.faceSourceQuad[neighbour];
                    provenance.faceSourceOperand[triangle] = provenance.faceSourceOperand[neighbour];
                    provenance.faceOrigin[triangle] = MeshBooleanResult.ORIGIN_NEW;
                    provenance.faceOrigin[neighbour] = MeshBooleanResult.ORIGIN_NEW;
                    across.remove(edgeKey(from, to));
                    across.remove(edgeKey(to, apex));
                    across.remove(edgeKey(apex, from));
                    across.remove(edgeKey(to, from));
                    across.remove(edgeKey(from, opposite));
                    across.remove(edgeKey(opposite, to));
                    corners[triangle * corner3] = apex;
                    corners[triangle * corner3 + 1] = from;
                    corners[triangle * corner3 + 2] = opposite;
                    corners[neighbour * corner3] = opposite;
                    corners[neighbour * corner3 + 1] = to;
                    corners[neighbour * corner3 + 2] = apex;
                    across.put(edgeKey(apex, from), triangle);
                    across.put(edgeKey(from, opposite), triangle);
                    across.put(edgeKey(opposite, apex), triangle);
                    across.put(edgeKey(opposite, to), neighbour);
                    across.put(edgeKey(to, apex), neighbour);
                    across.put(edgeKey(apex, opposite), neighbour);
                    flipped = true;
                    break;
                }
            }
        }
    }

    private static long edgeKey(long from, long to) {
        return from << Integer.SIZE | to;
    }

    private static float coordinate(double[] positions, int stride, long vertex, int axis) {
        return (float) positions[(int) vertex * stride + axis];
    }

    /**
     * Whether a triangle's area is lost in the rounding of its float coordinates: its cross
     * product is no longer than the noise those coordinates' last bit makes along its two edges.
     *
     * @param positions vertex property table
     * @param stride doubles per vertex in {@code positions}
     * @param resolution one unit in the last place of the largest coordinate
     * @param a first corner's vertex
     * @param b second corner's vertex
     * @param c third corner's vertex
     * @return true when the triangle is flat at float precision
     */
    private static boolean isFlat(double[] positions, int stride, double resolution, long a, long b, long c) {
        double[] cross = normal(positions, stride, a, b, c);
        double roundingNoise = resolution
                * (distance(positions, stride, a, b) + distance(positions, stride, a, c));
        return Math.sqrt(cross[0] * cross[0] + cross[1] * cross[1] + cross[2] * cross[2]) <= roundingNoise;
    }

    /**
     * A triangle's unnormalised normal from its float coordinates, so a flip can be refused when a
     * new triangle would face against the neighbour it replaces and fold the surface.
     *
     * @param positions vertex property table
     * @param stride doubles per vertex in {@code positions}
     * @param a first corner's vertex
     * @param b second corner's vertex
     * @param c third corner's vertex
     * @return the cross product of {@code b - a} and {@code c - a}
     */
    private static double[] normal(double[] positions, int stride, long a, long b, long c) {
        double[] ab = new double[HalfEdgeMesh.TRIANGLE_CORNERS];
        double[] ac = new double[HalfEdgeMesh.TRIANGLE_CORNERS];
        for (int axis = 0; axis < HalfEdgeMesh.TRIANGLE_CORNERS; axis++) {
            ab[axis] = (double) coordinate(positions, stride, b, axis) - coordinate(positions, stride, a, axis);
            ac[axis] = (double) coordinate(positions, stride, c, axis) - coordinate(positions, stride, a, axis);
        }
        return new double[] {ab[1] * ac[2] - ab[2] * ac[1], ab[2] * ac[0] - ab[0] * ac[2], ab[0] * ac[1] - ab[1] * ac[0]};
    }

    private static double distance(double[] positions, int stride, long from, long to) {
        double squared = 0;
        for (int axis = 0; axis < HalfEdgeMesh.TRIANGLE_CORNERS; axis++) {
            double delta = (double) coordinate(positions, stride, to, axis) - coordinate(positions, stride, from, axis);
            squared += delta * delta;
        }
        return Math.sqrt(squared);
    }
}
