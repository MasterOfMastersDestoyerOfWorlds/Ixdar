package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.ops.MeshProjection;
import ixdar.geometry.mesh.data.ops.MeshVertexOffset;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Value;

@MeshNodeAnnotation(id = "shrinkwrap", category = NodeCategory.MODIFIERS)
public class ShrinkwrapMeshNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort TARGET = new InputPort("target", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort OFFSET = new InputPort("offset", PortType.FLOAT, 0f, -1f, 1f);
    public static final InputPort DIRECTION = new InputPort("direction", PortType.VECTOR3,
            new Vector3Value(0f, 0f, 0f));
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, TARGET, OFFSET, DIRECTION);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Moves every vertex along its normal, or along a given direction, onto the target surface, to the"
                + " nearer hit forward or backward: wraps, projects or presses a sheet or a part onto a body;"
                + " vertices whose ray misses the target stay where they are.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input/output. Each vertex is cast both ways along its ray; topology is kept.",
                TARGET.name, "The surface projected onto, in the same coordinates as the geometry.",
                OFFSET.name, "Distance kept from the target along each vertex's ray (-1..1): positive stands"
                        + " further along the ray, outside the target for an outward ray, 0 lands on it.",
                DIRECTION.name, "VECTOR3 field: the ray each vertex is cast along, such as away from an axis (a"
                        + " radial projection) or one fixed axis, so every part of a mesh moves the way its own"
                        + " point does whatever its normals; <0,0,0> (default) casts along the vertex normal."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class),
                GeometryBundle.empty());
        GeometryBundle target = ctx.getInput(TARGET.name, GeometryBundle.class);
        MeshTopology mesh = base.mesh();
        if (mesh == null || target == null || target.mesh() == null || target.mesh().faceCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }
        float keep = FieldBroadcast.floatScalarOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, OFFSET.name, OFFSET.defaultValue), 0f);
        Object direction = FieldBroadcast.getInputOrDefault(ctx, DIRECTION.name, DIRECTION.defaultValue);
        PackedPoints positions = mesh.packedPositions(null);
        PackedPoints normalXyz = new PackedPoints(mesh.vertexCount());
        Vector3f normal = new Vector3f();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            FieldBroadcast.vec3At(direction, activeVertex, (Vector3Value) DIRECTION.defaultValue, normal);
            if (normal.lengthSquared() == 0f) {
                mesh.vertexNormal(mesh.vertexIdAt(activeVertex), normal);
            }
            normalXyz.set(activeVertex, normal.normalize());
        }
        MeshProjection hits = MeshProjection.along(positions, normalXyz, target.mesh());
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            if (hits.hitFace[activeVertex] == MeshTopology.NONE) {
                continue;
            }
            positions.add(activeVertex, normalXyz.at(activeVertex).mul(hits.offset[activeVertex] + keep));
        }
        ctx.setOutput(GEOMETRY.name, SlotCarry.carry(List.of(base), GeometryBundle.ofMesh(
                MeshVertexOffset.atPositions(mesh, positions))));
    }
}
