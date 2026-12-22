package ixdar.geometry.mesh.quadlayout.embedding;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.TreeSet;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;

/**
 * Contracts zero arcs before inserting physical edges. Triangle and vertex disks
 * share ports with opposite crossing order. Signed one-based arc numbers encode direction.
 */
public final class OrderedCrossings {
    private static final int PORTS = 2 * HalfEdgeMesh.TRIANGLE_CORNERS;

    private CrossingPort[][] disks;
    private StripCrossing[] start, end;
    private int[] nodeAt, vertex, lengths, left, right;
    private boolean[] fixed;
    private boolean[] feature;
    private boolean[] onCurve;
    private int vertexBound;
    private long lanes;
    private HalfEdgeMesh mesh;
    private ArcNetwork network;
    private int[] sideIndex;
    private ArrayList<TreeSet<Integer>> patches = new ArrayList<>();
    private TreeSet<CollapsePriority> queue = new TreeSet<>(Comparator.comparingLong(CollapsePriority::cost).thenComparingInt(CollapsePriority::id));
    private TreeSet<Integer> ready = new TreeSet<>();
    private HashSet<Integer> dirty = new HashSet<>();
    private int[] degree;
    private CollapsePriority[] keys;
    private SnappingCarve initial;
    private int[] fanSizes;

    /**
     * Check a combinatorial invariant before materializing the graph.
     * @param c condition to enforce
     * @param msg failure detail
     * @throws IllegalStateException when the invariant fails
     */
    public static void require(boolean c, String msg) {
        if (!c) {
            throw new IllegalStateException(msg);
        }
    }

    private int arcIndex(int a) {
        return Math.abs(a) - 1;
    }

    private StripCrossing endpoint(int a) {
        return a > 0 ? start[a - 1] : end[-a - 1];
    }

    /**
     * Resolve a vertex in a triangle of the constraint mesh.
     * @param mesh constraint mesh
     * @param f face id
     * @param v vertex id
     * @return local corner
     * @throws IllegalStateException if the vertex is absent
     */
    public static int corner(HalfEdgeMesh mesh, int f, int v) {
        for (int i = 0; i < HalfEdgeMesh.TRIANGLE_CORNERS; i++) {
            if (mesh.faceVertexAt(f, i) == v) {
                return i;
            }
        }
        throw new IllegalStateException("no corner " + f + " " + v);
    }

    private CrossingPort cornerPort(int f, int v) {
        return disks[vertexBound + f][2 * corner(mesh, f, v)];
    }

    private CrossingPort edgePort(int f, int a, int b) {
        int j = corner(mesh, f, a);
        return disks[vertexBound + f][2 * ((mesh.faceVertexAt(f, (j + 1) % HalfEdgeMesh.TRIANGLE_CORNERS) == b) ? j : corner(mesh, f, b)) + 1];
    }

