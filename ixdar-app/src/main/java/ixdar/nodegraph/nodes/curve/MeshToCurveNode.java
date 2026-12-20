package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;

@MeshNodeAnnotation(id = "mesh_to_curve", category = NodeCategory.CURVE_OPERATIONS)
public class MeshToCurveNode implements MeshNode {
    public static final String ALL_EDGES = "ALL_EDGES";
    public static final InputPort ORIGIN = new InputPort("origin", PortType.VECTOR3, new Vector3Value(0, 0, 0));
    public static final InputPort NORMAL = new InputPort("normal", PortType.VECTOR3, new Vector3Value(0, 1, 0));
    public static final InputPort COUNT = new InputPort("count", PortType.INT, 1);
    public static final InputPort SPACING = new InputPort("spacing", PortType.FLOAT, 1f);

    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort SOURCE = new InputPort("source", PortType.STRING, ALL_EDGES);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Slice a mesh into ordered plane cross-sections (SECTION), extract open boundaries (BOUNDARY) or list edge segments (ALL_EDGES).";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input: source mesh to extract curves from. Output: extracted curve geometry bundle (polylines).",
                SOURCE.name, "ALL_EDGES, BOUNDARY or SECTION. Each plane intersection gives separate closed loops or open paths. A miss returns empty geometry.",
                ORIGIN.name, "Point on the first section plane.",
                NORMAL.name, "Nonzero section plane normal. Its length is ignored.",
                COUNT.name, "Number of parallel section planes.",
                SPACING.name, "Signed distance along the normal between planes. Each spline stores this displacement from the first plane as level."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, SOURCE, ORIGIN, NORMAL, COUNT, SPACING);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle gb = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        if (gb == null) {
            ctx.setOutput(GEOMETRY.name,GeometryBundle.empty());
            return;
        }
        MeshTopology mesh = gb.mesh();
        if (mesh == null || mesh.edgeCount() == 0) {
            ctx.setOutput(GEOMETRY.name,gb.withSlot(CurveGeometry.SLOT, CurveGeometry.singlePolyline(new PackedPoints(), false)));
            return;
        }

        String source = ctx.getInput(SOURCE.name, String.class);
        if (source == null) {
            source = ALL_EDGES;
        }
        if ("SECTION".equalsIgnoreCase(source.trim())) {
            Vector3Value origin = FieldBroadcast.vector3ValueOrDefault(ctx.getInputValue(ORIGIN.name), (Vector3Value) ORIGIN.defaultValue);
            Vector3Value normal = FieldBroadcast.vector3ValueOrDefault(ctx.getInputValue(NORMAL.name), (Vector3Value) NORMAL.defaultValue);
            int count = FieldBroadcast.intAt(ctx.getInputValue(COUNT.name), 0, 1);
            float spacing = FieldBroadcast.floatAt(ctx.getInputValue(SPACING.name), 0, 1f);
            Vector3f axis = new Vector3f(normal.x(), normal.y(), normal.z()).normalize();
            Vector3f start = new Vector3f(origin.x(), origin.y(), origin.z());
            if (!axis.isFinite() || !start.isFinite() || count < 1 || !Float.isFinite(spacing * count)) {
                throw new IllegalArgumentException("Expected finite section planes, a nonzero normal and a positive count.");
            }
            int[] triangles = mesh.triangulate(TriangulationRule.SHORTER_DIAGONAL, null);
            TubeContours contours = new TubeContours(triangles, false);
            double[] distances = new double[mesh.vertexIdBound()];
            Vector3f position = new Vector3f();
            for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
                int vertexId = mesh.vertexIdAt(activeVertex);
                distances[vertexId] = mesh.vertexPosition(vertexId, position).sub(start).dot(axis);
            }
            for (int plane = 0; plane < count; plane++) {
                float level = plane * spacing;
                Map<Long, Integer> flatEdges = new HashMap<>();
                for (int triangle = 0; triangle < triangles.length; triangle += 3) {
                    long first = -1;
                    long second = -1;
                    int flat = 0;
                    for (int side = 0; side < 3; side++) {
                        int tail = triangles[triangle + side];
                        int head = triangles[triangle + (side + 1) % 3];
                        double from = distances[tail] - level;
                        double to = distances[head] - level;
                        if (from == 0) {
                            flat++;
                        } else if (from * to >= 0) {
                            continue;
                        }
                        long hit = from == 0 ? EdgeKey.undirected(tail, tail) : contours.triangleEdges[triangle + side];
                        if (first < 0) {
                            first = hit;
                        } else {
                            second = hit;
                        }
                    }
                    if (flat == 3) {

                        for (int side = 0; side < 3; side++) {
                            flatEdges.merge(contours.triangleEdges[triangle + side], 1, Integer::sum);
                        }
                    } else if (flat == 2) {
                        flatEdges.putIfAbsent(EdgeKey.undirected((int) first, (int) second), 0);
                    } else if (second >= 0) {
                        contours.connect(first, second);
                    }
                }
                flatEdges.forEach((edge, uses) -> {
                    if (uses < 2) {
                        int tail = EdgeKey.minVertex(edge);
                        int head = EdgeKey.maxVertex(edge);
                        contours.connect(EdgeKey.undirected(tail, tail), EdgeKey.undirected(head, head));
                    }
                });
                Vector3f end = new Vector3f();
                while (!contours.edges.isEmpty()) {
                    List<Long> path = contours.takePath(true);
                    PackedPoints line = new PackedPoints(path.size());
                    for (int point = 0; point < path.size(); point++) {
                        long edge = path.get(point);
                        int tail = EdgeKey.minVertex(edge);
                        int head = EdgeKey.maxVertex(edge);
                        mesh.vertexPosition(tail, position);
                        if (tail != head) {
                            float along = (float) ((level - distances[tail]) / (distances[head] - distances[tail]));
                            position.lerp(mesh.vertexPosition(head, end), along);
                        }
                        line.set(point, position);
                    }
                    contours.lines.add(line);
                    contours.closed.add(contours.closedPath);
                    contours.levels.add(level);
                }
            }
            GeometryBundle result = GeometryBundle.empty();
            ctx.setOutput(GEOMETRY.name, contours.lines.isEmpty() ? result : result.withSlot(CurveGeometry.SLOT, contours.geometry()));
            return;
        }
        if ("BOUNDARY".equalsIgnoreCase(source.trim())) {
            CurveGeometry boundary = boundaryPolyline(mesh);
            if (boundary != null && boundary.pointCount() >= 2) {
                ctx.setOutput(GEOMETRY.name,gb.withSlot(CurveGeometry.SLOT, boundary));
                return;
            }
        }

        int nSeg = mesh.edgeCount();
        PackedPoints pts = new PackedPoints(2 * nSeg);
        Vector3f a = new Vector3f();
        for (int ei = 0; ei < nSeg; ei++) {
            int he = mesh.edgeHalfEdge(mesh.edgeIdAt(ei));
            pts.set(2 * ei, mesh.vertexPosition(mesh.halfEdgeVertex(he), a));
            pts.set(2 * ei + 1, mesh.vertexPosition(mesh.halfEdgeEndVertex(he), a));
        }
        int[] off = new int[nSeg + 1];
        for (int i = 0; i <= nSeg; i++) {
            off[i] = 2 * i;
        }
        CurveGeometry curve = new CurveGeometry(pts, off);
        ctx.setOutput(GEOMETRY.name,gb.withSlot(CurveGeometry.SLOT, curve));
    }

    /**
     * The boundary as loops running with the faces' winding, outlines counter-clockwise and holes clockwise. A loop never repeats a
     * vertex: where the boundary touches itself it splits into two loops.
     *
     * @param mesh the mesh whose boundary is walked
     * @return the boundary curves, or null when there is no boundary or it has fewer than two points
     */
    private static CurveGeometry boundaryPolyline(MeshTopology mesh) {
        HashMap<Integer, ArrayList<Integer>> adj = new HashMap<>();
        Map<Long, Double> winding = new HashMap<>();
        long stride = mesh.vertexIdBound();
        for (int ei = 0; ei < mesh.edgeCount(); ei++) {
            int edge = mesh.edgeIdAt(ei);
            if (!mesh.isBoundaryEdge(edge)) {
                continue;
            }
            int he = mesh.edgeHalfEdge(edge);
            he = mesh.halfEdgeFace(he) == MeshTopology.NONE ? mesh.halfEdgeTwin(he) : he;
            int va = mesh.halfEdgeVertex(he);
            int vb = mesh.halfEdgeEndVertex(he);
            adj.computeIfAbsent(va, k -> new ArrayList<>(2)).add(vb);
            adj.computeIfAbsent(vb, k -> new ArrayList<>(2)).add(va);
            double faceArea = mesh.faceArea(mesh.halfEdgeFace(he));
            winding.put(Math.min(va, vb) * stride + Math.max(va, vb), va < vb ? faceArea : -faceArea);
        }
        if (adj.isEmpty()) {
            return null;
        }
        List<Integer> starts = new ArrayList<>(adj.keySet());
        starts.sort(Comparator.comparingInt((Integer vertex) -> adj.get(vertex).size() == 1 ? 0 : 1).thenComparingInt(vertex -> vertex));
        List<List<Integer>> walks = new ArrayList<>();
        List<Boolean> closedFlags = new ArrayList<>();
        for (int start : starts) {
            ArrayList<Integer> order = new ArrayList<>(List.of(start));
            Map<Integer, Integer> position = new HashMap<>(Map.of(start, 0));
            int cur = start;
            while (!adj.get(cur).isEmpty()) {
                int next = adj.get(cur).remove(0);
                adj.get(next).remove(Integer.valueOf(cur));
                Integer back = position.get(next);
                if (back == null) {
                    position.put(next, order.size());
                    order.add(next);
                } else {
                    List<Integer> loop = new ArrayList<>(order.subList(back, order.size()));
                    double along = 0;
                    for (int corner = 0; corner < loop.size(); corner++) {
                        int from = loop.get(corner);
                        int to = loop.get((corner + 1) % loop.size());
                        along += (from < to ? 1 : -1) * winding.get(Math.min(from, to) * stride + Math.max(from, to));
                    }
                    if (along < 0) {
                        Collections.reverse(loop);
                    }
                    walks.add(loop);
                    closedFlags.add(true);
                    while (order.size() > back + 1) {
                        position.remove(order.remove(order.size() - 1));
                    }
                }
                cur = next;
            }
            if (order.size() >= 2) {
                walks.add(order);
                closedFlags.add(false);
            }
        }
        if (walks.isEmpty()) {
            return null;
        }
        boolean[] closedCurves = new boolean[walks.size()];
        List<PackedPoints> curves = new ArrayList<>();
        Vector3f p = new Vector3f();
        for (int walk = 0; walk < walks.size(); walk++) {
            closedCurves[walk] = closedFlags.get(walk);
            PackedPoints pos = new PackedPoints(walks.get(walk).size());
            for (int i = 0; i < pos.size(); i++) {
                pos.set(i, mesh.vertexPosition(walks.get(walk).get(i), p));
            }
            curves.add(pos);
        }
        return CurveGeometry.of(curves, closedCurves);
    }
}
