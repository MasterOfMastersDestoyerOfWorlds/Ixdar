package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

import org.apache.commons.math3.linear.Array2DRowRealMatrix;
import org.apache.commons.math3.linear.DecompositionSolver;
import org.apache.commons.math3.linear.LUDecomposition;
import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshVertexOffset;
import ixdar.geometry.mesh.data.paths.spline.SurfaceWaypoints;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Field;

/** Interpolate displacements and pins with the compact Wendland C2 kernel in a single rest frame. */
@MeshNodeAnnotation(id = "deform_handles", category = NodeCategory.MODIFIERS)
public final class DeformHandlesNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort HANDLES = new InputPort("handles", PortType.STRING, "");
    public static final InputPort OFFSETS = new InputPort("offsets", PortType.STRING, "");
    public static final InputPort RADIUS = new InputPort("radius", PortType.FLOAT, 1f);
    public static final InputPort STRENGTH = new InputPort("strength", PortType.FLOAT, 1f);
    public static final OutputPort RESULT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);
    public static final int MAX_HANDLES = 256;
    public static final int WENDLAND_LINEAR = 4;

    private String layout;
    private float support;
    private DecompositionSolver solver;

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, HANDLES, OFFSETS, RADIUS, STRENGTH);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(RESULT);
    }

    @Override
    public String description() {
        return "Move mesh landmarks together with compact radial basis functions. A zero offset pins a landmark even inside another handle.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(GEOMETRY.name, "Input and output mesh with the same vertex order.",
                HANDLES.name, "Rest centers as x,y,z triples separated by semicolons, at most 256 distinct points.",
                OFFSETS.name, "One displacement triple per center in the same order. Use 0,0,0 for a pin.",
                RADIUS.name, "Positive support distance in mesh units shared by all handles.",
                STRENGTH.name, "Per-vertex multiplier after interpolation. One gives the authored offsets at the centers.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        if (base == null || base.mesh() == null) {
            throw new IllegalArgumentException("Supply a mesh to deform.");
        }
        String centers = ctx.getInput(HANDLES.name, String.class);
        PackedPoints handles = SurfaceWaypoints.parse(centers);
        PackedPoints offsets = SurfaceWaypoints.parse(ctx.getInput(OFFSETS.name, String.class));
        int count = handles.size();
        if (count != offsets.size() || count > MAX_HANDLES) {
            throw new IllegalArgumentException("Supply matching handle and offset triples, up to " + MAX_HANDLES);
        }
        if (count == 0) {
            ctx.setOutput(RESULT.name, base);
            return;
        }
        float radius = FieldBroadcast.floatAt(FieldBroadcast.getInputOrDefault(ctx, RADIUS.name, RADIUS.defaultValue), 0, 1f);
        if (!Float.isFinite(radius) || radius <= 0) {
            throw new IllegalArgumentException("Handle radius must be finite and positive.");
        }
        double[][] targets = new double[count][3];
        for (int row = 0; row < count; row++) {
            for (int axis = 0; axis < 3; axis++) {
                targets[row][axis] = offsets.get(row, axis);
                if (!Float.isFinite(handles.get(row, axis)) || !Double.isFinite(targets[row][axis])) {
                    throw new IllegalArgumentException("Handle coordinates and offsets must be finite.");
                }
            }
        }
        double radiusSquared = (double) radius * radius;
        DoubleUnaryOperator kernel = squared -> {
            if (squared >= radiusSquared) {
                return 0;
            }
            double distance = Math.sqrt(squared) / radius;
            double falloff = 1 - distance;
            return falloff * falloff * falloff * falloff * (1 + WENDLAND_LINEAR * distance);
        };
        double[][] weights;
        synchronized (this) {
            if (!centers.equals(layout) || radius != support) {
                double[][] matrix = new double[count][count];
                for (int row = 0; row < count; row++) {
                    for (int column = 0; column <= row; column++) {
                        double x = (double) handles.get(row, 0) - handles.get(column, 0);
                        double y = (double) handles.get(row, 1) - handles.get(column, 1);
                        double z = (double) handles.get(row, 2) - handles.get(column, 2);
                        matrix[row][column] = kernel.applyAsDouble(x * x + y * y + z * z);
                        matrix[column][row] = matrix[row][column];
                    }
                }
                var factor = new LUDecomposition(new Array2DRowRealMatrix(matrix, false)).getSolver();
                if (!factor.isNonSingular()) {
                    throw new IllegalArgumentException("Handle centers coincide or cannot be resolved at this radius.");
                }
                solver = factor;
                layout = centers;
                support = radius;
            }
            weights = solver.solve(new Array2DRowRealMatrix(targets, false)).getData();
        }
        Object strength = FieldBroadcast.getInputOrDefault(ctx, STRENGTH.name, STRENGTH.defaultValue);
        MeshTopology mesh = base.mesh();
        PackedPoints field = new PackedPoints(mesh.vertexCount());
        Vector3f point = new Vector3f();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            mesh.vertexPosition(mesh.vertexIdAt(activeVertex), point);
            double dx = 0, dy = 0, dz = 0;
            for (int column = 0; column < count; column++) {
                double x = (double) point.x - handles.get(column, 0);
                double y = (double) point.y - handles.get(column, 1);
                double z = (double) point.z - handles.get(column, 2);
                double influence = kernel.applyAsDouble(x * x + y * y + z * z);
                dx += influence * weights[column][0];
                dy += influence * weights[column][1];
                dz += influence * weights[column][2];
            }
            float amount = FieldBroadcast.floatAt(strength, activeVertex, 1f);
            if (!Float.isFinite(amount) || !Float.isFinite((float) (amount * dx))
                    || !Float.isFinite((float) (amount * dy)) || !Float.isFinite((float) (amount * dz))) {
                throw new IllegalArgumentException("Handle displacement must be finite.");
            }
            field.set(activeVertex, (float) (amount * dx), (float) (amount * dy), (float) (amount * dz));
        }
        ctx.setOutput(RESULT.name, base.withMesh(MeshVertexOffset.apply(mesh, new Vector3Field(field))));
    }
}
