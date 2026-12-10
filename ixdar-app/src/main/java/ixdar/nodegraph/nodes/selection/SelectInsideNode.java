package ixdar.nodegraph.nodes.selection;

import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Per-point selection of the vertices buried inside a closed target surface, deeper than a depth:
 * the part of a pattern or prop that passes through a body, to be cut away.
 */
@MeshNodeAnnotation(id = "select_inside", category = NodeCategory.SELECTION)
public class SelectInsideNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort TARGET = new InputPort("target", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort DEPTH = new InputPort("depth", PortType.FLOAT, 0f, -1f, 1f);
    public static final OutputPort SELECTION = new OutputPort("selection", PortType.BOOLEAN);

    private static final Vector3f WINDING_AXIS = new Vector3f(0f, 1f, 0f);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, TARGET, DEPTH);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(SELECTION);
    }

    @Override
    public String description() {
        return "Produces a per-point boolean selection: true for vertices inside a closed target mesh (buried in a"
                + " body, penetrating, intersecting it) by more than depth, measured to the nearest surface point.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Geometry whose vertices are tested.",
                TARGET.name, "One closed surface wound outward, such as a body whose parts were unioned; overlapping"
                        + " shells joined without a union give wrong answers near their crossings. Empty selects nothing.",
                DEPTH.name, "Least distance below the target surface a selected vertex lies; 0 selects every vertex"
                        + " inside, a negative depth also selects those within that distance outside.",
                SELECTION.name, "Per-point BOOLEAN mask, for delete_geometry with domain POINT.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle tested = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        GeometryBundle target = ctx.getInput(TARGET.name, GeometryBundle.class);
        PackedPoints positions = tested == null || tested.mesh() == null ? new PackedPoints(0)
                : tested.mesh().packedPositions(null);
        boolean[] inside = new boolean[positions.size()];
        boolean hasSurface = target != null && target.mesh() != null && target.mesh().faceCount() > 0;
        TriangleBvh surface = hasSurface ? TriangleBvh.over(target.mesh(), new int[target.mesh().triangleCount()])
                : null;
        float depth = FieldBroadcast.floatScalarOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, DEPTH.name, DEPTH.defaultValue), 0f);
        Vector3f point = new Vector3f();
        Vector3f closest = new Vector3f();
        int[] stack = hasSurface ? new int[Math.max(1, surface.nodeCount)] : null;
        for (int vertex = 0; vertex < inside.length && hasSurface; vertex++) {
            positions.get(vertex, point);
            surface.nearestSurfacePoint(point, closest, stack);
            float signedDistance = surface.agreedWinding(point, WINDING_AXIS, stack) != 0
                    ? -surface.nearestDistance : surface.nearestDistance;
            inside[vertex] = signedDistance < -depth;
        }
        ctx.setOutput(SELECTION.name, new BoolField(inside));
    }
}
