package ixdar.geometry.mesh.quadlayout.embedding;

import static ixdar.geometry.mesh.quadlayout.embedding.OrderedCrossings.corner;
import static ixdar.geometry.mesh.quadlayout.embedding.OrderedCrossings.require;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;

/**
 * Shortens surviving strips across free vertex fans, then chooses existing
 * vertices or edge splits by shortest path through the ordered crossings.
 * Only the outermost lane on an edge may claim the adjacent vertex.
 */
final class OrderedStripRouting {
    private final SnappingCarve initial;
    private final HalfEdgeMesh mesh;
    private final int[] nodeAt;

    private Map<Long, TreeSet<Double>> order;

    OrderedStripRouting(SnappingCarve initial, int[] nodeAt) {
        this.initial = initial;
        this.nodeAt = nodeAt;
        mesh = initial.topology.copy;
    }

    private TreeSet<Double> edgeOrder(int[] e) {
        return order.computeIfAbsent(SnappingCarve.edgeKey(e), k -> new TreeSet<>());
    }

    private int opposite(int[] e, int v) {
        return e[0] == v ? e[1] : e[0];
    }

    private boolean flip(FaceStripPath path, int i, int v) {
        if (v < 0 || nodeAt[v] >= 0) {
            return false;
        }
        var edgesOnPath = path.crossedEdges;
        var parameters = path.crossingParameters;
        if (i > 0 && path.crossingTouches(i - 1, v)) {
            return false;
        }
        int end = i + 2;
        while (end < edgesOnPath.size() && path.crossingTouches(end, v)) {
            end++;
        }
        int count = end - i, d = mesh.vertexFaceCount(v);
        if (count * 2 <= d || count >= d) {
            return false;
        }
        for (int k = i; k < end; k++) {
            var e = edgesOnPath.get(k);
            var set = edgeOrder(e);
            if ((e[0] == v ? set.first() : set.last()).doubleValue() != parameters.get(k)) {
                return false;
            }
        }
        int f = path.passageFaces.get(i), previous = opposite(edgesOnPath.get(i), v);
        var edges = new ArrayList<int[]>();
        var positions = new ArrayList<Double>();
        var faces = new ArrayList<Integer>();
        var sourceFaces = new ArrayList<Integer>();
        for (int k = 0; k < d - count; k++) {
            int c = corner(mesh, f, v), u = mesh.faceVertexAt(f, (c + 1) % HalfEdgeMesh.TRIANGLE_CORNERS);
            if (u == previous) {
                u = mesh.faceVertexAt(f, (c + 2) % HalfEdgeMesh.TRIANGLE_CORNERS);
            }
            int[] e = {Math.min(u, v), Math.max(u, v)};
            var set = edgeOrder(e);
            double t = set.isEmpty() ? .5 : e[0] == v ? .5 * set.first() : .5 * (1 + set.last());
            if (t <= 0 || t >= 1 || set.contains(t)) {
                return false;
            }
            edges.add(e);
            positions.add(t);
            f = mesh.faceAcrossEdge(f, mesh.edgeBetween(v, u));
            previous = u;
            if (k + 1 < d - count) {
                faces.add(f);
                sourceFaces.add(initial.topology.sourceFaceByCopyFace()[f]);
            }
        }
        require(f == path.passageFaces.get(end), "bad fan");
        for (int k = i; k < end; k++) {
            require(edgeOrder(edgesOnPath.get(k)).remove(parameters.get(k)), "lost order");
        }
        for (int k = 0; k < edges.size(); k++) {
            require(edgeOrder(edges.get(k)).add(positions.get(k)), "tie");
        }
        edgesOnPath.subList(i, end).clear();
        edgesOnPath.addAll(i, edges);
        parameters.subList(i, end).clear();
        parameters.addAll(i, positions);
        path.crossedVertices.subList(i, end).clear();
        path.crossedVertices.addAll(i, Collections.nCopies(edges.size(), -1));
        path.passageFaces.subList(i + 1, end).clear();
        path.passageFaces.addAll(i + 1, faces);
        path.passageSourceFaces.subList(i + 1, end).clear();
        path.passageSourceFaces.addAll(i + 1, sourceFaces);
        return true;
    }

    private void shorten(SnappingCarve carve, ArcNetworkRecarve helper) {
        int flips = 0;
        while (true) {
            order = new HashMap<>();
            int old = flips;
            for (var path : carve.stripByArc) {
                for (int k = 0; k < path.crossedEdges.size(); k++) {
                    require(edgeOrder(path.crossedEdges.get(k)).add(path.crossingParameters.get(k)),
                            "initial tie");
                }
            }
            for (var path : carve.stripByArc) {
                for (int i = 0; i + 1 < path.crossedEdges.size(); i++) {
                    if (flip(path, i, path.sharedCornerAt(i))) {
                        flips++;
                        i = Math.max(-1, i - 3);
                    }
                }
            }
            if (old == flips) {
                break;
            }
            helper.pullStripsTaut();
        }
    }

    private Vector3f point(int v) {
        return mesh.vertexPosition(v, new Vector3f());
    }

    /**
     * Route surviving strips without exchanging lanes.
     * @param helper tautening pass on the same constraint mesh
     */
    public void route(ArcNetworkRecarve helper) {
        SnappingCarve carve = initial;
        shorten(carve, helper);
        boolean[] claimed = new boolean[nodeAt.length];
        for (var path : carve.stripByArc) {
            int n = path.crossedEdges.size();
            if (n == 0) {
                continue;
            }
            int[][] back = new int[n + 1][3];
            double[] cost = {0};
            var previous = new Vector3f[] {point(carve.vertexIdByNode[carve.startNodeByArc[path.arcId]])};
            for (int i = 0; i <= n; i++) {
                var next = new Vector3f[i == n ? 1 : 3];
                double penalty = 0;
                if (i == n) {
                    next[0] = point(carve.vertexIdByNode[carve.endNodeByArc[path.arcId]]);
                } else {
                    int[] e = path.crossedEdges.get(i);
                    var set = edgeOrder(e);
                    double t = path.crossingParameters.get(i);
                    var a = point(e[0]);
                    var b = point(e[1]);
                    if (t == set.first() && !claimed[e[0]] && nodeAt[e[0]] < 0) {
                        next[0] = a;
                    }
                    if (t == set.last() && !claimed[e[1]] && nodeAt[e[1]] < 0) {
                        next[1] = b;
                    }
                    next[2] = new Vector3f(a).lerp(b, .5f);
                    penalty = .23 * a.distance(b);
                }
                double[] c = new double[next.length];
                Arrays.fill(c, Double.POSITIVE_INFINITY);
                for (int k = 0; k < next.length; k++) {
                    if (next[k] != null) {
                        for (int j = 0; j < previous.length; j++) {
                            if (previous[j] != null) {
                                double val = cost[j] + previous[j].distance(next[k]) + (k == 2 ? penalty : 0);
                                if (val < c[k]) {
                                    c[k] = val;
                                    back[i][k] = j;
                                }
                            }
                        }
                    }
                }
                cost = c;
                previous = next;
            }
            int k = back[n][0], last = -1;
            for (int i = n - 1; i >= 0; i--) {
                if (k != 2) {
                    int v = path.crossedEdges.get(i)[k];
                    if (v == last || !claimed[v]) {
                        claimed[v] = true;
                        last = v;
                        path.crossedEdges.set(i, null);
                        path.crossedVertices.set(i, v);
                    } else {
                        last = -1;
                    }
                } else {
                    last = -1;
                }
                k = back[i][k];
            }
        }
        order = null;
    }
}
