package ixdar.geometry.mesh.data.ops;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

import java.util.HashMap;
import java.util.List;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;

/**
 * Appends meshes into a single {@link HalfEdgeMesh}.
 */
public final class MeshAppend {

    private MeshAppend() {
    }

    /**
     * Append every vertex and face of {@code src} into {@code out}, transforming
     * vertex positions by {@code transform}. {@code src} ids are remapped to the
     * new ids assigned in {@code out}.
     *
     * @param out destination mesh (mutated in place and returned)
     * @param src source mesh; null or empty inputs are passed through
     * @param transform homogeneous transform applied to each source vertex position
     * @return {@code out}
     */
    public static HalfEdgeMesh append(HalfEdgeMesh out, MeshTopology src, Matrix4f transform) {
        if (src == null || src.vertexCount() == 0) {
            return out;
        }
        Vector3f p = new Vector3f();
        Vector4f ph = new Vector4f();
        int n = src.vertexCount();
        HashMap<Integer, Integer> idMap = new HashMap<>();
        for (int i = 0; i < n; i++) {
            int vid = src.vertexIdAt(i);
            src.vertexPosition(vid, p);
            ph.set(p.x, p.y, p.z, 1f);
            transform.transform(ph);
            int nid = out.addVertex(ph.x, ph.y, ph.z);
            idMap.put(vid, nid);
        }
        boolean mirrors = HalfEdgeMeshOps.mirrors(transform.get3x3(new Matrix3f()));
        for (int fi = 0; fi < src.faceCount(); fi++) {
            int fid = src.faceIdAt(fi);
            int fc = src.faceVertexCount(fid);
            int[] nv = new int[fc];
            for (int k = 0; k < fc; k++) {
                int ov = src.faceVertexAt(fid, k);
                nv[k] = idMap.get(ov);
            }
            if (mirrors) {
                HalfEdgeMeshOps.reverseWinding(nv, 0, fc, 1);
            }
            out.addFace(nv);
        }
        return out;
    }

    /**
     * Concatenate two meshes without welding: {@code a}'s vertices and faces, then {@code b}'s,
     * each in active order, with normals recomputed and each element's operand and source recorded.
     *
     * @param a first mesh, or null
     * @param b second mesh, or null
     * @return combined mesh
     */
    public static MeshTopology join(MeshTopology a, MeshTopology b) {
        return join(List.of(a == null ? new HalfEdgeMesh() : a, b == null ? new HalfEdgeMesh() : b));
    }

    /**
     * Concatenate meshes without welding, in one pass: each part's vertices and faces in active
     * order, normals recomputed, each element's operand (its part's index) and source recorded.
     *
     * @param parts the meshes, in order
     * @return combined mesh
     */
    public static MeshTopology join(List<MeshTopology> parts) {
        int corners = 0;
        int vertexTotal = 0;
        int faceTotal = 0;
        for (MeshTopology part : parts) {
            for (int activeFace = 0; activeFace < part.faceCount(); activeFace++) {
                corners += part.faceVertexCount(part.faceIdAt(activeFace));
            }
            vertexTotal += part.vertexCount();
            faceTotal += part.faceCount();
        }
        PackedPoints positions = new PackedPoints(vertexTotal);
        int[] faceSizes = new int[faceTotal];
        int[] faceCorners = new int[corners];
        int[] sourceVertex = new int[vertexTotal];
        int[] vertexOperand = new int[vertexTotal];
        int[] sourceFace = new int[faceSizes.length];
        int[] faceOperand = new int[faceSizes.length];
        Vector3f position = new Vector3f();
        int outVertex = 0;
        int outFace = 0;
        int outCorner = 0;
        for (int operand = 0; operand < parts.size(); operand++) {
            MeshTopology part = parts.get(operand);
            int[] outVertexOfId = new int[part.vertexIdBound()];
            for (int activeVertex = 0; activeVertex < part.vertexCount(); activeVertex++) {
                int vertexId = part.vertexIdAt(activeVertex);
                positions.set(outVertex, part.vertexPosition(vertexId, position));
                sourceVertex[outVertex] = vertexId;
                vertexOperand[outVertex] = operand;
                outVertexOfId[vertexId] = outVertex++;
            }
            for (int activeFace = 0; activeFace < part.faceCount(); activeFace++) {
                int faceId = part.faceIdAt(activeFace);
                int size = part.faceVertexCount(faceId);
                for (int corner = 0; corner < size; corner++) {
                    faceCorners[outCorner++] = outVertexOfId[part.faceVertexAt(faceId, corner)];
                }
                sourceFace[outFace] = faceId;
                faceOperand[outFace] = operand;
                faceSizes[outFace++] = size;
            }
        }
        HalfEdgeMesh out = HalfEdgeMeshOps.bulkAllocateMixed(positions,faceSizes, faceCorners);
        if (out.vertexCount() > 0) {
            out.computeNormals();
        }
        out.recordSources(sourceVertex, null, sourceFace);
        out.recordOperands(vertexOperand, faceOperand);
        return out;
    }
}
