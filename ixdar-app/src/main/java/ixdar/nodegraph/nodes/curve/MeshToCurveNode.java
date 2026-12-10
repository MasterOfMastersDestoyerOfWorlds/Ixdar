package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.PackedPoints;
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

    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort SOURCE = new InputPort("source", PortType.STRING, ALL_EDGES);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Extracts curve geometry from a mesh, either as individual edge segments (ALL_EDGES) or as an ordered boundary loop (BOUNDARY).";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input: source mesh to extract curves from. Output: extracted curve geometry bundle (polylines).",
                SOURCE.name, "Extraction mode: ALL_EDGES (every mesh edge as a 2-point segment) or BOUNDARY (ordered polyline around each open boundary)."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, SOURCE);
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