    private void buildDisks(SnappingCarve carve) {
        mesh = carve.topology.copy;
        vertexBound = mesh.vertexIdBound();
        disks = new CrossingPort[vertexBound + mesh.faceIdBound()][];
        for (int i = 0; i < mesh.faceCount(); i++) {
            int f = mesh.faceIdAt(i);
            CrossingPort[] ps = disks[vertexBound + f] = new CrossingPort[PORTS];
            for (int k = 0; k < PORTS; k++) {
                ps[k] = new CrossingPort(vertexBound + f, k);
            }
        }
        for (int v = 0; v < vertexBound; v++) {
            int f = mesh.vertexFaceAt(v, 0);
            CrossingPort[] ps = disks[v] = new CrossingPort[mesh.vertexFaceCount(v)];
            for (int k = 0; k < ps.length; k++) {
                CrossingPort p = ps[k] = new CrossingPort(v, k);
                CrossingPort c = cornerPort(f, v);
                require(c.other == null, "pinched vertex");
                p.link(c);
                int previous = mesh.faceVertexAt(f, (corner(mesh, f, v) + 2) % HalfEdgeMesh.TRIANGLE_CORNERS);
                CrossingPort e = edgePort(f, previous, v);
                f = mesh.faceAcrossEdge(f, mesh.edgeBetween(previous, v));
                require(f >= 0, "open mesh");
                e.link(edgePort(f, previous, v));
            }
        }
        nodeAt = new int[vertexBound];
        Arrays.fill(nodeAt, -1);
        vertex = carve.vertexIdByNode.clone();
        fixed = new boolean[vertex.length];
        for (var n : network.nodes) {
            nodeAt[vertex[n.nodeId]] = n.nodeId;
            fixed[n.nodeId] = n.critical || n.border || n.singularityIndex4 != 0;
        }
        int size = network.arcs.size();
        start = new StripCrossing[size];
        end = new StripCrossing[size];
        lengths = new int[size];
        left = new int[size];
        right = new int[size];
        Arrays.fill(left, -1);
        Arrays.fill(right, -1);
        Set<Integer> featureTraces = new HashSet<>();
        for (var trace : network.traces) {
            if (trace.featureTrace) {
                featureTraces.add(trace.traceId);
            }
        }
        feature = new boolean[size];
        onCurve = new boolean[vertexBound];
        for (var a : network.arcs) {
            int i = a.arcId;
            lengths[i] = a.quantizedLength;
            var path = carve.stripByArc.get(i);
            int u = vertex[a.startNodeId], v = vertex[a.endNodeId];
            feature[i] = a.feature || featureTraces.contains(a.traceId);
            if (feature[i]) {
                onCurve[u] = true;
                onCurve[v] = true;
            }
            int f = path.passageFaces.get(0);
            StripCrossing x = start[i] = add(cornerPort(f, u).other, i + 1);
            for (int k = 0; k < path.crossedEdges.size(); k++) {
                f = path.passageFaces.get(k);
                var e = path.crossedEdges.get(k);
                if (e == null) {
                    int mid = path.crossedVertices.get(k);
                    x = append(x, cornerPort(f, mid));
                    x = append(x, cornerPort(path.passageFaces.get(k + 1), mid).other);
                } else {
                    CrossingPort port = edgePort(f, e[0], e[1]);
                    x = append(x, port);
                    double t = path.crossingParameters.get(k);
                    x.position = mesh.faceVertexAt(f, port.slot / 2) == e[0] ? t : 1 - t;
                    x.mate.position = 1 - x.position;
                }
            }
            end[i] = append(x, cornerPort(path.passageFaces.getLast(), v)).mate;
            carve.stripByArc.set(i, null);
        }
        carve.stripByArc.clear();
        for (int parity = 1; parity >= 0; parity--) {
            for (int f = vertexBound; f < disks.length; f++) {
                if (disks[f] == null) {
                    continue;
                }
                for (int k = parity; k < PORTS; k += 2) {
                    CrossingPort p = disks[f][k];
                    if (parity == 1) {
                        if (p.disk < p.other.disk) {
                            p.lanes.sort(Comparator.comparingDouble(x -> x.position));
                            mirrorLanes(p);
                        }
                    } else {
                        p.lanes.sort(Comparator.comparingInt(
                                (StripCrossing x) -> Math.floorMod(x.turn.p.slot - p.slot, PORTS))
                                .thenComparingInt(x -> x.turn.rank).reversed());
                        mirrorLanes(p);
                    }
                    if (parity == 1) {
                        for (int j = 0; j < p.lanes.size(); j++) {
                            p.lanes.get(j).rank = j;
                        }
                    }
                }
            }
        }
    }

    private void mirrorLanes(CrossingPort p) {
        p.other.lanes.clear();
        for (var x : p.lanes.reversed()) {
            p.other.lanes.add(x.mate);
        }
    }

    private StripCrossing add(CrossingPort p, int a) {
        StripCrossing x = new StripCrossing(p, a);
        p.lanes.add(x);
        p.other.lanes.add(x.cross());
        lanes++;
        return x;
    }

    private StripCrossing append(StripCrossing previous, CrossingPort p) {
        StripCrossing x = add(p, previous.arc);
        previous.mate.pair(x);
        return x;
    }

    private ArrayList<StripCrossing> spokes(int v) {
        ArrayList<StripCrossing> r = new ArrayList<>();
        for (CrossingPort p : disks[v]) {
            for (StripCrossing x : p.lanes) {
                if (x.turn == null) {
                    r.add(x);
                }
            }
        }
        return r;
    }

    private void remove(StripCrossing x) {
        require(x.p.lanes.remove(x) && x.mate.p.lanes.remove(x.mate), "missing");
        lanes--;
    }

