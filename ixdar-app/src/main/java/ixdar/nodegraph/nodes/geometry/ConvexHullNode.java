package ixdar.nodegraph.nodes.geometry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.cadoodlecad.manifold.ManifoldBindings;
import org.joml.Vector3d;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.grid2d.PolygonScan;
import ixdar.geometry.mesh.csg.ManifoldMeshBooleanBackend;
import ixdar.geometry.mesh.csg.ManifoldMeshExport;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;

/** Enclose spatial vertices in a solid or planar splines in separate convex outlines. */
@MeshNodeAnnotation(id = "convex_hull", desktopOnly = true, category = NodeCategory.GEOMETRY_OPERATIONS)
public final class ConvexHullNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort SOLID = new InputPort("solid", PortType.BOOLEAN, false);
    public static final OutputPort MESH = new OutputPort("mesh", PortType.GEOMETRY_BUNDLE);
    public static final OutputPort CURVES = new OutputPort("curves", PortType.GEOMETRY_BUNDLE);
    private static final String DEGENERATE_HULL = "A solid convex hull needs noncoplanar vertices.";

    @Override
    public String description() {
        return "Build a closed convex outline around each flat curve independently, bridging concavities per spline,"
                + " or enclose mesh vertices or spatial points in one convex solid.";
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, SOLID);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(MESH, CURVES);
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "Mesh or curves. Each planar spline needs three noncollinear points.",
                SOLID.name, "Combine all curve points in a solid requiring four noncoplanar points. Meshes always produce solids.",
                CURVES.name, "Closed convex outlines in input spline order and winding, empty for solids.",
                MESH.name, "Outward-facing triangles. The new surface carries no source attributes.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle input = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        CurveGeometry curves = CurveGeometry.of(input);
        if (curves != null && !Boolean.TRUE.equals(ctx.getInput(SOLID.name, Boolean.class))) {
            List<PackedPoints> outlines = new ArrayList<>();
            boolean[] closed = new boolean[curves.curveCount()];
            Arrays.fill(closed, true);
            for (int curve = 0; curve < curves.curveCount(); curve++) {
                PackedPoints points = curves.curvePositions(curve);
                Vector3d normal = new Vector3d(curves.windingVector(curve));
                if (!normal.isFinite() || normal.lengthSquared() == 0) {
                    throw new IllegalArgumentException("Spline " + curve + " needs a finite, nonzero oriented area.");
                }
                normal.normalize();
                int axis = normal.maxComponent();
                int horizontal = (axis + 1) % 3;
                int vertical = (axis + 2) % 3;
                float[] projected = new float[2 * points.size()];
                Vector3d origin = new Vector3d(points.at(0));
                double uncertainty = 0;
                double deviation = 0;
                for (int point = 0; point < points.size(); point++) {
                    var position = points.at(point);
                    uncertainty = Math.max(uncertainty, Math.ulp(position.get(position.maxComponent())));
                    deviation = Math.max(deviation, Math.abs(new Vector3d(position).sub(origin).dot(normal)));
                    projected[2 * point] = position.get(horizontal);
                    projected[2 * point + 1] = position.get(vertical);
                }
                if (deviation > 3 * uncertainty) {
                    throw new IllegalArgumentException("Spline " + curve + " is not planar. Use solid=true for spatial points.");
                }
                int[] indices = PolygonScan.convexHull(projected);
                PackedPoints boundary = new PackedPoints(indices.length);
                for (int index = 0; index < indices.length; index++) {
                    int ordered = normal.get(axis) > 0 ? index : indices.length - 1 - index;
                    boundary.set(index, points.at(indices[ordered]));
                }
                outlines.add(boundary);
            }
            ctx.setOutput(CURVES.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.of(outlines, closed)));
            ctx.setOutput(MESH.name, GeometryBundle.empty());
            return;
        }
        PackedPoints points = curves != null ? curves.positions
                : input == null || input.mesh() == null ? null : input.mesh().packedPositions(null);
        if (points == null || points.size() < 4) {
            throw new IllegalArgumentException("A solid convex hull needs at least four vertices.");
        }
        ctx.setOutput(CURVES.name, GeometryBundle.empty());
        var vertices = new ArrayList<double[]>(points.size());
        for (int i = 0; i < points.size(); i++) {
            var point = points.at(i);
            if (!point.isFinite()) {
                throw new IllegalArgumentException("Nonfinite hull vertex " + i);
            }
            vertices.add(new double[] {point.x, point.y, point.z});
        }
        ManifoldMeshExport hull;
        var bindings = ManifoldMeshBooleanBackend.BINDINGS;
        try {
            var solid = bindings.hull(vertices);
            try {
                if (bindings.status(solid) != ManifoldBindings.ManifoldError.NO_ERROR) {
                    throw new IllegalStateException("Manifold rejected the convex hull");
                }
                hull = ManifoldMeshBooleanBackend.PROVENANCE.export(solid);
            } finally {
                bindings.delete(solid);
            }
        } catch (Throwable failure) {
            throw new IllegalStateException("Cannot build convex hull", failure);
        }
        if (hull.triangleCount() == 0) {
            throw new IllegalArgumentException(DEGENERATE_HULL);
        }
        PackedPoints positions = new PackedPoints(hull.vertexCount());
        for (int i = 0; i < positions.size(); i++) {
            int start = i * hull.propertiesPerVertex;
            positions.set(i, (float) hull.vertexProperties[start], (float) hull.vertexProperties[start + 1],
                    (float) hull.vertexProperties[start + 2]);
        }
        int[] corners = new int[hull.triangleCorners.length];
        for (int i = 0; i < corners.length; i++) {
            corners[i] = Math.toIntExact(hull.triangleCorners[i]);
        }
        var mesh = MeshLoader.indexedMesh(positions, null, corners, 3);
        if (!(mesh.signedVolume() > 0)) {
            throw new IllegalArgumentException(DEGENERATE_HULL);
        }
        ctx.setOutput(MESH.name, GeometryBundle.ofMesh(mesh));
    }
}
