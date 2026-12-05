package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.GeometryBundles;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Converts a curve into a tube mesh by sweeping a circular cross-section along the path.
 * If a profile_curve is provided, its points define the cross-section shape instead; a profile_face's
 * first face does so with its normal aligned to the path tangent.
 * <p>
 * Uses parallel-transported frame for smooth orientation along the curve.
 */
@MeshNodeAnnotation(id = "curve_to_mesh", category = NodeCategory.CURVE_OPERATIONS)
public class CurveToMeshNode implements MeshNode {
    public static final float DEFAULT_RADIUS = 0.1f;
    public static final int DEFAULT_RESOLUTION = 12;
    public static final int MIN_RESOLUTION = 3;
    public static final int MAX_RESOLUTION = 128;
    public static final float DEGENERATE_TANGENT_LENGTH_SQ = 1e-20f;
    public static final float DEGENERATE_TRANSPORT_LENGTH_SQ = 1e-12f;

    public static final InputPort CURVE = new InputPort("curve", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort PROFILE_CURVE = new InputPort("profile_curve", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort PROFILE_FACE = new InputPort("profile_face", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort RADIUS =new InputPort("radius", PortType.FLOAT, 0.1f, 0.001f, 100f);
    public static final InputPort RESOLUTION = new InputPort("resolution", PortType.INT, 12, 3f, 128f);
    public static final InputPort FILL_CAPS = new InputPort("fill_caps", PortType.BOOLEAN, true);
    public static final InputPort RADIUS_CLOSURE = new InputPort("radius_closure", PortType.CLOSURE, null);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "The one sweep node: sweeps a cross-section along a curve path on parallel-transported frames to make a tube, pipe, rail, moulding or extrusion. The cross-section is a circle, a profile curve, or the first face of a profile mesh, with optional radius closure for per-station scaling and cap filling.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                CURVE.name, "Path curve to sweep along.",
                PROFILE_CURVE.name, "Optional custom cross-section curve. If null, a circle of `radius` and `resolution` is used.",
                PROFILE_FACE.name, "Optional profile mesh whose first face is the cross-section, carried along the path with its normal aligned to the path tangent at the start; its corner count sets the segment resolution. Wins over profile_curve.",
                RADIUS.name, "Tube radius (ignored when profile_curve or profile_face is set).",
                RESOLUTION.name, "Vertices around the circular cross-section (ignored when profile_curve or profile_face is set).",
                FILL_CAPS.name, "If true, close the two ends of the tube with a disc; if false, leave open.",
                RADIUS_CLOSURE.name, "Optional float closure mapping t∈[0,1] along the path to a per-station radius multiplier. null = uniform.",
                GEOMETRY.name, "Tube mesh as a geometry bundle."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVE, PROFILE_CURVE, PROFILE_FACE, RADIUS, RESOLUTION, FILL_CAPS, RADIUS_CLOSURE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle curveGb = ctx.getInput(CURVE.name, GeometryBundle.class);
        if (curveGb == null) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }
        Object rawCurve = curveGb.slots().get(CurveGeometry.SLOT);
        if (!(rawCurve instanceof CurveGeometry cg) || cg.curveCount() == 0) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }

        float radius = FieldBroadcast.floatScalarOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, RADIUS.name, RADIUS.defaultValue), DEFAULT_RADIUS);
        int resolution = FieldBroadcast.intAt(
                FieldBroadcast.getInputOrDefault(ctx, RESOLUTION.name, RESOLUTION.defaultValue), 0, DEFAULT_RESOLUTION);
        resolution = Math.max(MIN_RESOLUTION, Math.min(MAX_RESOLUTION, resolution));
        boolean fillCaps = FieldBroadcast.boolAt(
                FieldBroadcast.getInputOrDefault(ctx, FILL_CAPS.name, FILL_CAPS.defaultValue), 0, true);

        FloatCurveKernel radiusClosure = ctx.getInput(RADIUS_CLOSURE.name, FloatCurveKernel.class);

        float[] profileU;
        float[] profileV;
        Vector3f faceNormal = null;
        Vector3f faceUAxis = null;
        MeshTopology faceProfile = GeometryBundles.meshPart(ctx.getInput(PROFILE_FACE.name, GeometryBundle.class));
        GeometryBundle profileGb = ctx.getInput(PROFILE_CURVE.name, GeometryBundle.class);
        if (faceProfile != null && faceProfile.faceCount() > 0) {
            faceNormal = new Vector3f();
            faceUAxis = new Vector3f();
            float[][] faceCoordinates = faceProfile.facePlanarCoordinates(faceProfile.faceIdAt(0), faceNormal, faceUAxis);
            if (faceCoordinates == null) {
                ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
                return;
            }
            profileU = faceCoordinates[0];
            profileV = faceCoordinates[1];
        } else if (profileGb != null) {
            Object rawProfile = profileGb.slots().get(CurveGeometry.SLOT);
            if (rawProfile instanceof CurveGeometry profileCg && profileCg.pointCount() >= 3) {
                int pn = profileCg.pointCount();
                PackedPoints profilePoints = profileCg.positions;
                profileU = new float[pn];
                profileV = new float[pn];
                for (int i = 0; i < pn; i++) {
                    profileU[i] = profilePoints.get(i, 0); // X as U
                    profileV[i] = profilePoints.get(i, 1); // Y as V
                }
            } else {
                profileU = circleU(resolution, radius);
                profileV = circleV(resolution, radius);
            }
        } else {
            profileU = circleU(resolution, radius);
            profileV = circleV(resolution, radius);
        }

        HalfEdgeMesh mesh = new HalfEdgeMesh();
        PackedPoints pos = cg.positions;

        for (int ci = 0; ci < cg.curveCount(); ci++) {
            int off0 = cg.firstPoint(ci);
            int nPts = cg.pointCount(ci);
            if (nPts < 2) continue;

            Vector3f[] pts = new Vector3f[nPts];
            for (int i = 0; i < nPts; i++) {
                pts[i] = pos.at(off0 + i);
            }

            boolean closed = cg.closed[ci] && nPts > 2;
            int m = profileU.length;
            sweepAlongCurve(mesh, pts, nPts, closed, profileU, profileV, m, fillCaps, radiusClosure,
                    faceNormal, faceUAxis);
        }

        mesh.computeNormals();
        ctx.setOutput(GEOMETRY.name, curveGb.withMesh(mesh));
    }

    private static float[] circleU(int n, float radius) {
        float[] u = new float[n];
        for (int i = 0; i < n; i++) {
            double angle = 2.0 * Math.PI * i / n;
            u[i] = (float) (Math.cos(angle) * radius);
        }
        return u;
    }

    private static float[] circleV(int n, float radius) {
        float[] v = new float[n];
        for (int i = 0; i < n; i++) {
            double angle = 2.0 * Math.PI * i / n;
            v[i] = (float) (Math.sin(angle) * radius);
        }
        return v;
    }

    private static void sweepAlongCurve(HalfEdgeMesh mesh, Vector3f[] pts, int nSamples,
                                         boolean closed, float[] profileU, float[] profileV,
                                         int m, boolean fillCaps, FloatCurveKernel radiusClosure,
                                         Vector3f faceNormal, Vector3f faceUAxis) {
        Vector3f w = tangent(pts, 0, nSamples, closed);
        if (w.lengthSquared() < DEGENERATE_TANGENT_LENGTH_SQ) return;
        w.normalize();

        Vector3f uDir = new Vector3f();
        Vector3f vDir = new Vector3f();
        if (faceNormal == null) {
            MeshTopology.tangentFrame(w).getColumn(0, uDir);
        } else {
            new Quaternionf().rotateTo(faceNormal, w).transform(faceUAxis, uDir);
        }

        int[][] vid = new int[nSamples][m];

        for (int i = 0; i < nSamples; i++) {
            if (i > 0) {
                w = tangent(pts, i, nSamples, closed);
                if (w.lengthSquared() < DEGENERATE_TANGENT_LENGTH_SQ) w.set(0, 1, 0);
                w.normalize();
            }
            uDir.fma(-w.dot(uDir), w);
            if (uDir.lengthSquared() < DEGENERATE_TRANSPORT_LENGTH_SQ) MeshTopology.tangentFrame(w).getColumn(0, uDir);
            else uDir.normalize();
            vDir.set(w).cross(uDir).normalize();
            uDir.set(vDir).cross(w).normalize();

            Vector3f p = pts[i];
            float scale = 1.0f;
            if (radiusClosure != null) {
                float t = (nSamples > 1) ? (float) i / (nSamples - 1) : 0.5f;
                scale = radiusClosure.evaluate(t);
            }
            for (int k = 0; k < m; k++) {
                float pu = profileU[k] * scale;
                float pv = profileV[k] * scale;
                float x = p.x + uDir.x * pu + vDir.x * pv;
                float y = p.y + uDir.y * pu + vDir.y * pv;
                float z = p.z + uDir.z * pu + vDir.z * pv;
                vid[i][k] = mesh.addVertex(x, y, z);
            }
        }

        if (closed) {
            for (int i = 0; i < nSamples; i++) {
                int inext = (i + 1) % nSamples;
                for (int j = 0; j < m; j++) {
                    int jn = (j + 1) % m;
                    mesh.addFace(vid[i][j], vid[i][jn], vid[inext][jn], vid[inext][j]);
                }
            }
        } else {
            for (int i = 0; i < nSamples - 1; i++) {
                for (int j = 0; j < m; j++) {
                    int jn = (j + 1) % m;
                    mesh.addFace(vid[i][j], vid[i][jn], vid[i + 1][jn], vid[i + 1][j]);
                }
            }
            if (fillCaps && m >= 3) {
                addCap(mesh, vid[0], m, false);
                addCap(mesh, vid[nSamples - 1], m, true);
            }
        }
    }

    private static Vector3f tangent(Vector3f[] pts, int i, int n, boolean closed) {
        if (closed) {
            int prev = (i - 1 + n) % n;
            int next = (i + 1) % n;
            return new Vector3f(pts[next]).sub(pts[prev]);
        }
        if (i == 0) return new Vector3f(pts[1]).sub(pts[0]);
        if (i == n - 1) return new Vector3f(pts[i]).sub(pts[i - 1]);
        return new Vector3f(pts[i + 1]).sub(pts[i - 1]);
    }

    private static void addCap(HalfEdgeMesh mesh, int[] ring, int m, boolean flip) {
        Vector3f centroid = new Vector3f();
        Vector3f tmp = new Vector3f();
        for (int k = 0; k < m; k++) {
            mesh.vertexPosition(ring[k], tmp);
            centroid.add(tmp);
        }
        centroid.mul(1f / m);
        int cid = mesh.addVertex(centroid.x, centroid.y, centroid.z);
        for (int j = 0; j < m; j++) {
            int jn = (j + 1) % m;
            if (flip) mesh.addFace(cid, ring[j], ring[jn]);
            else mesh.addFace(cid, ring[jn], ring[j]);
        }
    }
}