    /** Replace each crossing along the retiring arc by the moving node's remaining fan, in cyclic order. */
    private void spliceFan(int signed) {
        StripCrossing channel = endpoint(signed);
        int u = channel.p.disk, v = endpoint(-signed).p.disk;
        require(u != v && lengths[arcIndex(signed)] == 0, "loop or nonzero");
        var fan = spokes(u);
        Collections.rotate(fan, -fan.indexOf(channel));
        require(fan.removeFirst() == channel, "spoke");
        StripCrossing[] tail = fan.toArray(StripCrossing[]::new);
        for (StripCrossing x = channel; x != null; x = x.mate.turn) {
            int k = x.p.lanes.indexOf(x);
            int h = x.mate.p.lanes.indexOf(x.mate);
            remove(x);
            for (int j = 0; j < tail.length; j++) {
                StripCrossing y = new StripCrossing(x.p, -fan.get(j).arc);
                tail[j].pair(y);
                x.p.lanes.add(k, y);
                tail[j] = y.cross();
                x.mate.p.lanes.add(h + j, tail[j]);
                lanes++;
            }
        }
        for (StripCrossing x : tail) {
            if (x.arc > 0) {
                start[x.arc - 1] = x;
            } else {
                end[-x.arc - 1] = x;
            }
        }
        nodeAt[u] = -1;
        start[arcIndex(signed)] = end[arcIndex(signed)] = null;
    }

    /** Noninterleaving turns must cancel like balanced parentheses around each disk. */
    private void verify() {
        long seen = 0;
        for (CrossingPort[] disk : disks) {
            if (disk != null) {
                var stack = new ArrayDeque<StripCrossing>();
                for (CrossingPort p : disk) {
                    int n = p.lanes.size();
                    require(n == p.other.lanes.size(), "size");
                    for (int i = 0; i < n; i++) {
                        StripCrossing x = p.lanes.get(i);
                        require(x.mate == p.other.lanes.get(n - i - 1), "lane reversal");
                        if (x.turn == null) {
                            require(nodeAt[p.disk] >= 0 && endpoint(x.arc) == x && stack.isEmpty(),
                                    "spoke obstructed");
                        } else {
                            require(x.turn.turn == x && x.arc == -x.turn.arc, "turn");
                            if (stack.peek() == x.turn) {
                                stack.pop();
                            } else {
                                stack.push(x);
                            }
                        }
                        seen++;
                    }
                }
                if (!stack.isEmpty()) {
                    throw new IllegalStateException("crossing disk=" + disk[0].disk + " slots="
                            + Arrays.stream(disk)
                                    .map(p -> p.lanes.stream().limit(12).map(x -> x.arc).toList())
                                    .toList());
                }
            }
        }
        require(seen == 2 * lanes, "lane count");
        long visited = 0;
        for (int i = 0; i < start.length; i++) {
            if (start[i] != null) {
                StripCrossing x = start[i];
                for (;;) {
                    require(++visited <= lanes && x.arc == i + 1, "broken path");
                    if (x.mate.turn == null) {
                        require(x.mate == end[i], "end");
                        break;
                    }
                    x = x.mate.turn;
                }
            }
        }
        require(visited == lanes, "lost path");
    }

    private int incidentPatch(int a) {
        return a > 0 ? left[a - 1] : right[-a - 1];
    }

    private void incidentPatch(int a, int p) {
        if (a > 0) {
            left[a - 1] = p;
        } else {
            right[-a - 1] = p;
        }
    }

    private void labelSides() {
        sideIndex = new int[2 * start.length + 1];
        for (var patch : network.patches) {
            var ids = new ArrayList<Integer>();
            for (var side : patch.sideArcIds) {
                ids.addAll(side);
            }
            for (int k = 0; k < ids.size(); k++) {
                int i = ids.get(k), j = ids.get((k + 1) % ids.size());
                var a = network.arcs.get(i);
                var b = network.arcs.get(j);
                boolean plus = a.endNodeId == b.startNodeId || a.endNodeId == b.endNodeId;
                int sign = plus ? i + 1 : -i - 1;
                incidentPatch(sign, patch.patchId);
                for (int z = 0; z < 4; z++) {
                    if (patch.sideArcIds.get(z).contains(i)) {
                        sideIndex[start.length + sign] = z;
                    }
                }
            }
        }
    }

