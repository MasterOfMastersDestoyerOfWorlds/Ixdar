package ixdar.geometry.mesh.data.ops;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleBinaryOperator;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.polygon2d.EarClipping;

/**
 * Cuts a polygon mesh along planes of constant coordinate: each edge crossing a station gets a
 * vertex there and each face is sliced between the vertices a station lands on, so cuts meet across
 * neighbours with no crack. A crossed quad becomes a strip of quads.
 */
public final class MeshSplitAtStations {

    public static final int ON_STATION_ULPS = 4;

    private static final int NONE = -1;

    /** Positions of the output vertices: the input's first, in order, then the cut ones. */
    public PackedPoints positions;

    /** Corner count of each output face. */
    public int[] faceSizes;

    /** Output vertex indices of every face's corners, face by face. */
    public int[] faceCorners;

    /** The input face each output face was sliced from. */
    public int[] sourceFace;

    /**
     * Cuts the mesh at every station its edges cross.
     *
     * @param flat     one point per vertex; not changed
     * @param sizes    corner count of each face
     * @param corners  vertex index of every corner, face by face
     * @param axis     which coordinate (0 x, 1 y, 2 z) the stations are values of
     * @param values    the cutting values, ascending
     * @param tolerance for each value, the straying of the curve's own chords beside it
     * @param straying  how far the bent image of an edge between two coordinates strays from the curve
     * @param slack     straying beyond the tolerance that is still rounding
     */
    public void split(PackedPoints flat, int[] sizes, int[] corners, int axis, double[] values, double[] tolerance,
            DoubleBinaryOperator straying, double slack) {
        StationList stations = new StationList(values, tolerance, straying, slack);
        positions = new PackedPoints(flat.size());
        positions.copyFrom(flat);
        List<Integer> stationOf = new ArrayList<>();
        for (int vertex = 0; vertex < flat.size(); vertex++) {
            stationOf.add(stations.standingOn(flat.get(vertex, axis)));
        }
        Map<Long, int[]> cutsOfEdge = new HashMap<>();
        List<int[]> faces = new ArrayList<>();
        List<Integer> sources = new ArrayList<>();
        int first = 0;
        for (int face = 0; face < sizes.length; face++) {
            List<Integer> loop = new ArrayList<>();
            for (int corner = 0; corner < sizes[face]; corner++) {
                int from = corners[first + corner];
                int to = corners[first + (corner + 1) % sizes[face]];
                loop.add(from);
                int low = Math.min(from, to);
                int high = Math.max(from, to);
                int[] cuts = cutsOfEdge.computeIfAbsent((long) low << Integer.SIZE | high, edge -> {
                    float lowValue = flat.get(low, axis);
                    float highValue = flat.get(high, axis);
                    int[] crossed = stations.cuts(Math.min(lowValue, highValue), Math.max(lowValue, highValue));
                    int[] created = new int[crossed.length];
                    for (int cut = 0; cut < crossed.length; cut++) {
                        int station = crossed[lowValue <= highValue ? cut : crossed.length - 1 - cut];
                        float along = (float) ((stations.values[station] - lowValue) / (highValue - lowValue));
                        created[cut] = positions.append(0f, 0f, 0f);
                        for (int coordinate = 0; coordinate < PackedPoints.XYZ; coordinate++) {
                            positions.set(created[cut], coordinate,
                                    coordinate == axis ? (float) stations.values[station]
                                            : flat.get(low, coordinate)
                                                    + along * (flat.get(high, coordinate) - flat.get(low, coordinate)));
                        }
                        stationOf.add(station);
                    }
                    return created;
                });
                for (int cut = 0; cut < cuts.length; cut++) {
                    loop.add(cuts[from == low ? cut : cuts.length - 1 - cut]);
                }
            }
            first += sizes[face];
            List<List<Integer>> pending = new ArrayList<>();
            pending.add(loop);
            while (!pending.isEmpty()) {
                List<Integer> piece = pending.remove(pending.size() - 1);
                int sliceAt = -1;
                int sliceTo = -1;
                int slicing = Integer.MAX_VALUE;
                for (int at = 0; at < piece.size(); at++) {
                    int station = stationOf.get(piece.get(at));
                    if (station == NONE || station >= slicing) {
                        continue;
                    }
                    List<Integer> onIt = new ArrayList<>();
                    boolean crossingsOnly = true;
                    for (int later = 0; later < piece.size(); later++) {
                        if (stationOf.get(piece.get(later)) == station) {
                            onIt.add(later);
                            crossingsOnly &= piece.get(later) >= flat.size();
                        }
                    }
                    if (onIt.size() % 2 != 0 || onIt.size() > 2 && !crossingsOnly) {
                        continue;
                    }
                    int along = (axis + 1) % PackedPoints.XYZ;
                    int across = (axis + 2) % PackedPoints.XYZ;
                    float alongSpread = Math.abs(positions.get(piece.get(onIt.get(0)), along)
                            - positions.get(piece.get(onIt.get(onIt.size() - 1)), along));
                    float acrossSpread = Math.abs(positions.get(piece.get(onIt.get(0)), across)
                            - positions.get(piece.get(onIt.get(onIt.size() - 1)), across));
                    int sortBy = alongSpread >= acrossSpread ? along : across;
                    onIt.sort(Comparator.comparingDouble(index -> positions.get(piece.get(index), sortBy)));
                    for (int pair = 0; pair + 1 < onIt.size(); pair += 2) {
                        int low = Math.min(onIt.get(pair), onIt.get(pair + 1));
                        int high = Math.max(onIt.get(pair), onIt.get(pair + 1));
                        if (high - low > 1 && high - low < piece.size() - 1) {
                            sliceAt = low;
                            sliceTo = high;
                            slicing = station;
                            break;
                        }
                    }
                }
                boolean leftover = piece.stream().anyMatch(vertex -> vertex >= flat.size());
                if (sliceAt < 0 && leftover) {
                    Vector3f newell = new Vector3f();
                    for (int at = 0; at < piece.size(); at++) {
                        Vector3f here = positions.at(piece.get(at));
                        Vector3f there = positions.at(piece.get((at + 1) % piece.size()));
                        newell.add((here.y - there.y) * (here.z + there.z), (here.z - there.z) * (here.x + there.x),
                                (here.x - there.x) * (here.y + there.y));
                    }
                    int dropped = Math.abs(newell.x) >= Math.abs(newell.y) && Math.abs(newell.x) >= Math.abs(newell.z)
                            ? 0 : Math.abs(newell.y) >= Math.abs(newell.z) ? 1 : 2;
                    double mirror = newell.get(dropped) < 0f ? -1.0 : 1.0;
                    double[] plane = new double[2 * piece.size()];
                    for (int at = 0; at < piece.size(); at++) {
                        plane[2 * at] = mirror * positions.get(piece.get(at), (dropped + 1) % PackedPoints.XYZ);
                        plane[2 * at + 1] = positions.get(piece.get(at), (dropped + 2) % PackedPoints.XYZ);
                    }
                    List<int[]> triangles;
                    try {
                        triangles = EarClipping.ofPoints(plane).build().triangles;
                    } catch (IllegalStateException notSimple) {
                        triangles = List.of();
                    }
                    if (triangles.isEmpty()) {
                        faces.add(piece.stream().mapToInt(Integer::intValue).toArray());
                        sources.add(face);
                    }
                    for (int[] triangle : triangles) {
                        faces.add(new int[] { piece.get(triangle[0]), piece.get(triangle[1]), piece.get(triangle[2]) });
                        sources.add(face);
                    }
                    continue;
                }
                if (sliceAt < 0) {
                    faces.add(piece.stream().mapToInt(Integer::intValue).toArray());
                    sources.add(face);
                    continue;
                }
                List<Integer> outside = new ArrayList<>(piece.subList(sliceTo, piece.size()));
                outside.addAll(piece.subList(0, sliceAt + 1));
                pending.add(outside);
                pending.add(new ArrayList<>(piece.subList(sliceAt, sliceTo + 1)));
            }
        }
        faceSizes = faces.stream().mapToInt(face -> face.length).toArray();
        faceCorners = faces.stream().flatMapToInt(Arrays::stream).toArray();
        sourceFace = sources.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Ascending cutting values with the sag each tolerates, and float-ulp awareness of which a coordinate stands on. */
    private static final class StationList {

        private final double[] values;

        private final double[] tolerance;

        private final DoubleBinaryOperator straying;

        private final double slack;

        StationList(double[] values, double[] tolerance, DoubleBinaryOperator straying, double slack) {
            this.values = values;
            this.tolerance = tolerance;
            this.straying = straying;
            this.slack = slack;
        }

        /** The index of the station within a few ulps of a coordinate, or {@link #NONE}. */
        private int standingOn(float coordinate) {
            int near = Arrays.binarySearch(values, coordinate);
            near = near < 0 ? -near - 1 : near;
            for (int candidate = Math.max(0, near - 1); candidate < Math.min(values.length, near + 1); candidate++) {
                if (Math.abs(values[candidate] - coordinate) <= ON_STATION_ULPS * Math.ulp(coordinate)) {
                    return candidate;
                }
            }
            return NONE;
        }

        /** The stations to cut an edge at: those it crosses away from its ends, or none when its image is true enough. */
        private int[] cuts(float low, float high) {
            int from = Arrays.binarySearch(values, low);
            int to = Arrays.binarySearch(values, high);
            from = from < 0 ? -from - 1 : from;
            to = to < 0 ? -to - 1 : to;
            int[] crossed = new int[Math.max(0, to - from)];
            int kept = 0;
            double allowed = 0.0;
            for (int station = from; station < to; station++) {
                if (values[station] - low > ON_STATION_ULPS * Math.ulp(low)
                        && high - values[station] > ON_STATION_ULPS * Math.ulp(high)) {
                    crossed[kept++] = station;
                    allowed = Math.max(allowed, tolerance[station]);
                }
            }
            return kept > 0 && straying.applyAsDouble(low, high) > allowed + slack ? Arrays.copyOf(crossed, kept)
                    : new int[0];
        }
    }
}
