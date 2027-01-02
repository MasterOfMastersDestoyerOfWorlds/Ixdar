package ixdar.geometry.mesh.sweep;

import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

import org.joml.Matrix2f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.polygon2d.Polygons;

/**
 * Sweeps a cross-section along curves on their {@link CurveFrames}: a ring of vertices at every
 * point, a quad between consecutive rings, and a disc at each end of an open curve. Faces wind
 * outward whichever way the cross-section runs.
 */
public final class CurveSweep {

    private CurveSweep() {
    }

    /**
     * The tube a cross-section makes along every curve. A curve with fewer than two points, or
     * whose first tangent has no length, sweeps nothing. Where the adjacent ring crosses
     * the cap plane, orient the cap perpendicular to the end chord to clear the bend.
     *
     * @param curves       the paths
     * @param section      the cross-section's first-axis and second-axis coordinates, one per corner
     * @param faceNormal   normal of the profile face the section came from, turned onto the path's start
     *                     tangent to place it, or null for a section placed by the frame's own start
     * @param faceUAxis    the profile face's first plane axis, or null with {@code faceNormal}
     * @param stationScale maps the position along the path in 0 to 1 to a scale for the section, or null for 1
     * @param fillCaps     whether an open curve gets a disc at each end
     * @param transform optional matrix acting on local profile coordinates at each station
     * @throws IllegalArgumentException if the adjacent ring still crosses an aligned cap
     * @return the swept mesh, normals not yet computed
     */
    public static HalfEdgeMesh sweep(CurveGeometry curves, float[][] section, Vector3f faceNormal,
            Vector3f faceUAxis, DoubleUnaryOperator stationScale, boolean fillCaps, DoubleFunction<Matrix2f> transform) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        float[] profileU = section[0];
        float[] profileV = section[1];
        int m = profileU.length;
        double[] packedSection = new double[2 * m];
        for (int k = 0; k < m; k++) {
            packedSection[2 * k] = profileU[k];
            packedSection[2 * k + 1] = profileV[k];
        }
        boolean clockwise = Polygons.area(packedSection) < 0;
        for (int curve = 0; curve < curves.curveCount(); curve++) {
            int stations = curves.pointCount(curve);
            if (stations < 2) {
                continue;
            }
            Vector3f[] points = new Vector3f[stations];
            for (int i = 0; i < stations; i++) {
                points[i] = curves.positions.at(curves.firstPoint(curve) + i);
            }
            boolean closed = curves.closed[curve] && stations > 2;
            CurveFrames frames = new CurveFrames(points, curves.shapeTangents(curve), closed);
            Vector3f start = frames.startDirection();
            if (start == null) {
                continue;
            }
            frames.transport(faceNormal == null ? null
                    : new Quaternionf().rotateTo(faceNormal, start).transform(faceUAxis, new Vector3f()));
            int[][] vid = new int[stations][m];
            for (int i = 0; i < stations; i++) {
                Vector3f p = points[i];
                Vector3f uDir = frames.sides[i];
                Vector3f vDir = frames.outwards[i];
                float t = (float) i / (stations - 1);
                if (transform != null) {
                    Matrix2f mtx = transform.apply(t);
                    Vector3f u = new Vector3f(uDir).mul(mtx.m00()).fma(mtx.m01(), vDir);
                    vDir = new Vector3f(vDir).mul(mtx.m11()).fma(mtx.m10(), uDir);
                    uDir = u;
                }
                float scale = 1.0f;
                if (stationScale != null) {
                    scale = (float) stationScale.applyAsDouble(t);
                }
                for (int k = 0; k < m; k++) {
                    float pu = profileU[k] * scale;
                    float pv = profileV[k] * scale;
                    vid[i][k] = mesh.addVertex(p.x + uDir.x * pu + vDir.x * pv, p.y + uDir.y * pu + vDir.y * pv,
                            p.z + uDir.z * pu + vDir.z * pv);
                }
            }
            if (!closed && fillCaps && stations > 2) {
                for (int end : new int[] {0, stations - 1}) {
                    int adjacent = end == 0 ? 1 : end - 1;
                    Vector3f normal = frames.tangents[end];
                    Vector3f chord = new Vector3f(points[end]).sub(points[adjacent]);
                    float distance = chord.dot(normal);
                    if (distance == 0) continue;
                    for (int vertex : vid[adjacent]) {
                        if (mesh.vertexPosition(vertex).sub(points[end]).dot(normal) * distance < 0) continue;
                        chord.normalize(Math.copySign(1f, distance));
                        Quaternionf rotation = new Quaternionf().rotateTo(normal, chord);
                        for (int rim : vid[end]) {
                            Vector3f moved = mesh.vertexPosition(rim).sub(points[end]).rotate(rotation).add(points[end]);
                            mesh.setVertexPosition(rim, moved.x, moved.y, moved.z);
                        }
                        for (int neighbor : vid[adjacent]) {
                            if (mesh.vertexPosition(neighbor).sub(points[end]).dot(chord) * distance >= 0) {
                                throw new IllegalArgumentException("Sweep profile crosses the end cap after alignment");
                            }
                        }
                        break;
                    }
                }
            }
            for (int i = 0; i < (closed ? stations : stations - 1); i++) {
                int inext = (i + 1) % stations;
                for (int j = 0; j < m; j++) {
                    int jn = (j + 1) % m;
                    if (clockwise) {
                        mesh.addFace(vid[i][j], vid[inext][j], vid[inext][jn], vid[i][jn]);
                    } else {
                        mesh.addFace(vid[i][j], vid[i][jn], vid[inext][jn], vid[inext][j]);
                    }
                }
            }
            for (int end = 0; end < 2 && !closed && fillCaps && m >= 3; end++) {
                int[] ring = vid[end == 0 ? 0 : stations - 1];
                Vector3f centroid = new Vector3f();
                Vector3f corner = new Vector3f();
                for (int k = 0; k < m; k++) {
                    centroid.add(mesh.vertexPosition(ring[k], corner));
                }
                centroid.mul(1f / m);
                int centre = mesh.addVertex(centroid.x, centroid.y, centroid.z);
                for (int j = 0; j < m; j++) {
                    int jn = (j + 1) % m;
                    if (end == 1 != clockwise) {
                        mesh.addFace(centre, ring[j], ring[jn]);
                    } else {
                        mesh.addFace(centre, ring[jn], ring[j]);
                    }
                }
            }
        }
        return mesh;
    }
}