    private void verifyFans() {
        for (int v = 0; v < vertexBound; v++) {
            if (nodeAt[v] >= 0) {
                var fan = spokes(v);
                for (int j = 0; j < fan.size(); j++) {
                    int a = fan.get(j).arc, b = fan.get((j + 1) % fan.size()).arc;
                    if (incidentPatch(a) != incidentPatch(-b)) {
                        throw new IllegalStateException("rotation v=" + v + " fan="
                                + fan.stream()
                                        .map(x
                                                -> x.arc + "[" + incidentPatch(x.arc) + ","
                                                        + incidentPatch(-x.arc) + "]")
                                        .toList());
                    }
                }
            }
        }
    }

    private void index() {
        for (var p : network.patches) {
            patches.add(new TreeSet<>());
        }
        for (int i = 0; i < start.length; i++) {
            patches.get(left[i]).add(i + 1);
            patches.get(right[i]).add(-i - 1);
        }
    }

    private void removeArc(int a) {
        dirty.add(incidentPatch(a));
        dirty.add(incidentPatch(-a));
        if (keys[arcIndex(a)] != null) {
            queue.remove(keys[arcIndex(a)]);
        }
        patches.get(incidentPatch(a)).remove(a);
        patches.get(incidentPatch(-a)).remove(-a);
        if (endpoint(a) != null) {
            int id = arcIndex(a);
            for (StripCrossing x = start[id]; x != null; x = x.mate.turn) {
                remove(x);
            }
            start[id] = end[id] = null;
        }
    }

    private void merge(int a) {
        int p = incidentPatch(a), q = incidentPatch(-a);
        require(p != q, "self adjacent");
        removeArc(a);
        for (int x : patches.get(p)) {
            incidentPatch(x, q);
            sideIndex[start.length + x] = sideIndex[start.length - a];
            patches.get(q).add(x);
        }
        patches.get(p).clear();
    }

    private boolean allZero(int p) {
        for (int a : patches.get(p)) {
            if (lengths[arcIndex(a)] != 0) {
                return false;
            }
        }
        return true;
    }

    private void collapse(int a) {
        if (endpoint(a).p.disk == endpoint(-a).p.disk) {
            if (!allZero(incidentPatch(a))) {
                a = -a;
            }
            require(allZero(incidentPatch(a)), "nonpinched loop");
            merge(a);
        } else {
            int l = incidentPatch(a), r = incidentPatch(-a);
            spliceFan(a);
            removeArc(a);
            for (int p : new int[] {l, r}) {
                while (patches.get(p).size() == 1) {
                    int last = patches.get(p).first();
                    require(lengths[arcIndex(last)] == 0 && endpoint(last).p.disk == endpoint(-last).p.disk,
                            "monogon");
                    p = incidentPatch(-last);
                    merge(last);
                }
            }
        }
    }

    private int redundantArc(int p) {
        for (int a : patches.get(p)) {
            if (lengths[arcIndex(a)] <= 0) {
                return 0;
            }
        }
        int x = patches.get(p).first(), y = patches.get(p).last();
        if (feature[arcIndex(x)] != feature[arcIndex(y)]) {
            return feature[arcIndex(x)] ? y : x;
        }
        return Math.abs(x) > Math.abs(y) ? x : y;
    }

    private void updatePriority(int i) {
        if (keys[i] != null) {
            queue.remove(keys[i]);
        }
        if (start[i] == null || lengths[i] != 0) {
            return;
        }
        int a = start[i].p.disk, b = end[i].p.disk;
        int d1 = fixed[nodeAt[a]] || onCurve[a] && !feature[i] ? Integer.MAX_VALUE : degree[a];
        int d2 = fixed[nodeAt[b]] || onCurve[b] && !feature[i] ? Integer.MAX_VALUE : degree[b];
        if (a != b && Math.min(d1, d2) == Integer.MAX_VALUE) {
            return;
        }
        int sign = a == b || d1 < d2 || d1 == d2 && nodeAt[a] < nodeAt[b] ? 1 : -1;
        int crossings = 0;
        for (StripCrossing x = start[i]; x != null; x = x.mate.turn) {
            crossings++;
        }
        long cost = a == b ? -1 : ((long) Math.min(d1, d2) << 32) + crossings;
        keys[i] = new CollapsePriority(cost, i, (i + 1) * sign);
        queue.add(keys[i]);
    }

