package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

/** Alternating contact and stretch constraints for strands attached at their first point. */
@MeshNodeAnnotation(id = "collide_curves", category = NodeCategory.CURVE_OPERATIONS)
public final class CollideCurvesNode implements MeshNode {
    public static final InputPort CURVES = new InputPort("curves", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort TARGET = new InputPort("target", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort CLEARANCE = new InputPort("clearance", PortType.FLOAT, 0.001f, 0f, 100f);
    public static final InputPort ITERATIONS = new InputPort("iterations", PortType.INT, 8, 1f, 64f);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Push strands outside a solid while pinning roots and relaxing changes in length and curvature.";
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVES, TARGET, CLEARANCE, ITERATIONS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(CURVES.name, "Open polylines. The first point of each stays fixed even inside the target.",
                TARGET.name, "Closed, outward-wound collision mesh in curve coordinates.",
                CLEARANCE.name, "Desired centreline gap in model units. Include the strand radius.",
                ITERATIONS.name, "Relaxation passes. Coarse segments and deep folds can retain contacts.",
                GEOMETRY.name, "Adjusted polylines with point order and attributes preserved.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = ctx.getInput(CURVES.name, GeometryBundle.class);
        GeometryBundle target = ctx.getInput(TARGET.name, GeometryBundle.class);
        CurveGeometry strands = CurveGeometry.of(base);
        if (strands == null || target == null || target.mesh() == null || target.mesh().triangleCount() == 0) {
            throw new IllegalArgumentException("Supply strands and a collision mesh with faces.");
        }
        float gap = FieldBroadcast.numberInput(ctx, CLEARANCE).floatValue();
        int passes = FieldBroadcast.numberInput(ctx, ITERATIONS).intValue();
        if (!Float.isFinite(gap) || gap < 0 || passes < 1 || passes > 64) {
            throw new IllegalArgumentException("Use a nonnegative clearance and 1 to 64 iterations.");
        }
        TriangleBvh tree = TriangleBvh.over(target.mesh(), new int[target.mesh().triangleCount()]);
        PackedPoints normals = TriangleGeometry.normals(tree.positions, tree.triangleCorners);
        int[] stack = new int[tree.nodeCount];
        PackedPoints rest = strands.positions;
        PackedPoints moved = rest.copy();
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();
        Vector3f delta = new Vector3f();
        Vector3f push = new Vector3f();
        Vector3f closest = new Vector3f();
        Vector3f mid = new Vector3f();
        for (int curve = 0; curve < strands.curveCount(); curve++) {
            if (strands.closed[curve]) {
                throw new IllegalArgumentException("Rooted collision requires open curves.");
            }
            int root = strands.firstPoint(curve);
            int end = strands.curveOffsets[curve + 1];
            int low = root + 1;
            int high = end;
            for (int pass = 0; pass < passes; pass++) {
                if (pass > 0) {
                    for (int i = low; i < high && i + 1 < end; i++) {
                        moved.get(i - 1, a).sub(rest.get(i - 1, delta));
                        moved.get(i + 1, b).sub(rest.get(i + 1, delta));
                        moved.set(i, moved.get(i, mid).lerp(rest.get(i, delta).fma(0.5f, a.add(b)), 0.4f));
                    }
                    for (int i = high - 1; i >= low; i--) {
                        moved.get(i - 1, a);
                        moved.get(i, b).sub(a, delta);
                        float length = delta.length();
                        if (length > 0) {
                            float stretch = 1 - (float) Math.sqrt(rest.distanceSquared(i, i - 1)) / length;
                            if (i - 1 > root) {
                                stretch *= 0.5f;
                                moved.set(i - 1, a.fma(stretch, delta));
                            }
                            moved.set(i, b.fma(-stretch, delta));
                        }
                    }
                }
                int first = end;
                int last = root;
                for (int i = Math.max(root + 1, low - 1); i < high; i++) {
                    moved.get(i - 1, a);
                    moved.get(i, b);
                    for (int sample = 0; sample < 2; sample++) {
                        boolean endpoint = sample == 0;
                        Vector3f point = endpoint ? b : a.lerp(b, 0.5f, mid);
                        int triangle = tree.nearestSurfacePoint(point, closest, stack);
                        normals.get(triangle, push);
                        closest.sub(point);
                        float distance = closest.dot(push) > 0 ? -tree.nearestDistance : tree.nearestDistance;
                        if (distance < gap) {
                            if (distance != 0) {
                                push.set(closest).mul(-1 / distance);
                            }
                            push.mul(gap - distance);
                            moved.set(i, b.add(push));
                            if (!endpoint) {
                                moved.set(i - 1, a.add(push));
                            }
                            first = Math.min(first, endpoint ? i : i - 1);
                            last = i;
                        }
                        if (!endpoint) {
                            break;
                        }
                        b.sub(a, delta);
                        if (distance >= gap + delta.length() || delta.lengthSquared() == 0) {
                            break;
                        }
                        int hit = tree.nearestHit(a, delta, 1, stack);
                        if (hit >= 0 && normals.get(hit, push).dot(delta) < 0) {
                            float remaining = (float) (1 - tree.hitParameter);
                            moved.set(i, b.fma(gap - remaining * push.dot(delta), push));
                            first = Math.min(first, i - 1);
                            last = i;
                            break;
                        }
                        if (i - 1 == root) {
                            break;
                        }
                    }
                }
                if (pass == 0) {
                    if (last == root) {
                        break;
                    }
                    low = Math.max(root + 1, first - passes);
                    high = Math.min(end, last + passes + 1);
                }
            }
        }
        ctx.setOutput(GEOMETRY.name, base.withSlot(CurveGeometry.SLOT, strands.withPositions(moved)));
    }
}
