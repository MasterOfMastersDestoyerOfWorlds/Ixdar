package ixdar.geometry.mesh.sweep;

import java.util.LinkedHashMap;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;

/** Dimensionless measurements of a closed profile loft in its original tessellation domain. */
public final class SurfaceQuality {
    private static final float EPS = 1e-7f;
    public final Map<String, Number> report = new LinkedHashMap<>();
    public final float[] curvature;
    public final float[] distortion;
    public final float[] seamDegrees;

    /**
     * Measure analytic ribbon angles independently of the display grid. On the actual grid,
     * estimate local bending by normal change per centroid distance in model diameters.
     *
     * @param network authored patch network
     * @param mesh untransformed loft with dense vertex and face ids
     * @param paths shared boundary vertices
     * @param owners patch of each face
     */
    public SurfaceQuality(ProfileNetwork network, MeshTopology mesh, int[][] paths, int[] owners) {
        int count = mesh.vertexCount();
        curvature = new float[count];
        distortion = new float[count];
        seamDegrees = new float[count];
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f point = new Vector3f();
        for (int i = 0; i < count; i++) {
            mesh.vertexPosition(i, point);
            min.min(point);
            max.max(point);
        }
        float size = max.distance(min);
        var boundaries = new ProfileBoundaries(network, mesh, paths, size, report);
        boolean[] creaseEdges = boundaries.creaseEdges;
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();
        Vector3f c = new Vector3f();
        Vector3f d = new Vector3f();
        float aspect = 1;
        int collapsed = 0;
        int folds = 0;
        float[] bend = new float[owners.length];
        var centres = mesh.faceCentroids();
        for (int f = 0; f < owners.length; f++) {
            int n = mesh.faceVertexCount(f);
            boolean bad = false;
            boolean inverted = false;
            mesh.faceNormal(f, d);
            for (int j = 0; j < n; j++) {
                int v = mesh.faceVertexAt(f, j);
                mesh.vertexPosition(v, point);
                mesh.vertexPosition(mesh.faceVertexAt(f, (j + 1) % n), a).sub(point);
                mesh.vertexPosition(mesh.faceVertexAt(f, (j + n - 1) % n), b).sub(point);
                float hi = Math.max(a.length(), b.length());
                float lo = Math.min(a.length(), b.length());
                float area = a.cross(b, c).length();
                bad |= lo <= EPS * size || area <= EPS * hi * lo;
                inverted |= c.dot(d) < 0;
                aspect = Math.max(aspect, hi / Math.max(lo, EPS * size));
                distortion[v] = Math.max(distortion[v], 1 - area / Math.max(hi * hi, EPS * EPS * size * size));
            }
            collapsed += bad ? 1 : 0;
            folds += inverted ? 1 : 0;
        }
        float maxSmoothTurn = 0, maxTurn = 0;
        int worstEdge = -1;
        int smoothEdge = -1, firstPatch = -1, secondPatch = -1;
        for (int e = 0; e < mesh.edgeCount(); e++) {
            int f = mesh.edgeFace(e, 0);
            int g = mesh.edgeFace(e, 1);
            mesh.faceNormal(f, a);
            mesh.faceNormal(g, b);
            float k = creaseEdges[e] ? 0 : a.distance(b) * size / Math.max(centres.at(f).distance(centres.at(g)), EPS * size);
            bend[f] = Math.max(bend[f], k);
            bend[g] = Math.max(bend[g], k);
            int h = mesh.edgeHalfEdge(e);
            int v = mesh.halfEdgeVertex(h);
            int w = mesh.halfEdgeEndVertex(h);
            curvature[v] = Math.max(curvature[v], k);
            curvature[w] = Math.max(curvature[w], k);
            if (owners[f] != owners[g]) {
                float turn = (float) Math.toDegrees(Math.atan2(a.cross(b, point).length(), a.dot(b)));
                seamDegrees[v] = Math.max(seamDegrees[v], turn);
                seamDegrees[w] = Math.max(seamDegrees[w], turn);
                if (!creaseEdges[e] && (smoothEdge < 0 || turn > maxSmoothTurn)) {
                    maxSmoothTurn = turn;
                    smoothEdge = e;
                    firstPatch = owners[f];
                    secondPatch = owners[g];
                }
                if (turn > maxTurn) {
                    maxTurn = turn;
                    worstEdge = e;
                }
            }
        }
        float jump = 0;
        float variation = 0;
        for (int e = 0; e < mesh.edgeCount(); e++) {
            if (creaseEdges[e]) {
                continue;
            }
            int f = mesh.edgeFace(e, 0);
            int g = mesh.edgeFace(e, 1);
            float difference = Math.abs(bend[f] - bend[g]);
            if (owners[f] != owners[g]) {
                jump = Math.max(jump, difference);
            }
            variation = Math.max(variation, difference);
        }
        report.put("maxSmoothSeamDegrees", maxSmoothTurn);
        report.put("smoothSeamEdge", smoothEdge);
        report.put("smoothSeamPatchA", firstPatch);
        report.put("smoothSeamPatchB", secondPatch);
        report.put("maxMeshSeamDegrees", maxTurn);
        report.put("worstMeshSeamEdge", worstEdge);
        report.put("maxBendJumpAtSeam", jump);
        report.put("maxBendVariation", variation);
        report.put("maxAspect", aspect);
        report.put("degenerateFaces", collapsed);
        report.put("invertedCornersByFace", folds);
    }

}
