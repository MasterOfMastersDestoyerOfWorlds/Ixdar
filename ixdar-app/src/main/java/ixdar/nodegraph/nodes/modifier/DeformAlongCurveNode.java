package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.ops.MeshCurveDeform;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.sweep.CurveRibbon;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Value;

@MeshNodeAnnotation(id = "deform_along_curve", category = NodeCategory.MODIFIERS)
public class DeformAlongCurveNode implements MeshNode {
    public static final String AXES = "XYZ";
    public static final Vector3Value AUTOMATIC_SIDE = new Vector3Value(0f, 0f, 0f);
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort CURVE = new InputPort("curve", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort ARC_AXIS = new InputPort("arc_axis", PortType.STRING, "X");
    public static final InputPort SIDE_AXIS = new InputPort("side_axis", PortType.STRING, "Y");
    public static final InputPort DEPTH_AXIS = new InputPort("depth_axis", PortType.STRING, "Z");
    public static final InputPort SIDE_DIRECTION = new InputPort("side_direction", PortType.VECTOR3, AUTOMATIC_SIDE);
    public static final InputPort CLOSE_SEAM = new InputPort("close_seam", PortType.BOOLEAN, true);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, CURVE, ARC_AXIS, SIDE_AXIS, DEPTH_AXIS, SIDE_DIRECTION, CLOSE_SEAM);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Bends a mesh to follow a curve, the way a bend, wrap, curl or path deformer does: one mesh axis becomes arc length along the curve, the other two the distance to its side and outward on the curve's moving frame, so a flat band, strap, frieze, garland, plate or trim becomes a ring round a circle, a loop round an oval, or an arch along a path. Reads the curve's exact arcs and Beziers, cuts edges where the bent edge would leave the curve, and welds a closed curve's seam when one full lap is covered.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input/output. The mesh to bend, laid out flat in arc, side and depth axes.",
                CURVE.name, "The curve to follow; its first curve is used. Exact segments (circle_curve, rounded join_curves, beziers) are read when it has them, else its polyline.",
                ARC_AXIS.name, "Mesh axis (X, Y or Z, optionally with a leading minus) whose coordinate becomes arc length from the curve's start; a closed curve repeats every lap, an open one runs straight on past its ends.",
                SIDE_AXIS.name, "Mesh axis whose coordinate becomes the distance to the curve's side, along the moving frame's side direction.",
                DEPTH_AXIS.name, "Mesh axis whose coordinate becomes the distance outward, along the frame's outward direction (tangent x side). Faces keep facing the way they did when the three axes are a right-handed set; a mirrored set reverses the winding.",
                SIDE_DIRECTION.name, "Side direction at the curve's start, its part along the curve dropped, <0, 0, 0> for the one curve_to_mesh starts from; it is carried along the curve on parallel-transported frames, a closed curve's frame turned evenly so that it meets itself.",
                CLOSE_SEAM.name, "Weld the two ends into one seamless ring when a closed curve is covered by exactly one lap of arc length; the matching is by the data's own spacing, with no distance to tune. No effect otherwise."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class),
                GeometryBundle.empty());
        MeshTopology mesh = base.mesh();
        if (mesh == null || mesh.vertexCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }
        CurveGeometry curves = CurveGeometry.of(ctx.getInput(CURVE.name, GeometryBundle.class));
        if (curves == null || curves.curveCount() == 0) {
            throw new IllegalArgumentException("deform_along_curve needs a curve to follow");
        }
        InputPort[] ports = { ARC_AXIS, SIDE_AXIS, DEPTH_AXIS };
        int[] axes = new int[ports.length];
        float[] signs = new float[ports.length];
        for (int part = 0; part < ports.length; part++) {
            String spec = String.valueOf(FieldBroadcast.getInputOrDefault(ctx, ports[part].name,
                    ports[part].defaultValue)).trim().toUpperCase();
            signs[part] = spec.startsWith("-") ? -1f : 1f;
            axes[part] = AXES.indexOf(spec.replaceFirst("^[-+]", ""));
            for (int earlier = 0; earlier < part; earlier++) {
                if (axes[part] < 0 || axes[part] == axes[earlier]) {
                    throw new IllegalArgumentException("deform_along_curve needs arc_axis, side_axis and depth_axis to be"
                            + " three different axes from X, Y, Z, got " + spec + " for " + ports[part].name);
                }
            }
        }
        Vector3Value side = FieldBroadcast.vector3ValueOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, SIDE_DIRECTION.name, SIDE_DIRECTION.defaultValue),
                AUTOMATIC_SIDE);
        Vector3f startSide = side.x() == 0f && side.y() == 0f && side.z() == 0f ? null
                : new Vector3f(side.x(), side.y(), side.z());
        Boolean closeSeam = ctx.getInput(CLOSE_SEAM.name, Boolean.class);
        CurveRibbon ribbon;
        try {
            ribbon = new CurveRibbon(curves, 0, startSide);
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException("deform_along_curve: " + failure.getMessage(), failure);
        }
        ctx.setOutput(GEOMETRY.name, SlotCarry.carry(List.of(base), GeometryBundle.ofMesh(
                MeshCurveDeform.deform(mesh, ribbon, axes, signs, closeSeam == null || closeSeam))));
    }
}
