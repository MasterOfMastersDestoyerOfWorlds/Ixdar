package ixdar.geometry.mesh.data.ops;

import java.util.HashMap;
import java.util.HashSet;

import org.joml.Vector3f;

import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.geometry.mesh.data.representation.MeshTopology;

import ixdar.nodegraph.field.Vector3Value;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;

/**
 * Extracts faces and their source maps for separation and deletion, producing a new
 * {@link HalfEdgeMesh}. Isolated vertices left after face removal are also deleted.
 */
public final class MeshFaceSelection {

    private MeshFaceSelection() {
    }

    /**
     * Delete the selected edges (and their incident faces). Vertices left isolated
     * after face removal are dropped.
     *
     * @param mesh source mesh; treated read-only
     * @param selectionObj per-edge {@link BoolField} selection, or a {@link Boolean} ({@code true} = delete every edge)
     * @return new mesh — empty if the whole input is selected, the offset-applied input if nothing is selected,
     *         otherwise a {@link HalfEdgeMesh}
     */
    public static MeshTopology deleteEdges(MeshTopology mesh, Object selectionObj) {
        if (mesh == null || mesh.edgeCount() == 0) {
            return new HalfEdgeMesh();
        }
        int ne = mesh.edgeCount();
        boolean deleteAll = false;
        boolean[] delEdge = new boolean[ne];
        if (selectionObj instanceof BoolField bf) {
            int len = Math.min(bf.length(), ne);
            for (int i = 0; i < len; i++) {
                delEdge[i] = bf.get(i);
            }
        } else if (selectionObj instanceof Boolean b) {
            deleteAll = b;
        }

        if (deleteAll) {
            return new HalfEdgeMesh();
        }

        boolean any = false;
        for (boolean b : delEdge) {
            if (b) {
                any = true;
                break;
            }
        }
        if (!any) {
            return MeshVertexOffset.apply(mesh, new Vector3Value(0f, 0f, 0f));
        }

        HashSet<Integer> deadEdgeIds = new HashSet<>();
        for (int i = 0; i < ne; i++) {
            if (delEdge[i]) {
                deadEdgeIds.add(mesh.edgeIdAt(i));
            }
        }

        boolean[] dead = new boolean[mesh.faceCount()];
        for (int fi = 0; fi < mesh.faceCount(); fi++) {
            int fid = mesh.faceIdAt(fi);
            int fec = mesh.faceEdgeCount(fid);
            for (int k = 0; k < fec; k++) {
                int eid = mesh.faceEdgeAt(fid, k);
                if (deadEdgeIds.contains(eid)) {
                    dead[fi] = true;
                    break;
                }
            }
        }

        return extract(mesh, dead, false);
    }

    /**
     * Delete only selected faces, retaining vertices shared with surviving faces.
     *
     * @param mesh input mesh
     * @param selection boolean or field in active face order
     * @return remaining geometry
     */
    public static MeshTopology deleteFaces(MeshTopology mesh, Object selection) {
        if (mesh == null) {
            return new HalfEdgeMesh();
        }
        boolean[] dead = new boolean[mesh.faceCount()];
        boolean any = false;
        for (int fi = 0; fi < dead.length; fi++) {
            dead[fi] = FieldBroadcast.boolAt(selection, fi, false);
            any |= dead[fi];
        }
        return any ? extract(mesh, dead, false) : MeshVertexOffset.apply(mesh, new Vector3Value(0f, 0f, 0f));
    }

    /**
     * Copy the requested side of a face mask, recording source IDs for slot carry.
     *
     * @param mesh source mesh
     * @param selected mask in active face order
     * @param keepSelected which side to retain
     * @return compact mesh with source maps
     */
    public static HalfEdgeMesh extract(MeshTopology mesh, boolean[] selected, boolean keepSelected) {
        int kept = 0;
        HashSet<Integer> referencedVerts = new HashSet<>();
        for (int fi = 0; fi < mesh.faceCount(); fi++) {
            int fid = mesh.faceIdAt(fi);
            if (selected[fi] != keepSelected) {
                continue;
            }
            kept++;
            int fvc = mesh.faceVertexCount(fid);
            for (int k = 0; k < fvc; k++) {
                referencedVerts.add(mesh.faceVertexAt(fid, k));
            }
        }

        HalfEdgeMesh out = new HalfEdgeMesh();
        HashMap<Integer, Integer> vertMap = new HashMap<>();
        int[] sourceVertex = new int[referencedVerts.size()];
        int[] sourceFace = new int[kept];
        Vector3f p = new Vector3f();
        for (int vi = 0; vi < mesh.vertexCount(); vi++) {
            int vid = mesh.vertexIdAt(vi);
            if (!referencedVerts.contains(vid)) {
                continue;
            }
            mesh.vertexPosition(vid, p);
            int nid = out.addVertex(p);
            vertMap.put(vid, nid);
            sourceVertex[nid] = vid;
        }

        for (int fi = 0; fi < mesh.faceCount(); fi++) {
            int fid = mesh.faceIdAt(fi);
            if (selected[fi] != keepSelected) {
                continue;
            }
            int fvc = mesh.faceVertexCount(fid);
            int[] nv = new int[fvc];
            for (int k = 0; k < fvc; k++) {
                nv[k] = vertMap.get(mesh.faceVertexAt(fid, k));
            }
            sourceFace[out.addFace(nv)] = fid;
        }
        out.computeNormals();
        out.recordSources(sourceVertex, null, sourceFace);
        return out;
    }
}
