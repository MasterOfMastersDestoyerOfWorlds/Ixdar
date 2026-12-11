package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;
import java.util.function.DoubleBinaryOperator;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.sweep.CurveRibbon;

/**
 * Bends a mesh to follow a curve: one axis becomes arc length, a second the distance to its side,
 * a third the distance outward, on its moving frame. Edges are cut where the bent image would
 * stray from the curve.
 */
public final class MeshCurveDeform {

    public static final int SEAM_ULPS = 4;

    public static final int ARC = 0;

    public static final int SIDE = 1;

    public static final int DEPTH = 2;

    private static final double SEAM_GAP_FRACTION = 0.25;

    private MeshCurveDeform() {
    }

    /**
     * The mesh bent along the ribbon's curve. Mesh axis {@code axes[0]} (times {@code signs[0]})
     * is arc length from the curve's start, {@code axes[1]} the distance to its side and
     * {@code axes[2]} the distance outward. The winding is reversed when that mapping is a
     * mirror image, so faces keep facing the way they did.
     *
     * @param mesh      the mesh to bend, not empty
     * @param ribbon    the curve and its frame
     * @param axes      the mesh axis (0 x, 1 y, 2 z) for arc length, side and outward, all different
     * @param signs     1 or -1 for each of those
     * @param closeSeam weld the ends when one lap of a closed curve is covered
     * @return the bent mesh, each element's source recorded
     */
    public static HalfEdgeMesh deform(MeshTopology mesh, CurveRibbon ribbon, int[] axes, float[] signs,
            boolean closeSeam) {
        PackedPoints raw = mesh.packedPositions(new int[mesh.vertexIdBound()]);
        PackedPoints flat = new PackedPoints(raw.size());
        double arcMin = Double.POSITIVE_INFINITY;
        double arcMax = Double.NEGATIVE_INFINITY;
        for (int vertex = 0; vertex < raw.size(); vertex++) {
            for (int part = ARC; part <= DEPTH; part++) {
                flat.set(vertex, part, signs[part] * raw.get(vertex, axes[part]));
            }
            arcMin = Math.min(arcMin, flat.get(vertex, ARC));
            arcMax = Math.max(arcMax, flat.get(vertex, ARC));
        }
        double length = ribbon.length;
        boolean closed = ribbon.closed;
        int firstLap = closed ? (int) Math.floor(arcMin / length) : 0;
        int lastLap = closed ? (int) Math.ceil(arcMax / length) : 0;
        double[] cutting = new double[(lastLap - firstLap + 1) * ribbon.lengths.length];
        int cuts = 0;
        for (int lap = firstLap; lap <= lastLap; lap++) {
            for (double station : ribbon.lengths) {
                double at = station + lap * length;
                if (at > arcMin && at < arcMax) {
                    cutting[cuts++] = at;
                }
            }
        }
        double[] stationArcs = Arrays.copyOf(cutting, cuts);
        float[] noSide = new float[3];
        DoubleBinaryOperator straying = (low, high) -> {
            PackedPoints placed = new PackedPoints(3);
            ribbon.place(new double[] { low, 0.5 * (low + high), high }, noSide, noSide, placed);
            return placed.at(1).distance(placed.at(0).add(placed.at(2)).mul(0.5f));
        };
        double[] tolerance = new double[cuts];
        for (int station = 0; station < cuts; station++) {
            double before = station > 0 ? straying.applyAsDouble(stationArcs[station - 1], stationArcs[station]) : 0.0;
            double after = station + 1 < cuts ? straying.applyAsDouble(stationArcs[station], stationArcs[station + 1])
                    : 0.0;
            tolerance[station] = Math.max(before, after);
        }
        int[][] cornerBuffers = mesh.faceCornerBuffers(mesh.activeIndexById());
        MeshSplitAtStations split = new MeshSplitAtStations();
        split.split(flat, cornerBuffers[0], cornerBuffers[1], ARC, stationArcs, tolerance, straying,
                MeshSplitAtStations.ON_STATION_ULPS * Math.ulp((float) length));

        int count = split.positions.size();
        double[] arcs = new double[count];
        float[] sides = new float[count];
        float[] depths = new float[count];
        boolean oneLap = closeSeam && closed
                && Math.abs(arcMax - arcMin - length) <= SEAM_ULPS * Math.ulp((float) (arcMax - arcMin));
        double endTolerance = SEAM_ULPS * Math.ulp((float) Math.max(Math.abs(arcMin), Math.abs(arcMax)));
        int[] starts = new int[count];
        int[] ends = new int[count];
        int startCount = 0;
        int endCount = 0;
        for (int vertex = 0; vertex < count; vertex++) {
            arcs[vertex] = split.positions.get(vertex, ARC);
            sides[vertex] = split.positions.get(vertex, SIDE);
            depths[vertex] = split.positions.get(vertex, DEPTH);
            if (oneLap && Math.abs(arcs[vertex] - arcMin) <= endTolerance) {
                arcs[vertex] = arcMin;
                starts[startCount++] = vertex;
            } else if (oneLap && Math.abs(arcs[vertex] - arcMax) <= endTolerance) {
                arcs[vertex] = arcMin + length;
                ends[endCount++] = vertex;
            }
        }
        PackedPoints bent = new PackedPoints(count);
        ribbon.place(arcs, sides, depths, bent);

        int[] mates = seamMates(bent, Arrays.copyOf(starts, startCount), Arrays.copyOf(ends, endCount));
        int[] weldedInto = new int[count];
        Arrays.setAll(weldedInto, vertex -> vertex);
        for (int start = 0; start < startCount; start++) {
            if (mates[start] >= 0) {
                weldedInto[ends[mates[start]]] = starts[start];
            }
        }
        int[] newIndex = new int[count];
        int kept = 0;
        for (int vertex = 0; vertex < count; vertex++) {
            newIndex[vertex] = weldedInto[vertex] == vertex ? kept++ : -1;
        }
        PackedPoints welded = new PackedPoints(kept);
        int[] sourceVertex = new int[kept];
        for (int vertex = 0; vertex < count; vertex++) {
            if (weldedInto[vertex] == vertex) {
                welded.set(newIndex[vertex], bent.at(vertex));
                sourceVertex[newIndex[vertex]] = vertex < raw.size() ? mesh.vertexIdAt(vertex) : MeshTopology.NONE;
            } else {
                newIndex[vertex] = newIndex[weldedInto[vertex]];
                welded.set(newIndex[vertex], bent.at(vertex).add(bent.at(weldedInto[vertex])).mul(0.5f));
            }
        }
        int inversions = 0;
        for (int first = ARC; first <= DEPTH; first++) {
            for (int later = first + 1; later <= DEPTH; later++) {
                inversions += axes[first] > axes[later] ? 1 : 0;
            }
        }
        boolean mirrored = (inversions % 2 == 0 ? 1f : -1f) * signs[ARC] * signs[SIDE] * signs[DEPTH] < 0f;
        int[] faceCorners = new int[split.faceCorners.length];
        int cursor = 0;
        for (int size : split.faceSizes) {
            for (int corner = 0; corner < size; corner++) {
                faceCorners[cursor + corner] = newIndex[split.faceCorners[cursor + (mirrored ? size - 1 - corner : corner)]];
            }
            cursor += size;
        }
        HalfEdgeMesh bentMesh = HalfEdgeMeshOps.bulkAllocateMixed(welded, split.faceSizes, faceCorners);
        bentMesh.computeNormals();
        int[] sourceFace = new int[split.sourceFace.length];
        for (int face = 0; face < sourceFace.length; face++) {
            sourceFace[face] = mesh.faceIdAt(split.sourceFace[face]);
        }
        bentMesh.recordSources(sourceVertex, null, sourceFace);
        return bentMesh;
    }