    /** Retire positive bigons first, then move the cheaper noncritical fan. */
    private void contractZeroArcs() {
        degree = new int[vertexBound];
        keys = new CollapsePriority[start.length];
        for (int i = 0; i < start.length; i++) {
            degree[start[i].p.disk]++;
            degree[end[i].p.disk]++;
        }
        for (int i = 0; i < start.length; i++) {
            updatePriority(i);
        }
        for (int p = 0; p < patches.size(); p++) {
            dirty.add(p);
        }
        for (int iter = 0;; iter++) {
            require(iter <= start.length, "not retiring arcs");
            for (int p : dirty) {
                if (patches.get(p).size() == 2 && redundantArc(p) != 0) {
                    ready.add(p);
                } else {
                    ready.remove(p);
                }
            }
            dirty.clear();
            if (ready.isEmpty() && queue.isEmpty()) {
                break;
            }
            boolean patch = !ready.isEmpty();
            int a = patch ? redundantArc(ready.first()) : queue.first().signed();
            int u = endpoint(a).p.disk, v = endpoint(-a).p.disk;
            if (patch) {
                merge(a);
            } else {
                collapse(a);
            }
            for (int w : new int[] {u, v}) {
                if (nodeAt[w] >= 0) {
                    var edges = spokes(w);
                    degree[w] = edges.size();
                    for (StripCrossing x : edges) {
                        updatePriority(arcIndex(x.arc));
                    }
                }
            }
        }
        verify();
        verifyFans();
        for (int i = 0; i < start.length; i++) {
            require(start[i] == null || lengths[i] > 0, "remaining zero arc " + i);
        }
    }

    private void face(FaceStripPath strip, int f) {
        strip.passageFaces.add(f);
        strip.passageSourceFaces.add(initial.topology.sourceFaceByCopyFace()[f]);
    }

    private void cross(FaceStripPath strip, CrossingPort port, double t) {
        int f = port.disk - vertexBound, j = port.slot / 2;
        require(strip.passageFaces.getLast() == f, "wrong face");
        int a = mesh.faceVertexAt(f, j), b = mesh.faceVertexAt(f, (j + 1) % HalfEdgeMesh.TRIANGLE_CORNERS);
        strip.crossedEdges.add(new int[] {Math.min(a, b), Math.max(a, b)});
        strip.crossedVertices.add(-1);
        strip.crossingParameters.add(a < b ? t : 1 - t);
        face(strip, port.other.disk - vertexBound);
    }

    private void detour(FaceStripPath strip, StripCrossing entry) {
        StripCrossing exit = entry.turn;
        int v = entry.p.disk, i = entry.p.slot, j = exit.p.slot;
        double r = .24 * (1 - Math.abs(exit.rank - entry.rank) / (1. + fanSizes[v]));
        for (int k = i; k != j; k += Integer.signum(j - i)) {
            CrossingPort c = disks[v][k].other;
            CrossingPort p = disks[c.disk][(c.slot + (j > i ? 5 : 1)) % PORTS];
            cross(strip, p, j > i ? 1 - r : r);
        }
    }

    private int nextArc(int a) {
        StripCrossing back = endpoint(-a);
        var fan = spokes(back.p.disk);
        return fan.get(Math.floorMod(fan.indexOf(back) - 1, fan.size())).arc;
    }

