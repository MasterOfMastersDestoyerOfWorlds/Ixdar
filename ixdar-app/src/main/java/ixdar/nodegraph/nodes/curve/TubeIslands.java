package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.List;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.numeric.graph.UnionFind;

/** Connected tube inputs in stable vertex order. Coincident borders stay separate. */
final class TubeIslands {
    private TubeIslands() {
    }

    public static List<MeshTopology> parts(MeshTopology mesh, List<int[]> sources) {
        int[] parents = UnionFind.singletons(mesh.vertexIdBound());
        for (int i = 0; i < mesh.faceCount(); i++) {
            int face = mesh.faceIdAt(i);
            int first = mesh.faceVertexAt(face, 0);
            for (int j = 1; j < mesh.faceVertexCount(face); j++) {
                UnionFind.union(parents, first, mesh.faceVertexAt(face, j));
            }
        }
        int[] label = UnionFind.classes(parents, mesh::hasVertex);
        List<HalfEdgeMesh> parts = new ArrayList<>();
        int[] local = new int[parents.length];
        for (int v = 0; v < label.length; v++) {
            if (label[v] >= 0) {
                if (label[v] == parts.size()) {
                    parts.add(new HalfEdgeMesh());
                }
                local[v] = parts.get(label[v]).addVertex(mesh.vertexPosition(v));
            }
        }
        if (parts.size() <= 1) {
            return List.of(mesh);
        }
        for (int i = 0; i < mesh.faceCount(); i++) {
            int face = mesh.faceIdAt(i);
            int[] corners = new int[mesh.faceVertexCount(face)];
            for (int j = 0; j < corners.length; j++) {
                corners[j] = local[mesh.faceVertexAt(face, j)];
            }
            parts.get(label[mesh.faceVertexAt(face, 0)]).addFace(corners);
        }
        if (sources != null) {
            for (MeshTopology part : parts) {
                sources.add(new int[part.vertexCount()]);
            }
            for (int i = 0; i < mesh.vertexCount(); i++) {
                int v = mesh.vertexIdAt(i);
                sources.get(label[v])[local[v]] = i;
            }
        }
        return new ArrayList<>(parts);
    }
}