    /**
     * Matches the vertices on one end of a bent strip with those on the other that land on the same
     * place: each pair are each other's nearest and nearer than half the gap to either one's nearest
     * neighbour on its own end, so the data's own spacing decides.
     *
     * @param bent   the bent position of every vertex
     * @param starts vertex indices on the first end
     * @param ends   vertex indices on the last end
     * @return per start vertex, the position in {@code ends} of its mate, or -1 when it has none
     */
    private static int[] seamMates(PackedPoints bent, int[] starts, int[] ends) {
        int[] mates = new int[starts.length];
        Arrays.fill(mates, -1);
        int[][] sides = { starts, ends };
        double[][] gaps = { new double[starts.length], new double[ends.length] };
        for (int side = 0; side < sides.length; side++) {
            Arrays.fill(gaps[side], Double.POSITIVE_INFINITY);
            for (int first = 0; first < sides[side].length; first++) {
                for (int second = first + 1; second < sides[side].length; second++) {
                    double squared = bent.distanceSquared(sides[side][second], bent.at(sides[side][first]));
                    gaps[side][first] = Math.min(gaps[side][first], squared);
                    gaps[side][second] = Math.min(gaps[side][second], squared);
                }
            }
        }
        for (int start = 0; start < starts.length; start++) {
            int nearest = -1;
            double nearestSquared = Double.POSITIVE_INFINITY;
            for (int end = 0; end < ends.length; end++) {
                double squared = bent.distanceSquared(ends[end], bent.at(starts[start]));
                if (squared < nearestSquared) {
                    nearestSquared = squared;
                    nearest = end;
                }
            }
            boolean mutual = nearest >= 0;
            for (int other = 0; other < starts.length && mutual; other++) {
                mutual = other == start || bent.distanceSquared(starts[other], bent.at(ends[nearest])) > nearestSquared;
            }
            if (mutual && nearestSquared < SEAM_GAP_FRACTION * Math.min(gaps[0][start], gaps[1][nearest])) {
                mates[start] = nearest;
            }
        }
        return mates;
    }
}
