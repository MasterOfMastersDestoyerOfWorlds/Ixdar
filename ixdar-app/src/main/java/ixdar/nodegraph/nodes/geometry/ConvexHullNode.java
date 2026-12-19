package ixdar.nodegraph.nodes.geometry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.cadoodlecad.manifold.ManifoldBindings;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.csg.ManifoldMeshBooleanBackend;
import ixdar.geometry.mesh.csg.ManifoldMeshExport;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;

/** Enclose mesh vertices in the smallest convex solid. */
@MeshNodeAnnotation(id = "convex_hull", desktopOnly = true, category = NodeCategory.GEOMETRY_OPERATIONS)
public final class ConvexHullNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort MESH = new OutputPort("mesh", PortType.GEOMETRY_BUNDLE);
    private static final String DEGENERATE_HULL = "A solid convex hull needs noncoplanar vertices.";

    @Override
    public String description() {
        return "Build a closed convex hull around all vertices of a mesh, bridging holes and concavities.";
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(MESH);
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "Mesh with at least four noncoplanar vertices in model coordinates.",
                MESH.name, "Outward-facing triangles. The new surface carries no source attributes.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle input = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        if (input == null || input.mesh() == null || input.mesh().vertexCount() < 4) {
            throw new IllegalArgumentException("A solid convex hull needs at least four vertices.");
        }
        PackedPoints points = input.mesh().packedPositions(null);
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
