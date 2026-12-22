package ixdar.geometry.mesh.quadlayout.gridmap;

import java.util.BitSet;
import java.util.Set;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.numeric.graph.UnionFind;

/**
 * Source faces covered by periodic charts instead of motorcycle traces.
 * A closed unseeded triangle component qualifies only at Euler characteristic zero.
 * Its two periods are checked separately before sampling.
 */
public final class PeriodicComponents {

    private PeriodicComponents() {
    }

    /**
     * Finds complete unseeded tori, indexed by active source face. Feature origins
     * count as seeds too, so their components keep the prescribed trace network.
     *
     * @param mesh field mesh
     * @param seeds vertex ids from which motorcycles start
     * @return faces reserved for periodic extraction
     */
    public static BitSet find(HalfEdgeMesh mesh, Set<Integer> seeds) {
        int[] parent = UnionFind.singletons(mesh.vertexIdBound());
        for (int edge = 0; edge < mesh.edgeCount(); edge++) {
            int half = mesh.edgeHalfEdge(mesh.edgeIdAt(edge));
            UnionFind.union(parent, mesh.halfEdgeVertex(half), mesh.halfEdgeEndVertex(half));
        }
        BitSet excluded = new BitSet();
        for (int seed : seeds) {
            excluded.set(UnionFind.find(parent, seed));
        }
        int[] chi = new int[parent.length];
        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            chi[UnionFind.find(parent, mesh.vertexIdAt(vertex))]++;
        }
        for (int edge = 0; edge < mesh.edgeCount(); edge++) {
            int edgeId = mesh.edgeIdAt(edge);
            int component = UnionFind.find(parent, mesh.halfEdgeVertex(mesh.edgeHalfEdge(edgeId)));
            chi[component]--;
            if (mesh.isBoundaryEdge(edgeId)) {
                excluded.set(component);
            }
        }
        for (int face = 0; face < mesh.faceCount(); face++) {
            chi[UnionFind.find(parent, mesh.faceVertexAt(mesh.faceIdAt(face), 0))]++;
        }
        BitSet periodic = new BitSet();
        for (int face = 0; face < mesh.faceCount(); face++) {
            int component = UnionFind.find(parent, mesh.faceVertexAt(mesh.faceIdAt(face), 0));
            if (chi[component] == 0 && !excluded.get(component)) {
                periodic.set(face);
            }
        }
        return periodic;
    }
}
