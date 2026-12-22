package ixdar.geometry.mesh.quadlayout.gridmap;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import org.joml.Vector2d;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.field.UvField;
import ixdar.numeric.graph.UnionFind;

/**
 * Develops a regular torus into the plane. A dual spanning tree puts the
 * triangles in a common frame. Removing a primal tree from the remaining
 * edges leaves two generators of the period lattice (MPZ14, Supplement 1).
 */
public final class PeriodicChart {

    private static final int CORNERS = HalfEdgeMesh.TRIANGLE_CORNERS;

    private final HalfEdgeMesh mesh;
    private final UvField uv;
    private final int[] rotation;
    private final Vector2d[] origin;
    private final BitSet crossed = new BitSet();
    private final int[] parent;

    /**
     * Allocates shared unfolding storage for all regular components.
     *
     * @param mesh original field mesh
     * @param uv seamless coordinates on that mesh
     */
    public PeriodicChart(HalfEdgeMesh mesh, UvField uv) {
        this.mesh = mesh;
        this.uv = uv;
        rotation = new int[mesh.faceIdBound()];
        origin = new Vector2d[mesh.faceIdBound()];
        parent = UnionFind.singletons(mesh.vertexIdBound());
    }

    /**
     * Returns the developed coordinates of a triangle corner.
     *
     * @param face source face id
     * @param corner local corner
     * @return position in the component's common frame
     */
    public Vector2d point(int face, int corner) {
        return rotate(new Vector2d(uv.u(face, corner), uv.v(face, corner)), rotation[face]).add(origin[face]);
    }

    private static Vector2d rotate(Vector2d vector, int turns) {
        return switch (turns) {
            case 0 -> vector;
            case 1 -> new Vector2d(-vector.y, vector.x);
            case 2 -> new Vector2d(-vector.x, -vector.y);
            default -> new Vector2d(vector.y, -vector.x);
        };
    }

    private Vector2d local(int face, int vertex) {
        for (int corner = 0; corner < CORNERS; corner++) {
            if (mesh.faceVertexAt(face, corner) == vertex) {
                return new Vector2d(uv.u(face, corner), uv.v(face, corner));
            }
        }
        throw new IllegalStateException("Missing shared endpoint on face " + face);
    }

    /**
     * Samples each connected periodic component once, rejecting holonomy
     * which cannot be represented by a pair of translations.
     *
     * @param reserved active source faces with no motorcycle origins
     * @param target requested spacing in chart coordinates
     * @throws IllegalStateException if the component is not a one-sheeted translation torus
     * @return one wrapped grid per component
     */
    public List<PeriodicGrid> extract(BitSet reserved, double target) {
        List<PeriodicGrid> grids = new ArrayList<>();
        for (int index = reserved.nextSetBit(0); index >= 0; index = reserved.nextSetBit(index + 1)) {
            int seed = mesh.faceIdAt(index);
            if (origin[seed] != null) {
                continue;
            }
            origin[seed] = new Vector2d();
            List<Integer> faces = new ArrayList<>();
            faces.add(seed);
            List<Vector2d> generators = new ArrayList<>(2);
            List<Vector2d> cycles = new ArrayList<>();
            double area = 0;
            for (int cursor = 0; cursor < faces.size(); cursor++) {
                int face = faces.get(cursor);
                Vector2d first = point(face, 0);
                double twiceArea = determinant(point(face, 1).sub(first), point(face, 2).sub(first));
                if (!(twiceArea > 0)) {
                    throw new IllegalStateException("Folded periodic triangle " + face);
                }
                area += twiceArea / 2;
                for (int side = 0; side < CORNERS; side++) {
                    int edge = mesh.faceEdgeAt(face, side);
                    if (crossed.get(edge)) {
                        continue;
                    }
                    crossed.set(edge);
                    int next = mesh.faceAcrossEdge(face, edge);
                    int half = mesh.edgeHalfEdge(edge);
                    int start = mesh.halfEdgeVertex(half);
                    int end = mesh.halfEdgeEndVertex(half);
                    Vector2d base = rotate(local(face, start), rotation[face]).add(origin[face]);
                    Vector2d direction = rotate(local(face, end), rotation[face]).add(origin[face]).sub(base);
                    Vector2d from = local(next, start);
                    Vector2d other = local(next, end).sub(from);
                    int best = 0;
                    double distance = Double.POSITIVE_INFINITY;
                    for (int turn = 0; turn < IntegerGridMap.QUARTER_TURNS; turn++) {
                        double error = rotate(other, turn).distance(direction);
                        if (error < distance) {
                            best = turn;
                            distance = error;
                        }
                    }
                    if (!(distance <= GlobalGridMap.INTEGER_TOLERANCE * direction.length())) {
                        throw new IllegalStateException("Inconsistent seamless edge at face " + face);
                    }
                    if (origin[next] != null && rotation[next] != best) {
                        throw new IllegalStateException("Nontrivial rotational holonomy at face " + face);
                    }
                    rotation[next] = best;
                    Vector2d offset = base.sub(rotate(from, best));
                    if (origin[next] == null) {
                        origin[next] = offset;
                        faces.add(next);
                    } else {
                        Vector2d period = offset.sub(origin[next]);
                        cycles.add(period);
                        if (UnionFind.find(parent, start) == UnionFind.find(parent, end)) {
                            generators.add(period);
                        } else {
                            UnionFind.union(parent, start, end);
                        }
                    }
                }
            }
            if (generators.size() != 2) {
                throw new IllegalStateException("Expected two torus generators at face " + seed);
            }
            Vector2d shortAxis = new Vector2d(generators.get(0));
            Vector2d longAxis = new Vector2d(generators.get(1));
            while (true) {
                if (shortAxis.lengthSquared() > longAxis.lengthSquared()) {
                    Vector2d swap = new Vector2d(shortAxis);
                    shortAxis.set(longAxis);
                    longAxis.set(swap);
                }
                if (!(shortAxis.lengthSquared() > 0) || !longAxis.isFinite()) {
                    throw new IllegalStateException("Dependent torus periods");
                }
                double multiple = Math.rint(shortAxis.dot(longAxis) / shortAxis.lengthSquared());
                if (multiple == 0) {
                    break;
                }
                longAxis.fma(-multiple, shortAxis);
            }
            if (determinant(shortAxis, longAxis) < 0) {
                longAxis.negate();
            }
            double det = determinant(shortAxis, longAxis);
            if (!(Math.abs(det - area) <= GlobalGridMap.INTEGER_TOLERANCE * area)) {
                throw new IllegalStateException("Periodic domain does not cover component once at face " + seed);
            }
            for (Vector2d cycle : cycles) {
                double u = determinant(cycle, longAxis) / det;
                double v = determinant(shortAxis, cycle) / det;
                if (Math.abs(u - Math.rint(u)) > GlobalGridMap.INTEGER_TOLERANCE
                        || Math.abs(v - Math.rint(v)) > GlobalGridMap.INTEGER_TOLERANCE) {
                    throw new IllegalStateException("Inconsistent torus period at face " + seed);
                }
            }
            PeriodicGrid grid = new PeriodicGrid(shortAxis, longAxis, target);
            for (int face : faces) {
                grid.sample(mesh, this, face);
            }
            grid.requireComplete();
            grids.add(grid);
        }
        return grids;
    }

    /**
     * Signed area of a period parallelogram.
     *
     * @param first first side
     * @param second second side
     * @return oriented area
     */
    public static double determinant(Vector2d first, Vector2d second) {
        return first.x * second.y - first.y * second.x;
    }
}
