package ixdar.nodegraph.nodes.data;

import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshProjection;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;

@MeshNodeAnnotation(id = "raycast", category = NodeCategory.FIELD_DATA)
public class RaycastNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort TARGET = new InputPort("target", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort DIRECTION = new InputPort("direction", PortType.VECTOR3, new Vector3Value(0f, 0f, 1f));
    public static final OutputPort HIT = new OutputPort("hit", PortType.BOOLEAN);
    public static final OutputPort POSITION = new OutputPort("position", PortType.VECTOR3);
    public static final OutputPort NORMAL = new OutputPort("normal", PortType.VECTOR3);
    public static final OutputPort DISTANCE = new OutputPort("distance", PortType.FLOAT);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, TARGET, DIRECTION);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(HIT, POSITION, NORMAL, DISTANCE);
    }

    @Override
    public String description() {
        return "Cast a ray per point to measure nearest forward surface hit distance, position and normal without moving the input.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "Mesh vertices or curve points used as ray origins.",
                TARGET.name, "Mesh to intersect in the same coordinate frame.",
                DIRECTION.name, "Fixed or per-point direction. A zero vector misses.",
                HIT.name, "True for a forward intersection.",
                POSITION.name, "Nearest hit position or original point on miss.",
                NORMAL.name, "Winding normal of the struck face or zero on miss.",
                DISTANCE.name, "Distance in geometry units or zero on miss.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        PackedPoints origins = PointDomain.points(PointDomain.required(ctx, GEOMETRY));
        GeometryBundle target = ctx.getInput(TARGET.name, GeometryBundle.class);
        if (target == null || target.mesh() == null) {
            throw new IllegalArgumentException("Raycast requires a target mesh.");
        }
        Object field = FieldBroadcast.getInputOrDefault(ctx, DIRECTION.name, DIRECTION.defaultValue);
        PackedPoints directions = new PackedPoints(origins.size());
        Vector3f direction = new Vector3f();
        for (int point = 0; point < origins.size(); point++) {
            FieldBroadcast.vec3At(field, point, (Vector3Value) DIRECTION.defaultValue, direction);
            if (direction.isFinite() && direction.lengthSquared() > PointDomain.MIN_LENGTH_SQUARED) {
                directions.set(point, direction.normalize());
            }
        }
        MeshProjection result = MeshProjection.cast(origins, directions, target.mesh(), false);
        PackedPoints positions = origins.copy();
        PackedPoints normals = new PackedPoints(origins.size());
        boolean[] found = new boolean[origins.size()];
        for (int point = 0; point < origins.size(); point++) {
            if (result.hitFace[point] != MeshTopology.NONE) {
                found[point] = true;
                positions.add(point, directions.at(point).mul(result.offset[point]));
                normals.set(point, target.mesh().faceNormal(result.hitFace[point]));
            }
        }
        ctx.setOutput(HIT.name, new BoolField(found));
        ctx.setOutput(POSITION.name, new Vector3Field(positions));
        ctx.setOutput(NORMAL.name, new Vector3Field(normals));
        ctx.setOutput(DISTANCE.name, new FloatField(result.offset));
    }
}
