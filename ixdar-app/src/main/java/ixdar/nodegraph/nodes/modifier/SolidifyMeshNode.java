package ixdar.nodegraph.nodes.modifier;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.ops.MeshVertexOffset;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.numeric.graph.UnionFind;

@MeshNodeAnnotation(id = "solidify_mesh", category = NodeCategory.MODIFIERS)
public class SolidifyMeshNode implements MeshNode {
    public static final float NORMAL_LENGTH_EPSILON = 1e-20f;
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort THICKNESS = new InputPort("thickness", PortType.FLOAT, 0.01f, 0.001f, 10f);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, THICKNESS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Gives thickness to an open polygon mesh by duplicating and offsetting it along vertex normals, with side walls on its boundary edges, creating a watertight shell; a corner where two holes or cuts touch is split so each gets its own walls.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input/output. Flat (or near-flat) polygon surface becomes a closed shell wrapped in a GeometryBundle; a vertex shared by two holes' edges becomes one copy per hole.",
                THICKNESS.name, "Offset distance along the averaged vertex normal. 0 = no thickness; positive = the shell grows behind the faces, against their normals, so the input faces stay the outer surface."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class), GeometryBundle.empty());
        MeshTopology in = base.mesh();
        if (in == null || in.vertexCount() == 0) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }
        Object to = FieldBroadcast.getInputOrDefault(ctx, THICKNESS.name, THICKNESS.defaultValue);
        float t = FieldBroadcast.floatScalarOrDefault(to, 0.01f);
        ctx.setOutput(GEOMETRY.name,
                SlotCarry.carry(List.of(base), GeometryBundle.ofMesh(solidify(in, t))));
    }

    /**
     * Closes the sheet with boundary walls, splitting pinched fans. Corners of reversed
     * offset triangles share a direction to preserve thickness without flipping.
     *
     * @param in        polygon sheet, faces of any corner count
     * @param thickness offset distance; its absolute value is used, and 0 returns a copy
     * @throws IllegalArgumentException when merged normals cancel and leave no offset direction
     * @return the closed shell; fan copies follow the input's vertices in each layer
     */
    public static MeshTopology solidify(MeshTopology in, float thickness) {
        float depth = Math.abs(thickness);
        if (depth == 0f) {
            return MeshVertexOffset.apply(in, null);
        }
        int faceCount = in.faceCount();
        int[] cornerStart = new int[faceCount + 1];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            cornerStart[activeFace + 1] = cornerStart[activeFace] + in.faceVertexCount(in.faceIdAt(activeFace));
        }
        int cornerCount = cornerStart[faceCount];
        int[] cornerOutput = new int[cornerCount];
        int[] cornerSource = new int[cornerCount];
        int outerCount = splitFans(in, cornerStart, cornerOutput, cornerSource);

        PackedPoints positions = new PackedPoints(outerCount * 2);
        Vector3f position = new Vector3f();
        for (int corner = 0; corner < cornerCount; corner++) {
            positions.set(cornerOutput[corner], in.vertexPosition(cornerSource[corner], position));
        }
        PackedPoints normalSums = new PackedPoints(outerCount);
        boolean[] boundaryCorner = new boolean[cornerCount];
        int boundaryEdges = 0;
        Vector3f origin = new Vector3f();
        Vector3f edgeA = new Vector3f();
        Vector3f edgeB = new Vector3f();
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int corners = cornerStart[activeFace + 1] - cornerStart[activeFace];
            int first = cornerStart[activeFace];
            in.vertexPosition(cornerSource[first], origin);
            in.vertexPosition(cornerSource[first + 1], edgeA).sub(origin);
            in.vertexPosition(cornerSource[first + 2], edgeB).sub(origin);
            edgeA.cross(edgeB);
            float length = edgeA.length();
            if (length > NORMAL_LENGTH_EPSILON) {
                edgeA.mul(1.0f / length);
            } else {
                edgeA.set(0f, 1f, 0f);
            }
            for (int slot = 0; slot < corners; slot++) {
                normalSums.add(cornerOutput[first + slot], edgeA);
                int next = first + (slot + 1) % corners;
                boundaryCorner[first + slot] = in.isBoundaryEdge(in.edgeBetween(cornerSource[first + slot], cornerSource[next]));
                if (boundaryCorner[first + slot]) {
                    boundaryEdges++;
                }
            }
        }
        int[] groups = UnionFind.singletons(outerCount);
        Vector3f front = new Vector3f();
        PackedPoints directions = normalSums;
        boolean merged;
        do {
            for (int v = 0; v < outerCount; v++) {
                Vector3f normal = directions.at(UnionFind.find(groups, v));
                float length = Math.max(NORMAL_LENGTH_EPSILON, normal.length());
                positions.set(outerCount + v, positions.at(v).fma(-depth / length, normal));
            }
            merged = false;
            for (int f = 0; f < faceCount; f++) {
                int a = cornerOutput[cornerStart[f]];
                for (int k = cornerStart[f] + 2; k < cornerStart[f + 1]; k++) {
                    int b = cornerOutput[k - 1];
                    int c = cornerOutput[k];
                    positions.get(a, origin);
                    positions.get(b, edgeA).sub(origin).cross(positions.get(c, edgeB).sub(origin));
                    front.set(edgeA);
                    positions.get(a + outerCount, origin);
                    positions.get(b + outerCount, edgeA).sub(origin).cross(positions.get(c + outerCount, edgeB).sub(origin));
                    if (front.dot(edgeA) > 0 || front.lengthSquared() == 0) continue;
                    int root = UnionFind.find(groups, a);
                    if (root != UnionFind.find(groups, b) || root != UnionFind.find(groups, c)) {
                        UnionFind.union(groups, a, b);
                        UnionFind.union(groups, a, c);
                        merged = true;
                    }
                }
            }
            if (merged) {
                directions = new PackedPoints(outerCount);
                float[] magnitudes = new float[outerCount];
                for (int v = 0; v < outerCount; v++) {
                    int root = UnionFind.find(groups, v);
                    Vector3f normal = normalSums.get(v, edgeA);
                    directions.add(root, normal);
                    magnitudes[root] += normal.length();
                }
                for (int root = 0; root < outerCount; root++) {
                    if (magnitudes[root] > 0 && directions.get(root, edgeA).length() <= Math.ulp(magnitudes[root])) {
                        throw new IllegalArgumentException("Solidify thickness collapses the offset surface");
                    }
                }
            }
        } while (merged);

        int[] faceSizes = new int[faceCount * 2 + boundaryEdges];
        int[] faceIndices = new int[cornerCount * 2 + boundaryEdges * 4];
        int[] sourceVertex = new int[outerCount * 2];
        for (int corner = 0; corner < cornerCount; corner++) {
            sourceVertex[cornerOutput[corner]] = cornerSource[corner];
            sourceVertex[outerCount + cornerOutput[corner]] = cornerSource[corner];
        }
        int[] sourceFace = new int[faceSizes.length];
        int bottomCursor = cornerCount;
        int sideCursor = cornerCount * 2;
        int topCursor = 0;
        int sideFace = faceCount * 2;
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int faceId = in.faceIdAt(activeFace);
            int first = cornerStart[activeFace];
            int corners = cornerStart[activeFace + 1] - first;
            faceSizes[activeFace] = corners;
            faceSizes[faceCount + activeFace] = corners;
            sourceFace[activeFace] = faceId;
            sourceFace[faceCount + activeFace] = faceId;
            for (int slot = 0; slot < corners; slot++) {
                int start = cornerOutput[first + slot];
                int end = cornerOutput[first + (slot + 1) % corners];
                faceIndices[topCursor++] = start;
                faceIndices[bottomCursor++] = cornerOutput[first + (corners - slot) % corners] + outerCount;
                if (boundaryCorner[first + slot]) {
                    sourceFace[sideFace] = faceId;
                    faceSizes[sideFace++] = 4;
                    faceIndices[sideCursor++] = start;
                    faceIndices[sideCursor++] = start + outerCount;
                    faceIndices[sideCursor++] = end + outerCount;
                    faceIndices[sideCursor++] = end;
                }
            }
        }
        HalfEdgeMesh out = HalfEdgeMeshOps.bulkAllocateMixed(positions, faceSizes, faceIndices);
        out.computeNormals();
        out.recordSources(sourceVertex, null, sourceFace);
        return out;
    }

    /**
     * Numbers the outer vertices of a solidified sheet by fan: the corners of one vertex that
     * edges shared between faces chain together get one number, so a vertex that two holes pinch
     * gets one number per fan. The first fan met at each vertex keeps the vertex's active index.
     *
     * @param in           the sheet
     * @param cornerStart  first corner index of each active face, with the corner total last
     * @param cornerOutput filled with each corner's outer vertex number
     * @param cornerSource filled with each corner's vertex id
     * @return the outer vertex count: the sheet's vertex count plus the extra fan copies
     */
    public static int splitFans(MeshTopology in, int[] cornerStart, int[] cornerOutput, int[] cornerSource) {
        int faceCount = in.faceCount();
        int cornerCount = cornerStart[faceCount];
        int[] activeOfId = new int[in.vertexIdBound()];
        for (int activeVertex = 0; activeVertex < in.vertexCount(); activeVertex++) {
            activeOfId[in.vertexIdAt(activeVertex)] = activeVertex;
        }
        int[] nextCorner = new int[cornerCount];
        int[] parent = UnionFind.singletons(cornerCount);
        Map<Long, Integer> cornerOfDirectedEdge = new HashMap<>();
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int faceId = in.faceIdAt(activeFace);
            int first = cornerStart[activeFace];
            int corners = cornerStart[activeFace + 1] - first;
            for (int slot = 0; slot < corners; slot++) {
                cornerSource[first + slot] = in.faceVertexAt(faceId, slot);
                nextCorner[first + slot] = first + (slot + 1) % corners;
            }
        }
        for (int corner = 0; corner < cornerCount; corner++) {
            cornerOfDirectedEdge.put((long) cornerSource[corner] << Integer.SIZE | cornerSource[nextCorner[corner]], corner);
        }
        for (int corner = 0; corner < cornerCount; corner++) {
            Integer twin = cornerOfDirectedEdge.get((long) cornerSource[nextCorner[corner]] << Integer.SIZE | cornerSource[corner]);
            if (twin != null) {
                UnionFind.union(parent, corner, nextCorner[twin]);
                UnionFind.union(parent, nextCorner[corner], twin);
            }
        }
        boolean[] baseTaken = new boolean[in.vertexCount()];
        int[] outputOfRoot = new int[cornerCount];
        Arrays.fill(outputOfRoot, -1);
        int outerCount = in.vertexCount();
        for (int corner = 0; corner < cornerCount; corner++) {
            int root = UnionFind.find(parent, corner);
            if (outputOfRoot[root] < 0) {
                int base = activeOfId[cornerSource[corner]];
                if (baseTaken[base]) {
                    outputOfRoot[root] = outerCount++;
                } else {
                    baseTaken[base] = true;
                    outputOfRoot[root] = base;
                }
            }
            cornerOutput[corner] = outputOfRoot[root];
        }
        return outerCount;
    }

}
