package ixdar.nodegraph.nodes.curve;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleFunction;

import org.joml.Matrix2f;
import org.joml.Vector3f;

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
import ixdar.geometry.mesh.sweep.CurveSweep;
import ixdar.geometry.mesh.sweep.ProfileSweep;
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
    public static final int MIN_PROFILE_POINTS = 3;

    public static final InputPort CURVE = new InputPort("curve", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort PROFILE_CURVE = new InputPort("profile_curve", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort PROFILE_FACE = new InputPort("profile_face", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort RADIUS =new InputPort("radius", PortType.FLOAT, 0.1f, 0.001f, 100f);
    public static final InputPort RESOLUTION = new InputPort("resolution", PortType.INT, 12, 3f, 128f);
    public static final InputPort FILL_CAPS = new InputPort("fill_caps", PortType.BOOLEAN, true);
    public static final InputPort RADIUS_CLOSURE = new InputPort("radius_closure", PortType.CLOSURE, null);
    public static final InputPort RADIUS_PROFILE = new InputPort("radius_profile", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort WIDTH = new InputPort("width_scale", PortType.CLOSURE, null);
    public static final InputPort DEPTH = new InputPort("depth_scale", PortType.CLOSURE, null);
    public static final InputPort ROLL = new InputPort("roll", PortType.CLOSURE, null);
    public static final InputPort SHEAR = new InputPort("shear", PortType.CLOSURE, null);
    public static final InputPort TWIST = new InputPort("twist", PortType.FLOAT, 0f);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "The one sweep node: sweeps a cross-section along a curve path on parallel-transported frames to make a tube, pipe, rail, moulding or extrusion. The cross-section is a circle, a profile curve, or the first face of a profile mesh, with optional radius closure for per-station scaling and cap filling; a radius_profile of (radius, distance) corners with a twist per corner makes surfaces of revolution along a straight path, closing to poles.";
    }

    @Override
    public Map<String, String> socketDocs() {
        Map<String, String> docs = new LinkedHashMap<>(Map.of(
                CURVE.name, "Path curve to sweep along.",
                PROFILE_CURVE.name, "Optional custom cross-section curve. If null, a circle of `radius` and `resolution` is used.",
                PROFILE_FACE.name, "Optional profile mesh whose first face is the cross-section, carried along the path with its normal aligned to the path tangent at the start; its corner count sets the segment resolution. Wins over profile_curve.",
                RADIUS.name, "Tube radius (ignored when profile_curve or profile_face is set).",
                RESOLUTION.name, "Vertices around the circular cross-section (ignored when profile_curve or profile_face is set).",
                FILL_CAPS.name, "If true, close the two ends of the tube with a disc; if false, leave open.",
                RADIUS_CLOSURE.name, "Optional float closure mapping t∈[0,1] along the path to a per-station radius multiplier. null = uniform.",
                RADIUS_PROFILE.name, "Optional curve whose points are (radius, distance along the path from its first point), one ring per point in order, so corners are exact and two rings may sit at one distance (a flat step). Past either end of the path the end tangent continues. The cross-section (`profile_face`, else `profile_curve`, a closing repeat of its first point dropped; the face's plane axes are U and V) is then drawn for radius 1 and scaled by each ring's radius (`radius`, `radius_closure` are ignored, and only the first curve of `curve` is swept). A point at radius 0 is one pole vertex; with fill_caps an end off the axis gets a flat polygon. Along +Y the cross-section's x is world +X and its y is world -Z.",
                TWIST.name, "With radius_profile: rotation of each ring about the path in radians (counterclockwise looking against the path), one value for all rings or a float field with one value per radius_profile point (build it with a `geometry` port naming that curve). Rings twisted against each other join in triangles along the shorter diagonal.",
                GEOMETRY.name, "Tube mesh as a geometry bundle, without the path curve, so field and placement nodes read the tube's vertices."
        ));
        docs.put(WIDTH.name, "Positive local X scale over normalized station index, multiplied by radius_closure.");
        docs.put(DEPTH.name, "Positive local Y scale over normalized station index, multiplied by radius_closure.");
        docs.put(ROLL.name, "Absolute rotation about the tangent in radians along the path. Use twist for radius_profile.");
        docs.put(SHEAR.name, "Local X displacement per unit of scaled Y before roll, over normalized station index.");
        return docs;
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVE, PROFILE_CURVE, PROFILE_FACE, RADIUS, RESOLUTION, FILL_CAPS, RADIUS_CLOSURE, RADIUS_PROFILE, TWIST,
                WIDTH, DEPTH, ROLL, SHEAR);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle curveGb = ctx.getInput(CURVE.name, GeometryBundle.class);
        CurveGeometry cg = CurveGeometry.of(curveGb);
        if (cg == null || cg.curveCount() == 0) {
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

        MeshTopology faceProfile = GeometryBundles.meshPart(ctx.getInput(PROFILE_FACE.name, GeometryBundle.class));
        boolean fromFace = faceProfile != null && faceProfile.faceCount() > 0;
        Vector3f faceNormal = fromFace ? new Vector3f() : null;
        Vector3f faceUAxis = fromFace ? new Vector3f() : null;
        CurveGeometry drawnProfile = CurveGeometry.of(ctx.getInput(PROFILE_CURVE.name, GeometryBundle.class));
        boolean drawnSection = fromFace || drawnProfile != null && drawnProfile.pointCount() >= MIN_PROFILE_POINTS;
        float[][] section;
        if (fromFace) {
            section = faceProfile.facePlanarCoordinates(faceProfile.faceIdAt(0), faceNormal, faceUAxis);
        } else if (drawnSection) {
            section = new float[2][drawnProfile.pointCount()];
            for (int point = 0; point < drawnProfile.pointCount(); point++) {
                section[0][point] = drawnProfile.positions.get(point, 0);
                section[1][point] = drawnProfile.positions.get(point, 1);
            }
        } else {
            section = new float[][] { circleU(resolution, radius), circleV(resolution, radius) };
        }
        if (section == null) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }

        FloatCurveKernel width = ctx.getInput(WIDTH.name, FloatCurveKernel.class);
        FloatCurveKernel depth = ctx.getInput(DEPTH.name, FloatCurveKernel.class);
        FloatCurveKernel roll = ctx.getInput(ROLL.name, FloatCurveKernel.class);
        FloatCurveKernel shear = ctx.getInput(SHEAR.name, FloatCurveKernel.class);
        boolean shaped = width != null || depth != null || roll != null || shear != null;
        CurveGeometry corners = CurveGeometry.of(ctx.getInput(RADIUS_PROFILE.name, GeometryBundle.class));
        if (corners != null && corners.pointCount() > 0 && cg.pointCount(0) >= 2) {
            if (shaped) {
                throw new IllegalArgumentException("Use radius_closure with width_scale, depth_scale, roll or shear. The distance profile has its own twist input.");
            }
            int rings = corners.pointCount();
            float[] ringRadius = new float[rings];
            float[] ringDistance = new float[rings];
            float[] ringTwist = new float[rings];
            Object twistInput = FieldBroadcast.getInputOrDefault(ctx, TWIST.name, TWIST.defaultValue);
            for (int ring = 0; ring < rings; ring++) {
                ringRadius[ring] = Math.abs(corners.positions.get(ring, 0));
                ringDistance[ring] = corners.positions.get(ring, 1);
                ringTwist[ring] = FieldBroadcast.floatAt(twistInput, ring, 0f);
            }
            Vector3f[] path = new Vector3f[cg.pointCount(0)];
            for (int point = 0; point < path.length; point++) {
                path[point] = cg.positions.at(cg.firstPoint(0) + point);
            }
            float[] sectionU = drawnSection ? section[0] : circleU(resolution, 1f);
            float[] sectionV = drawnSection ? section[1] : circleV(resolution, 1f);
            int sectionLast = sectionU.length - 1;
            if (sectionLast > 2 && sectionU[sectionLast] == sectionU[0] && sectionV[sectionLast] == sectionV[0]) {
                sectionU = Arrays.copyOf(sectionU, sectionLast);
                sectionV = Arrays.copyOf(sectionV, sectionLast);
            }
            HalfEdgeMesh revolved = new ProfileSweep(path, sectionU, sectionV, ringRadius, ringDistance, ringTwist,
                    fillCaps).build();
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty().withMesh(revolved));
            return;
        }

        FloatCurveKernel radiusClosure = ctx.getInput(RADIUS_CLOSURE.name, FloatCurveKernel.class);
        DoubleFunction<Matrix2f> transform = !shaped ? null : station -> {
            float t = (float) station;
            float u = width == null ? 1 : width.evaluate(t);
            float v = depth == null ? 1 : depth.evaluate(t);
            float angle = roll == null ? 0 : roll.evaluate(t);
            float slant = shear == null ? 0 : shear.evaluate(t);
            if (!(u > 0 && v > 0) || !Float.isFinite(u) || !Float.isFinite(v)
                    || !Float.isFinite(angle) || !Float.isFinite(slant)) {
                throw new IllegalArgumentException("Profile scales must be positive and all profile controls finite.");
            }
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            return new Matrix2f(u * cos, u * sin, v * (slant * cos - sin), v * (slant * sin + cos));
        };
        HalfEdgeMesh mesh = CurveSweep.sweep(cg, section, faceNormal, faceUAxis,
                radiusClosure == null ? null : station -> radiusClosure.evaluate((float) station), fillCaps, transform);
        mesh.computeNormals();
        ctx.setOutput(GEOMETRY.name, curveGb.withoutSlot(CurveGeometry.SLOT).withMesh(mesh));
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
}