    /** Only surviving paths acquire physical vertices. Reconstruct patch sides from their rotations. */
    private ArcNetwork materialize() {
        var top = initial.topology;
        var result = new ArcNetwork(top);
        result.periodicFaces = network.periodicFaces;
        result.featureSpanByEdgeId = network.featureSpanByEdgeId;
        Arrays.fill(top.ownerNodeByCopyVertex(), -1);
        var carve = new SnappingCarve(top);
        int[] newNode = new int[vertexBound], newArc = new int[start.length];
        carve.vertexIdByNode = new int[vertexBound];
        carve.stripByArc = new ArrayList<>();
        carve.startNodeByArc = new int[start.length];
        carve.endNodeByArc = new int[start.length];
        fanSizes = new int[vertexBound];
        for (int v = 0; v < vertexBound; v++) {
            if (nodeAt[v] >= 0) {
                int id = result.addNode(nodeAt[v], v, fixed[nodeAt[v]], false);
                newNode[v] = id;
                carve.vertexIdByNode[id] = v;
            }
            for (CrossingPort p : disks[v]) {
                for (StripCrossing x : p.lanes) {
                    x.rank = fanSizes[v]++;
                }
            }
        }
        for (int f = vertexBound; f < disks.length; f++) {
            if (disks[f] != null) {
                for (CrossingPort p : disks[f]) {
                    if (p.slot % 2 == 1) {
                        int k = 0;
                        for (StripCrossing x : p.lanes) {
                            x.position = .25 + .5 * (++k) / (p.lanes.size() + 1.);
                        }
                    }
                }
            }
        }
        int dense = 0;
        for (int i = 0; i < start.length; i++) {
            if (start[i] != null) {
                int id = newArc[i] = dense++;
                var strip = new FaceStripPath(top, id);
                carve.stripByArc.add(strip);
                StripCrossing first = start[i];
                carve.startNodeByArc[id] = newNode[first.p.disk];
                carve.endNodeByArc[id] = newNode[end[i].p.disk];
                face(strip, first.mate.p.disk - vertexBound);
                for (StripCrossing x = first.mate.turn; x != null;) {
                    if (x.p.slot % 2 == 1) {
                        cross(strip, x.p, x.position);
                        x = x.mate.turn;
                    } else if (x.mate.turn == null) {
                        break;
                    } else {
                        detour(strip, x.mate);
                        x = x.mate.turn.mate.turn;
                    }
                }
            }
        }
        carve.constraintFaceCount = mesh.faceCount();
        carve.constraintVertexCount = mesh.vertexCount();
        var helper = new ArcNetworkRecarve(result, network.sourceMesh);
        helper.snapping = carve;
        helper.fresh = top;
        helper.pullStripsTaut();
        new OrderedStripRouting(carve, nodeAt).route(helper);
        carve.tagSourceEdges().carve();
        mesh.computeNormals();
        for (int i = 0; i < start.length; i++) {
            if (start[i] != null) {
                int id = newArc[i];
                var path = carve.pathByArc[id].copyVertexPath;
                require(new HashSet<>(path).size()
                                == path.size()
                                        + (carve.startNodeByArc[id] == carve.endNodeByArc[id] ? -1 : 0),
                        "path repeats " + i);
                result.addArc(i, carve.startNodeByArc[id], carve.endNodeByArc[id], lengths[i], feature[i], path);
            }
        }
        for (int p = 0; p < patches.size(); p++) {
            if (!patches.get(p).isEmpty()) {
                var set = patches.get(p);
                int a = set.first();
                for (int x : set) {
                    if (sideIndex[start.length + x] != sideIndex[start.length + nextArc(x)]) {
                        a = nextArc(x);
                        break;
                    }
                }
                int first = a;
                int offset = sideIndex[start.length + a];
                var sides = new ArrayList<List<Integer>>();
                for (int z = 0; z < 4; z++) {
                    sides.add(new ArrayList<>());
                }
                int count = 0;
                do {
                    count++;
                    sides.get(Math.floorMod(sideIndex[start.length + a] - offset, 4))
                            .add(newArc[arcIndex(a)]);
                    a = nextArc(a);
                    require(set.contains(a) && count <= set.size(), "side mismatch " + p);
                } while (a != first);
                require(count == set.size(), "multiple cycles");

                int[] dims = new int[4];
                for (int k = 0; k < 4; k++) {
                    for (int id : sides.get(k)) {
                        dims[k] += result.arcs.get(id).quantizedLength;
                    }
                }
                require(dims[0] == dims[2] && dims[1] == dims[3], "unbalanced quantization");
                result.addPatch(p, sides, newNode[endpoint(first).p.disk]);
            }
        }
        require(top.claimConflictCount == 0, "conflict");
        result.validateWalkOrientation();
        result.validate();
        result.requireArrangementMatchesPatches("ordered contraction");
        return result;
    }

    /**
     * Consume an uncarved, sliced arrangement on a closed surface.
     * @param carve node placement and ordered face strips
     * @return validated physical embedding of the surviving network
     */
    public ArcNetwork embed(SnappingCarve carve) {
        network = carve.network;
        initial = carve;
        buildDisks(carve);
        labelSides();
        verify();
        verifyFans();
        index();
        contractZeroArcs();
        return materialize();
    }
}
