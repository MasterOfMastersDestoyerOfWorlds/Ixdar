package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.GeometryBundles;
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
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.RotationField;
import ixdar.nodegraph.field.RotationValue;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;

@MeshNodeAnnotation(id = "instance_on_points", category = NodeCategory.MODIFIERS)
public class InstanceOnPointsNode implements MeshNode {
    public static final String INSTANCE_MESH = "_instance_mesh";
    public static final RotationValue NO_ROTATION = new RotationValue(0f, 0f, 0f, 1f);
    public static final Vector3Value UNIT_SCALE = new Vector3Value(1f, 1f, 1f);
    public static final Vector3Value NO_EULER = new Vector3Value(0f, 0f, 0f);

    public static final InputPort POINTS = new InputPort("points", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort INSTANCE = new InputPort("instance", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort ROTATION = new InputPort("rotation", PortType.ROTATION, NO_ROTATION);
    public static final InputPort SCALE = new InputPort("scale", PortType.VECTOR3, UNIT_SCALE);
    public static final InputPort UNIFORM_SCALE = new InputPort("uniform_scale", PortType.FLOAT, 1f, 0f, 1000f);
    public static final OutputPort INSTANCES = new OutputPort("instances", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(POINTS, INSTANCE, ROTATION, SCALE, UNIFORM_SCALE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(INSTANCES);
    }

    @Override
    public String description() {
        return "Places a copy of an instance mesh at each point of a curve or mesh, each copy with its own rotation and scale taken from fields over the same points.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                POINTS.name, "Geometry bundle or curve whose points (curve points, else mesh vertices, in that order) act as placement locations. Fields on the other ports need one element per point: build them with a `geometry` port naming this same input.",
                INSTANCE.name, "Source mesh to be copied at each point.",
                ROTATION.name, "Per-point rotation applied to each instance: a rotation or rotation field (align_rotation_to_vector), or Euler XYZ angles in radians as transform_geometry takes them, a vector or a Vector3 field; fields have one element per point.",
                SCALE.name, "Per-point scale <x,y,z> applied before rotation: a single vector or a Vector3 field with one element per point. Default <1,1,1>.",
                UNIFORM_SCALE.name, "Per-point uniform scale multiplying `scale`: a number or a float field with one element per point. Default 1.",
                INSTANCES.name, "Output bundle containing all instances, without the points' curve, so field nodes read its vertices. Call realize_instances to flatten to a single mesh."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle pts = ctx.getInput(POINTS.name, GeometryBundle.class);
        GeometryBundle instance = ctx.getInput(INSTANCE.name, GeometryBundle.class);
        MeshTopology inst = GeometryBundles.meshPart(instance);
        Object rotation = FieldBroadcast.getInputOrDefault(ctx, ROTATION.name, ROTATION.defaultValue);
        Object scale = FieldBroadcast.getInputOrDefault(ctx, SCALE.name, SCALE.defaultValue);
        Object uniform = FieldBroadcast.getInputOrDefault(ctx, UNIFORM_SCALE.name, UNIFORM_SCALE.defaultValue);
        if (pts == null || inst == null || inst.vertexCount() == 0) {
            ctx.setOutput(INSTANCES.name, GeometryBundle.empty());
            return;
        }
        PackedPoints points = PointDomain.points(pts);
        if (points.size() == 0) {
            ctx.setOutput(INSTANCES.name, pts.withSlot(INSTANCE_MESH, inst));
            return;
        }
        int[] fieldLengths = {
                rotation instanceof RotationField field ? field.length()
                        : rotation instanceof Vector3Field euler ? euler.length() : points.size(),
                scale instanceof Vector3Field field ? field.length() : points.size(),
                uniform instanceof FloatField field ? field.length() : points.size() };
        String[] fieldPorts = { ROTATION.name, SCALE.name, UNIFORM_SCALE.name };
        for (int port = 0; port < fieldLengths.length; port++) {
            if (fieldLengths[port] != points.size()) {
                ctx.reportFailure("instance_on_points: the " + fieldPorts[port] + " field has " + fieldLengths[port]
                        + " elements but the points have " + points.size() + ": the field node (input_tangent,"
                        + " input_normal, input_position, random_value) must name the points input as its"
                        + " geometry.");
                return;
            }
        }

        int vertices = inst.vertexCount();
        int faces = inst.faceCount();
        int[] activeVertexById = new int[inst.vertexIdBound()];
        PackedPoints source = inst.packedPositions(activeVertexById);

        Quaternionf quaternion = new Quaternionf();
        PackedPoints placed = new PackedPoints(points.size() * vertices);
        Matrix3f linear = new Matrix3f();
        int[] placedSizes = new int[points.size() * faces];
        int cornerCount = inst.copyFaceSizesInto(placedSizes);
        Vector3f scaleAt = new Vector3f();
        int[] placedCorners = new int[points.size() * cornerCount];
        inst.copyFaceCornersInto(activeVertexById, placedSizes, placedCorners);
        boolean firstMirrored = false;
        Vector3f vertex = new Vector3f();
        for (int point = 0; point < points.size(); point++) {
            if (rotation instanceof RotationField field) {
                RotationValue turn = field.rotationAt(point);
                quaternion.set(turn.x(), turn.y(), turn.z(), turn.w()).normalize();
            } else if (rotation instanceof RotationValue turn) {
                quaternion.set(turn.x(), turn.y(), turn.z(), turn.w()).normalize();
            } else {
                FieldBroadcast.vec3At(rotation, point, NO_EULER, vertex);
                quaternion.rotationXYZ(vertex.x, vertex.y, vertex.z);
            }
            quaternion.get(linear);
            FieldBroadcast.vec3At(scale, point, UNIT_SCALE, scaleAt);
            scaleAt.mul(FieldBroadcast.floatAt(uniform, point, 1f));
            for (int v = 0; v < vertices; v++) {
                vertex.set(source.get(v, 0) * scaleAt.x, source.get(v, 1) * scaleAt.y, source.get(v, 2) * scaleAt.z);
                linear.transform(vertex);
                placed.set(point * vertices + v, vertex.x + points.get(point, 0), vertex.y + points.get(point, 1),
                        vertex.z + points.get(point, 2));
            }
            boolean mirrored = scaleAt.x * scaleAt.y * scaleAt.z < 0f;
            int start = point * cornerCount;
            if (point > 0) {
                System.arraycopy(placedSizes, 0, placedSizes, point * faces, faces);
                for (int c = 0; c < cornerCount; c++) {
                    placedCorners[start + c] = placedCorners[c] + point * vertices;
                }
            }
            if (mirrored != firstMirrored) {
                for (int face = 0; face < faces; face++) {
                    int size = placedSizes[face];
                    HalfEdgeMeshOps.reverseWinding(placedCorners, start, size, 1);
                    start += size;
                }
            }
            if (point == 0) {
                firstMirrored = mirrored;
            }
        }
        HalfEdgeMesh out = HalfEdgeMeshOps.bulkAllocateMixed(placed, placedSizes, placedCorners);
        out.computeNormals();
        GeometryBundle placedBundle = pts.withoutSlot(CurveGeometry.SLOT).withoutSlot(MeshLabels.SLOT).withMesh(out)
                .withSlot(INSTANCE_MESH, inst);
        MeshLabels instanceLabels = MeshLabels.of(instance);
        if (instanceLabels != null && instanceLabels.fits(inst)) {
            int[] sourceFace = new int[out.faceCount()];
            for (int placedFace = 0; placedFace < sourceFace.length; placedFace++) {
                sourceFace[placedFace] = inst.faceIdAt(placedFace % faces);
            }
            placedBundle = placedBundle.withSlot(MeshLabels.SLOT, instanceLabels.carriedTo(out, sourceFace));
        }
        ctx.setOutput(INSTANCES.name, placedBundle);
    }
}
