package ixdar.nodegraph.nodes.modifier;

import java.util.Arrays;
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
import ixdar.nodegraph.nodes.patch.AssignBezierHandlesNode;
import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.GeometryBundles;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;

/**
 * Face subdivision into quads, each n-gon into n per level: crease-aware Catmull-Clark, or with
 * {@code smooth} off, plain splitting at edge midpoints and face centroids that keeps the shape.
 */
@MeshNodeAnnotation(id = "subdivision_surface", category = NodeCategory.MODIFIERS)
public class SubdivisionMeshNode implements MeshNode {
    public static final int MAX_FACE_COUNT = 600_000;

    public static final InputPort MESH_IN = new InputPort("mesh", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort GEOMETRY_IN = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort LEVELS = new InputPort("levels", PortType.INT, 1, 0f, 6f);
    public static final InputPort SMOOTH = new InputPort("smooth", PortType.BOOLEAN, true);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY_IN.name, PortType.GEOMETRY_BUNDLE);

    private float[] levelCreaseWeights;

    @Override
    public List<InputPort> inputs() {
        return List.of(MESH_IN, GEOMETRY_IN, LEVELS, SMOOTH);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Subdivides every face into quads: Catmull-Clark smoothing with crease weights for semi-sharp edges, "
                + "or with smooth off, plain splitting at edge midpoints and face centroids that keeps the shape. "
                + "Handles mixed tri/quad input.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                MESH_IN.name, "Plain topology input (alternative to geometry). Used when no crease weights need to be read.",
                GEOMETRY_IN.name, "Input/output geometry bundle. Carries crease weights written by mark_crease so semi-sharp edges subdivide smoothly.",
                LEVELS.name, "Iterations, 0..N. Each level quadruples face count; levels past 600k output faces are dropped. "
                        + "DESTRUCTIVE: consumes bezier handle slots — use BEFORE assign_bezier_handles.",
                SMOOTH.name, "On: Catmull-Clark, smoothing toward the limit surface. Off: split only, every vertex kept, "
                        + "edges cut at their midpoints, creases ignored."
        );
    }

    @Override
    public boolean destructive() {
        return true;
    }

    @Override
    public List<String> consumes() {
        return List.of(
                AssignBezierHandlesNode.SLOT_HANDLES_START,
                AssignBezierHandlesNode.SLOT_HANDLES_END);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle bundle = ctx.getInput(GEOMETRY_IN.name, GeometryBundle.class);
        MeshTopology mesh = GeometryBundles.meshPart(bundle);
        if (mesh == null) {
            mesh = GeometryBundles.meshPart(ctx.getInput(MESH_IN.name, GeometryBundle.class));
        }

        Number levelsInput = ctx.getInput(LEVELS.name, Number.class);
        int levels = levelsInput == null ? 1 : Math.max(0, levelsInput.intValue());
        Boolean smoothInput = ctx.getInput(SMOOTH.name, Boolean.class);
        boolean linear = smoothInput != null && !smoothInput;

        if (mesh == null) {
            ctx.setOutput(GEOMETRY_IN.name, GeometryBundle.empty());
            return;
        }

        long estimated = mesh.faceCount();
        for (int level = 0; level < levels; level++) {
            estimated *= 4;
            if (estimated > MAX_FACE_COUNT) {
                levels = level;
                break;
            }
        }

        if (levels == 0) {
            ctx.setOutput(GEOMETRY_IN.name, bundle != null ? bundle : GeometryBundle.ofMesh(mesh));
            return;
        }

        float[] creaseWeights = bundle != null && !linear
                ? EdgeMarks.floats(bundle, MarkEdgesNode.CREASE_LABEL)
                : null;
        HalfEdgeMesh quads = applyCatmullClarkLevel(mesh, creaseWeights, linear);
        for (int level = 1; level < levels; level++) {
            quads = applyCatmullClarkLevel(quads, levelCreaseWeights, linear);
        }
        quads.computeNormals();

        GeometryBundle outBundle = GeometryBundle.ofMesh(quads);
        if (levelCreaseWeights != null) {
            outBundle = EdgeMarks.with(outBundle, MarkEdgesNode.CREASE_LABEL, levelCreaseWeights);
        }
        ctx.setOutput(GEOMETRY_IN.name, outBundle);
    }

    private static float creaseWeight(float[] creaseWeights, int edgeId) {
        if (creaseWeights == null || edgeId < 0 || edgeId >= creaseWeights.length) {
            return 0f;
        }
        return creaseWeights[edgeId];
    }

    /**
     * One crease-aware Catmull-Clark level over faces of any corner count, read in place; leaves
     * the output's crease weights, each parent weight less one, in {@link #levelCreaseWeights}.
     * Linear splits use the interior diagonal when a concave quad could place its centroid outside.
     *
     * @param mesh          source mesh
     * @param creaseWeights crease weight per source edge id, or null
     * @param linear        split only: every edge cut at its midpoint, every vertex kept
     * @return the all-quad mesh: face points in active-face order, edge points in the order edges
     *         first appear walking the faces, vertex points in active-vertex order; normals not
     *         computed
     */
    private HalfEdgeMesh applyCatmullClarkLevel(MeshTopology mesh, float[] creaseWeights, boolean linear) {
        int nv = mesh.vertexCount();
        int nf = mesh.faceCount();
        int[] activeVertexOfId = new int[mesh.vertexIdBound()];
        PackedPoints positions = mesh.packedPositions(activeVertexOfId);

        int[] sizes = new int[nf];
        int cornerCount = mesh.copyFaceSizesInto(sizes);
        int[] cornerVertex = new int[cornerCount];
        int[] cornerEdge = new int[cornerCount];
        int[] appearanceOfEdge = new int[mesh.edgeIdBound()];
        Arrays.fill(appearanceOfEdge, MeshTopology.NONE);
        int[] edgeIdOfAppearance = new int[cornerCount];
        int[] edgeStart = new int[cornerCount];
        int[] edgeEnd = new int[cornerCount];
        int[] edgeFirstFace = new int[cornerCount];
        int[] edgeSecondFace = new int[cornerCount];
        PackedPoints newPositions = new PackedPoints(nf);
        Vector3f point = new Vector3f();
        int ne = 0;
        int corner = 0;
        for (int activeFace = 0; activeFace < nf; activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            Vector3f sum = new Vector3f();
            for (int slot = 0; slot < sizes[activeFace]; slot++) {
                int vertexId = mesh.faceVertexAt(faceId, slot);
                int nextVertexId = mesh.faceVertexAt(faceId, (slot + 1) % sizes[activeFace]);
                int activeVertex = activeVertexOfId[vertexId];
                sum.add(positions.get(activeVertex, point));
                int edgeId = mesh.edgeBetween(vertexId, nextVertexId);
                int appearance = appearanceOfEdge[edgeId];
                if (appearance == MeshTopology.NONE) {
                    appearance = ne++;
                    appearanceOfEdge[edgeId] = appearance;
                    edgeIdOfAppearance[appearance] = edgeId;
                    edgeStart[appearance] = activeVertex;
                    edgeEnd[appearance] = activeVertexOfId[nextVertexId];
                    edgeFirstFace[appearance] = activeFace;
                    edgeSecondFace[appearance] = MeshTopology.NONE;
                } else {
                    edgeSecondFace[appearance] = activeFace;
                }
                cornerVertex[corner] = activeVertex;
                cornerEdge[corner++] = appearance;
            }
            sum.mul(1.0f / sizes[activeFace]);
            if (linear && sizes[activeFace] == MeshTopology.QUAD_CORNERS) {
                Vector3f a = positions.at(cornerVertex[corner - 4]);
                Vector3f b = positions.at(cornerVertex[corner - 3]);
                Vector3f c = positions.at(cornerVertex[corner - 2]);
                Vector3f d = positions.at(cornerVertex[corner - 1]);
                Vector3f ac = new Vector3f(c).sub(a);
                Vector3f bd = new Vector3f(d).sub(b);
                Vector3f normal = new Vector3f(ac).cross(bd);
                if (new Vector3f(b).sub(a).cross(ac).dot(normal) <= 0
                        || new Vector3f(d).sub(c).cross(ac).dot(normal) >= 0) {
                    sum.set(b).lerp(d, 0.5f);
                } else if (new Vector3f(c).sub(b).cross(bd).dot(normal) <= 0
                        || new Vector3f(a).sub(d).cross(bd).dot(normal) >= 0) {
                    sum.set(a).lerp(c, 0.5f);
                }
            }
            newPositions.set(activeFace, sum);
        }

        newPositions.resize(nf + ne + nv);
        boolean[] boundary = new boolean[nv];
        int[] creasedEdgeCount = new int[nv];
        float[] maxCreaseWeight = new float[nv];
        PackedPoints ringSum = new PackedPoints(nv);
        PackedPoints creaseNeighbourSum = new PackedPoints(nv);
        Vector3f midpoint = new Vector3f();
        for (int i = 0; i < ne; i++) {
            int va = edgeStart[i];
            int vb = edgeEnd[i];
            positions.get(va, midpoint).add(positions.get(vb, point)).mul(0.5f);
            float w = linear ? 1f : creaseWeight(creaseWeights, edgeIdOfAppearance[i]);
            if (w >= 1.0f || edgeSecondFace[i] == MeshTopology.NONE) {
                newPositions.set(nf + i, midpoint);
            } else {
                for (int axis = 0; axis < 3; axis++) {
                    float smooth = (positions.get(va, axis) + positions.get(vb, axis)
                            + newPositions.get(edgeFirstFace[i], axis) + newPositions.get(edgeSecondFace[i], axis)) * 0.25f;
                    newPositions.set(nf + i, axis, smooth + (midpoint.get(axis) - smooth) * w);
                }
            }
            for (int end = 0; end < 2; end++) {
                int activeVertex = end == 0 ? va : vb;
                int otherVertex = end == 0 ? vb : va;
                if (edgeSecondFace[i] == MeshTopology.NONE) {
                    boundary[activeVertex] = true;
                } else if (w > 0f) {
                    creasedEdgeCount[activeVertex]++;
                    maxCreaseWeight[activeVertex] = Math.max(maxCreaseWeight[activeVertex], w);
                    creaseNeighbourSum.add(activeVertex, positions.get(otherVertex, point));
                }
                ringSum.add(activeVertex, midpoint);
            }
        }

        int[] facesAtVertex = new int[nv];
        PackedPoints faceSum = new PackedPoints(nv);
        int[] newQuads = new int[cornerCount * 4];
        int first = 0;
        for (int face = 0; face < nf; face++) {
            newPositions.get(face, point);
            int end = first + sizes[face];
            for (int c = first; c < end; c++) {
                int vertex = cornerVertex[c];
                facesAtVertex[vertex]++;
                faceSum.add(vertex, point);
                newQuads[4 * c] = nf + ne + vertex;
                newQuads[4 * c + 1] = nf + cornerEdge[c];
                newQuads[4 * c + 2] = face;
                newQuads[4 * c + 3] = nf + cornerEdge[c == first ? end - 1 : c - 1];
            }
            first = end;
        }
        for (int i = 0; i < nv; i++) {
            int n = facesAtVertex[i];
            if (linear || boundary[i] || n == 0 || creasedEdgeCount[i] >= 3) {
                newPositions.set(nf + ne + i, positions.get(i, point));
                continue;
            }
            float invN = 1.0f / n;
            for (int axis = 0; axis < 3; axis++) {
                float original = positions.get(i, axis);
                float smooth = (faceSum.get(i, axis) * invN + 2f * (ringSum.get(i, axis) * invN)
                        + (n - 3) * original) * invN;
                if (creasedEdgeCount[i] == 2) {
                    float crease = (creaseNeighbourSum.get(i, axis) + 6f * original) * 0.125f;
                    smooth += (crease - smooth) * Math.min(maxCreaseWeight[i], 1f);
                }
                newPositions.set(nf + ne + i, axis, smooth);
            }
        }

        HalfEdgeMesh subdivided = HalfEdgeMeshOps.bulkAllocate(newPositions, newQuads, 4);
        levelCreaseWeights = null;
        if (creaseWeights != null) {
            for (int i = 0; i < ne; i++) {
                float child = creaseWeight(creaseWeights, edgeIdOfAppearance[i]) - 1f;
                if (child <= 0f) continue;
                if (levelCreaseWeights == null) levelCreaseWeights = new float[subdivided.edgeIdBound()];
                levelCreaseWeights[subdivided.edgeBetween(nf + i, nf + ne + edgeStart[i])] = child;
                levelCreaseWeights[subdivided.edgeBetween(nf + i, nf + ne + edgeEnd[i])] = child;
            }
        }
        return subdivided;
    }
}
