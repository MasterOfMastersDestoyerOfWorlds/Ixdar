package ixdar.geometry.mesh.data.bundle;

import java.util.List;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;

/**
 * Maps output vertices and faces to operand IDs, using offset ranges for dense joins
 * or explicit sources for edits. Source IDs may be sparse.
 */
public final class ElementSources {

    /** The op's inputs; the operand layers index this list. */
    public final List<GeometryBundle> inputs;

    /** The mesh the op built. */
    public final MeshTopology mesh;

    /** Input vertex id per output vertex id, or null when the op recorded none. */
    public int[] sourceVertex;

    /** Input edge a minted output vertex lies on, per output vertex id, or null. */
    public int[] sourceEdgeOfVertex;

    /** Input index per output vertex id. */
    public int[] vertexOperand;

    /** Input face id per output face id, or null when the op recorded none. */
    public int[] sourceFace;

    /** Input index per output face id. */
    public int[] faceOperand;

    /** Dense output vertex and face starts per operand, absent for explicit provenance. */
    public int[] vertexStarts;
    public int[] faceStarts;

    private int[][] activeVertices;

    /**
     * Prepare explicit mappings for topology changes. Array positions are output IDs.
     *
     * @param inputs operands in source order
     * @param mesh output geometry
     * @param sourceVertex input vertex IDs or NONE for minted vertices
     * @param sourceEdgeOfVertex optional input edge per minted vertex
     * @param vertexOperand optional source operand per vertex, default zero
     * @param sourceFace optional input face IDs
     * @param faceOperand optional source operand per face, default zero
     */
    public ElementSources(List<GeometryBundle> inputs, MeshTopology mesh, int[] sourceVertex,
            int[] sourceEdgeOfVertex, int[] vertexOperand, int[] sourceFace, int[] faceOperand) {
        this.inputs = inputs;
        this.mesh = mesh;
        this.sourceVertex = sourceVertex;
        this.sourceEdgeOfVertex = sourceEdgeOfVertex;
        this.vertexOperand = vertexOperand;
        this.sourceFace = sourceFace;
        this.faceOperand = faceOperand;
    }

    /**
     * Read recorded half-edge layers or infer sources by concatenating the active input ranges.
     *
     * @param inputs operands in order
     * @param mesh output mesh
     * @param disjoint whether output vertices and faces follow input order without welding
     * @throws IllegalArgumentException if the counts or bounds disagree
     */
    public ElementSources(List<GeometryBundle> inputs, MeshTopology mesh, boolean disjoint) {
        this(inputs, mesh, null, null, null, null, null);
        if (disjoint) {
            vertexStarts = new int[inputs.size()];
            faceStarts = new int[inputs.size()];
            int vertex = 0;
            int face = 0;
            for (int index = 0; index < inputs.size(); index++) {
                vertexStarts[index] = vertex;
                faceStarts[index] = face;
                MeshTopology part = inputs.get(index).mesh();
                vertex += part.vertexCount();
                face += part.faceCount();
            }
            if (vertex != mesh.vertexCount() || face != mesh.faceCount()
                    || vertex != mesh.vertexIdBound() || face != mesh.faceIdBound()) {
                throw new IllegalArgumentException("Disjoint output must concatenate active vertices and faces");
            }
        } else if (mesh instanceof HalfEdgeMesh layered) {
            int sourceVertexLayer = layered.vertexLayer(HalfEdgeMesh.SOURCE_VERTEX);
            int sourceEdgeLayer = layered.vertexLayer(HalfEdgeMesh.SOURCE_EDGE);
            int vertexOperandLayer = layered.vertexLayer(HalfEdgeMesh.SOURCE_OPERAND);
            int sourceFaceLayer = layered.faceLayer(HalfEdgeMesh.SOURCE_FACE);
            int faceOperandLayer = layered.faceLayer(HalfEdgeMesh.SOURCE_OPERAND);
            sourceVertex = sourceVertexLayer == MeshTopology.NONE ? null : layered.vertexLayers[sourceVertexLayer];
            sourceEdgeOfVertex = sourceEdgeLayer == MeshTopology.NONE ? null
                    : layered.vertexLayers[sourceEdgeLayer];
            vertexOperand = vertexOperandLayer == MeshTopology.NONE ? null : layered.vertexLayers[vertexOperandLayer];
            sourceFace = sourceFaceLayer == MeshTopology.NONE ? null : layered.faceLayers[sourceFaceLayer];
            faceOperand = faceOperandLayer == MeshTopology.NONE ? null : layered.faceLayers[faceOperandLayer];
        }
    }

    /**
     * Match an output ID to its operand. Equal starts denote empty operands.
     *
     * @param id output ID
     * @param starts operand offsets for dense concatenations
     * @param operands explicit operand layer, absent for a single input
     * @return index into inputs
     */
    private static int operand(int id, int[] starts, int[] operands) {
        if (starts == null) {
            return operands == null ? 0 : operands[id];
        }
        int lo = 0;
        int hi = starts.length;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (starts[mid] <= id) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    /**
     * Locate the original vertex.
     *
     * @param id output vertex ID
     * @return source vertex ID, including sparse source meshes
     */
    public int vertexSource(int id) {
        if (vertexStarts == null) {
            return sourceVertex[id];
        }
        int index = operand(id, vertexStarts, vertexOperand);
        return inputs.get(index).mesh().vertexIdAt(id - vertexStarts[index]);
    }

    /**
     * Locate the original face.
     *
     * @param id output face ID
     * @return source face ID, including sparse source meshes
     */
    public int faceSource(int id) {
        if (faceStarts == null) {
            return sourceFace[id];
        }
        int index = operand(id, faceStarts, faceOperand);
        return inputs.get(index).mesh().faceIdAt(id - faceStarts[index]);
    }

    /**
     * Find the vertex operand.
     *
     * @param vertex output vertex ID
     * @return operand index
     */
    public int vertexInput(int vertex) {
        return operand(vertex, vertexStarts, vertexOperand);
    }

    /**
     * Find the face operand.
     *
     * @param face output face ID
     * @return operand index
     */
    public int faceInput(int face) {
        return operand(face, faceStarts, faceOperand);
    }

    /**
     * Locate a sample in an input's dense vertex field. Disjoint ranges already follow
     * active order, while explicit sources may reference sparse IDs.
     *
     * @param index source operand
     * @param outputVertex output vertex ID
     * @param source original vertex ID
     * @return dense input index
     */
    public int activeVertex(int index, int outputVertex, int source) {
        if (vertexStarts != null) {
            return outputVertex - vertexStarts[index];
        }
        if (activeVertices == null) {
            activeVertices = new int[inputs.size()][];
        }
        if (activeVertices[index] == null) {
            MeshTopology part = inputs.get(index).mesh();
            int[] dense = new int[part.vertexIdBound()];
            for (int i = 0; i < part.vertexCount(); i++) {
                dense[part.vertexIdAt(i)] = i;
            }
            activeVertices[index] = dense;
        }
        return activeVertices[index][source];
    }
}
