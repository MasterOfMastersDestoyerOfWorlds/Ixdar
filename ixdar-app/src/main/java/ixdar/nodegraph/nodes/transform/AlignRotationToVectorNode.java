package ixdar.nodegraph.nodes.transform;

import java.util.List;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.RotationField;
import ixdar.nodegraph.field.RotationValue;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.field.FieldBroadcast;

@MeshNodeAnnotation(id = "align_rotation_to_vector", category = NodeCategory.TRANSFORM)
public class AlignRotationToVectorNode implements MeshNode {
    public static final int QUATERNION_SIZE = 4;
    public static final float EPSILON = 1e-20f;

    public static final Vector3f UP = new Vector3f(0f, 1f, 0f);
    public static final Vector3f FORWARD = new Vector3f(0f, 0f, 1f);

    public static final Vector3Value UP_VALUE = new Vector3Value(0f, 1f, 0f);
    public static final Vector3Value NO_REFERENCE = new Vector3Value(0f, 0f, 0f);

    public static final InputPort VECTOR = new InputPort("vector", PortType.VECTOR3, UP_VALUE);
    public static final InputPort REFERENCE = new InputPort("reference", PortType.VECTOR3, NO_REFERENCE);
    public static final OutputPort ROTATION = new OutputPort("rotation", PortType.ROTATION);

    @Override
    public List<InputPort> inputs() {
        return List.of(VECTOR, REFERENCE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(ROTATION);
    }

    @Override
    public String description() {
        return "Computes a rotation quaternion that aligns the Y-up axis to the given direction vector, optionally twisting about it so +Z faces a reference direction (a curve tangent on a surface normal).";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                VECTOR.name, "Target direction, a vector or a per-point field. The resulting rotation maps +Y (<0,1,0>) onto this vector. Zero vectors are treated as +Y (identity rotation).",
                REFERENCE.name, "Optional twist direction, a vector or a per-point field of the same length as `vector`. After +Y is aligned, the rotation turns about `vector` so that +Z points as near this direction as it can (its projection perpendicular to `vector`). <0,0,0> or a reference parallel to `vector` leaves the twist free.",
                ROTATION.name, "Quaternion that rotates +Y onto the input vector; a rotation field when either input is a field."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        Object vectorInput = FieldBroadcast.getInputOrDefault(ctx, VECTOR.name, VECTOR.defaultValue);
        Object referenceInput = FieldBroadcast.getInputOrDefault(ctx, REFERENCE.name, REFERENCE.defaultValue);
        int length = FieldBroadcast.vec3Length(vectorInput, referenceInput);
        int count = Math.max(length, 1);
        float[] data = new float[count * QUATERNION_SIZE];
        Vector3f direction = new Vector3f();
        Vector3f reference = new Vector3f();
        Vector3f turned = new Vector3f();
        Quaternionf rotation = new Quaternionf();
        Quaternionf twist = new Quaternionf();
        for (int i = 0; i < count; i++) {
            FieldBroadcast.vec3At(vectorInput, i, UP_VALUE, direction);
            FieldBroadcast.vec3At(referenceInput, i, NO_REFERENCE, reference);
            if (direction.lengthSquared() < EPSILON) {
                direction.set(UP);
            } else {
                direction.normalize();
            }
            rotation.rotationTo(UP, direction);
            if (MeshTopology.projectOffAxis(reference, direction, EPSILON)) {
                rotation.transform(FORWARD, turned);
                float cosine = turned.dot(reference);
                float angle = (float) Math.atan2(direction.dot(turned.cross(reference)), cosine);
                twist.rotationAxis(angle, direction);
                twist.mul(rotation, rotation);
            }
            data[QUATERNION_SIZE * i] = rotation.x;
            data[QUATERNION_SIZE * i + 1] = rotation.y;
            data[QUATERNION_SIZE * i + 2] = rotation.z;
            data[QUATERNION_SIZE * i + 3] = rotation.w;
        }
        if (length == 0) {
            ctx.setOutput(ROTATION.name, new RotationValue(data[0], data[1], data[2], data[3]));
        } else {
            ctx.setOutput(ROTATION.name, new RotationField(data));
        }
    }
}
