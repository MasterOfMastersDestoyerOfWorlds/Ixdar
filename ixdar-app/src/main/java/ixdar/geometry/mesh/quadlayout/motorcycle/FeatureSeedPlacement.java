package ixdar.geometry.mesh.quadlayout.motorcycle;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.quadlayout.motorcycle.model.TraceAxis;

/**
 * Picks the vertices a motorcycle graph starts from so its traces run along every feature curve:
 * the feature points, where a curve's straight run ends, and one vertex per closed curve.
 *
 * <p>
 * See also: LCKB19 Definition 4.2, LCK21a Section 4.4
 */
public final class FeatureSeedPlacement {

    private final MotorcycleGraph graph;

    private final HalfEdgeMesh mesh;

    /**
     * Stores the graph whose feature curves are seeded.
     *
     * @param graph motorcycle graph, not traced yet
     */
    public FeatureSeedPlacement(MotorcycleGraph graph) {
        this.graph = graph;
        this.mesh = graph.mesh;
    }

    /**
     * Seeds the far vertex of every feature edge no other continues straight ahead, then one vertex
     * of each curve that closes without passing an origin. Cones are origins already.
     *
     * @return the regular vertices to seed
     */
    public Set<Integer> build() {
        Set<Integer> origins = new HashSet<>(graph.walker.singularVertexIds);
        Set<Integer> seeds = new LinkedHashSet<>();
        Set<Integer> walked = new HashSet<>();
        for (boolean closing : new boolean[] { false, true }) {
            for (int activeEdge = 0; activeEdge < graph.featureEdges.length(); activeEdge++) {
                int canonical = mesh.edgeHalfEdge(mesh.edgeIdAt(activeEdge));
                for (int halfEdge : new int[] { canonical, mesh.halfEdgeTwin(canonical) }) {
                    int faceId = mesh.halfEdgeFace(halfEdge);
                    if (!graph.featureEdges.get(activeEdge) || faceId < 0) {
                        continue;
                    }
                    int corner = 0;
                    while (mesh.faceVertexAt(faceId, corner) != mesh.halfEdgeVertex(halfEdge)) {
                        corner++;
                    }
                    int next = (corner + 1) % HalfEdgeMesh.TRIANGLE_CORNERS;
                    double alongU = graph.uv.u(faceId, next) - graph.uv.u(faceId, corner);
                    double alongV = graph.uv.v(faceId, next) - graph.uv.v(faceId, corner);
                    int farVertexId = mesh.halfEdgeEndVertex(halfEdge);
                    if (alongU != 0.0 && alongV != 0.0 || origins.contains(farVertexId)) {
                        continue;
                    }
                    TraceAxis axis = TraceAxis.fromDirection(alongU, alongV);
                    ChartWalker.State start = new ChartWalker.State(mesh.activeFaceIndexOf(faceId),
                            graph.uv.u(faceId, corner), graph.uv.v(faceId, corner), axis,
                            TraceAxis.signFor(axis, alongU, alongV));
                    ChartWalker.State ahead = new ChartWalker.State(start);
                    boolean ends = graph.walker.crossVertex(start, graph.walker.nextEdgeHit(start), ahead)
                            != ChartWalker.CrossVertexResult.FAN_TRANSITION || graph.featureEdgeAhead(ahead) < 0;
                    if (closing ? !walked.contains(mesh.edgeIdAt(activeEdge)) && walkCurve(start, origins, walked)
                            : ends) {
                        seeds.add(farVertexId);
                        origins.add(farVertexId);
                    }
                }
            }
        }
        return seeds;
    }

    /**
     * Walks a feature curve from a state on it until an origin or an edge already walked.
     *
     * @param start   state heading along a feature edge
     * @param origins vertices traces start from
     * @param walked  edge ids walked so far; the ones passed are added
     * @return whether the curve closed on its own first edge
     */
    public boolean walkCurve(ChartWalker.State start, Set<Integer> origins, Set<Integer> walked) {
        ChartWalker.State state = start;
        while (state != null && walked.add(graph.featureEdgeAhead(state))) {
            int corner = graph.walker.nextEdgeHit(state).cornerLocalIndex;
            ChartWalker.State next = new ChartWalker.State(state);
            boolean carried = !origins.contains(mesh.faceVertexAt(mesh.faceIdAt(state.activeFace), corner))
                    && graph.walker.crossVertex(state, graph.walker.nextEdgeHit(state), next)
                            == ChartWalker.CrossVertexResult.FAN_TRANSITION;
            state = carried && graph.featureEdgeAhead(next) >= 0 ? next : null;
        }
        return state != null && graph.featureEdgeAhead(state) == graph.featureEdgeAhead(start);
    }
}
