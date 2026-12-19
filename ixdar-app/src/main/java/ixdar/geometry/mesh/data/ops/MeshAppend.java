package ixdar.geometry.mesh.data.ops;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

import java.util.HashMap;
import java.util.List;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;

/**
 * Concatenates active geometry, preserving packed inputs across polygon widths.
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
     * order, normals recomputed. Editable outputs also record explicit operand and source layers.
     *
     * @param parts the meshes, in order
     * @return combined mesh
     */
    public static MeshTopology join(List<MeshTopology> parts) {
        return join(parts, null);
    }

    /**
     * Build a plain transformed join in its final coordinates. Only an ordinary join needs
     * source layers for slot carry. A transform normally drops these layers.
     *
     * @param parts source meshes in concatenation order
     * @param transform orientation-preserving transform, or null for an ordinary join
     * @return joined mesh with normals computed once
     */
    public static MeshTopology join(List<MeshTopology> parts, Matrix4f transform) {
        int vertexTotal = 0;
        int faceTotal = 0;
        for (MeshTopology part : parts) {
            vertexTotal += part.vertexCount();
            faceTotal += part.faceCount();
        }
        PackedPoints positions = new PackedPoints(vertexTotal);
        int width = 0;
        boolean packedOutput = false;
        for (MeshTopology part : parts) {
            if (part instanceof ArrayMesh packed && packed.faceCount() > 0) {
                width = packed.vertsPerFace;
                packedOutput = width == 0 || width >= HalfEdgeMesh.TRIANGLE_CORNERS;
                break;
            }
        }
        for (MeshTopology part : parts) {
            if (width == 0) {
                break;
            }
            if (part instanceof ArrayMesh packed && packed.vertsPerFace == width) {
                continue;
            }
            for (int i = 0; i < part.faceCount(); i++) {
                if (part.faceVertexCount(part.faceIdAt(i)) != width) {
                    width = 0;
                    break;
                }
            }
        }
        boolean record = transform == null && !packedOutput;
        int[] sourceVertex = record ? new int[vertexTotal] : null;
        int[] vertexOperand = record ? new int[vertexTotal] : null;
        int[] sourceFace = record ? new int[faceTotal] : null;
        int[] faceOperand = record ? new int[faceTotal] : null;
        Vector3f position = new Vector3f();
        int outVertex = 0;
        int outFace = 0;
        for (int operand = 0; operand < parts.size(); operand++) {
            MeshTopology part = parts.get(operand);
            if (packedOutput && part instanceof ArrayMesh packed) {
                positions.slice(outVertex, part.vertexCount()).copyFrom(packed.positions);
                outVertex += part.vertexCount();
                continue;
            }
            for (int activeVertex = 0; activeVertex < part.vertexCount(); activeVertex++) {
                int vertexId = part.vertexIdAt(activeVertex);
                positions.set(outVertex, part.vertexPosition(vertexId, position));
                if (record) {
                    sourceVertex[outVertex] = vertexId;
                    vertexOperand[outVertex] = operand;
                }
                outVertex++;
            }
            if (record) {
                for (int activeFace = 0; activeFace < part.faceCount(); activeFace++) {
                    sourceFace[outFace] = part.faceIdAt(activeFace);
                    faceOperand[outFace++] = operand;
                }
            }
        }
        if (transform != null) {
            positions.transformPositions(transform);
        }
        HalfEdgeMesh out = packedOutput ? null : HalfEdgeMesh.copyBulkTopology(parts, positions);
        if (out == null) {
            int[] faceSizes = packedOutput && width > 0 ? null : new int[faceTotal];
            int corners = packedOutput ? width * faceTotal : 0;
            if (faceSizes != null) {
                outFace = 0;
                for (MeshTopology part : parts) {
                    for (int face = 0; face < part.faceCount(); face++) {
                        int size = part.faceVertexCount(part.faceIdAt(face));
                        faceSizes[outFace++] = size;
                        corners += size;
                    }
                }
            }
            int[] faceCorners = new int[corners];
            int outCorner = 0;
            outVertex = 0;
            for (MeshTopology part : parts) {
                if (packedOutput && part instanceof ArrayMesh packed) {
                    for (int id : packed.faceIndices) {
                        faceCorners[outCorner++] = outVertex + id;
                    }
                    outVertex += part.vertexCount();
                    continue;
                }
                int[] outVertexOfId = new int[part.vertexIdBound()];
                for (int vertex = 0; vertex < part.vertexCount(); vertex++) {
                    outVertexOfId[part.vertexIdAt(vertex)] = outVertex++;
                }
                for (int face = 0; face < part.faceCount(); face++) {
                    int faceId = part.faceIdAt(face);
                    int size = part.faceVertexCount(faceId);
                    for (int corner = 0; corner < size; corner++) {
                        faceCorners[outCorner++] = outVertexOfId[part.faceVertexAt(faceId, corner)];
                    }
                }
            }
            if (packedOutput) {
                return faceSizes == null ? ArrayMesh.assembled(positions, faceCorners, width)
                        : ArrayMesh.assembled(positions, faceCorners, faceSizes);
            }
            out = HalfEdgeMeshOps.bulkAllocateMixed(positions, faceSizes, faceCorners);
        }
        if (out.vertexCount() > 0) {
            out.computeNormals();
        }
        if (record) {
            out.recordSources(sourceVertex, null, sourceFace);
            out.recordOperands(vertexOperand, faceOperand);
        }
        return out;
    }
}
