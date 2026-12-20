package ixdar.nodegraph.nodes.modifier;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.SurfaceAnchors;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.Vector3Field;

/** Sample named triangle locations after position edits, without modifying the source surface. */
@MeshNodeAnnotation(id = "sample_surface_anchors", category = NodeCategory.MODIFIERS)
public final class SampleSurfaceAnchorsNode implements MeshNode {
    public static final InputPort SURFACE = new InputPort("surface", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort ANCHORS = new InputPort("anchors", PortType.STRING, "");
    public static final OutputPort POINTS = new OutputPort("points", PortType.GEOMETRY_BUNDLE);
    public static final OutputPort POSITION = new OutputPort("position", PortType.VECTOR3);
    public static final OutputPort NORMAL = new OutputPort("normal", PortType.VECTOR3);
    public static final OutputPort NAMES = new OutputPort("names", PortType.STRING);
    private static final int TRIANGLE_FIELDS = 8;
    private static final String SEPARATOR = ";";
    private static final String ERROR = "sample_surface_anchors: ";

    @Override
    public List<InputPort> inputs() {
        return List.of(SURFACE, ANCHORS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(POINTS, POSITION, NORMAL, NAMES);
    }

    @Override
    public String description() {
        return "Sample named barycentric landmarks on moving triangles as an ordered polyline and fields.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(SURFACE.name, "Mesh in its current pose. Referenced faces and fan corner order must persist.",
                ANCHORS.name, "Semicolon-separated name,face,v0,v1,v2,w0,w1,w2 rows. For polygons insert a zero-based fan after face (corners 0, fan+1, fan+2). Use "
                        + "unique names and nonnegative weights summing to one within 1e-6.",
                POINTS.name, "One open polyline through the samples, suitable for curve_to_mesh or instance_on_points.",
                POSITION.name, "Point positions in surface coordinates, in input order.",
                NORMAL.name, "Unit face normals in winding order, one per sample.",
                NAMES.name, "Semicolon-separated names in point order.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle source = ctx.getInput(SURFACE.name, GeometryBundle.class);
        String input = ctx.getInput(ANCHORS.name, String.class);
        if (source == null || source.mesh() == null || input == null || input.isBlank()) {
            throw new IllegalArgumentException(ERROR + "supply a mesh and at least one anchor");
        }
        String[] rows = input.split(SEPARATOR, -1);
        var names = new LinkedHashSet<String>();
        var positions = new PackedPoints(rows.length);
        var normals = new PackedPoints(rows.length);
        var anchor = new SurfaceAnchors(rows.length);
        Vector3f normal = new Vector3f();
        Vector3f position = new Vector3f();
        for (int i = 0; i < rows.length; i++) {
            String[] fields = rows[i].split(",", -1);
            String name = fields[0].trim();
            if ((fields.length != TRIANGLE_FIELDS && fields.length != TRIANGLE_FIELDS + 1) || name.isEmpty() || !names.add(name)) {
                throw new IllegalArgumentException(ERROR + "expected a unique name, face, three vertices and three weights at row " + (i + 1));
            }
            try {
                MeshTopology mesh = source.mesh();
                int faceId = Integer.parseInt(fields[1].trim());
                boolean polygon = fields.length > TRIANGLE_FIELDS;
                int fan = polygon ? Integer.parseInt(fields[2].trim()) : 0;
                int start = polygon ? 3 : 2;
                double a = Double.parseDouble(fields[start + 3]);
                double b = Double.parseDouble(fields[start + 4]);
                double c = Double.parseDouble(fields[start + 5]);
                double sum = a + b + c;
                if (!(a >= 0 && a <= 1 && b >= 0 && b <= 1 && c >= 0 && c <= 1
                        && Math.abs(sum - 1) <= SurfaceAnchors.SUM_TOLERANCE)) {
                    throw new IllegalArgumentException(ERROR + "invalid weights for " + name);
                }
                anchor.bind(mesh, i, faceId, fan, b / sum, c / sum);
                if (polygon != (mesh.faceVertexCount(faceId) > 3)
                        || anchor.first[i] != Integer.parseInt(fields[start].trim())
                        || anchor.second[i] != Integer.parseInt(fields[start + 1].trim())
                        || anchor.third[i] != Integer.parseInt(fields[start + 2].trim())) {
                    throw new IllegalArgumentException(ERROR + "triangle order changed for " + name);
                }
                anchor.sample(mesh, i, position, normal);
                if (!position.isFinite()) {
                    throw new IllegalArgumentException(ERROR + "nonfinite position for " + name);
                }
                positions.set(i, position);
                normals.set(i, normal);
            } catch (NumberFormatException invalid) {
                throw new IllegalArgumentException(ERROR + "invalid ID or weight for " + name, invalid);
            }
        }
        ctx.setOutput(POINTS.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT,
                CurveGeometry.singlePolyline(positions, false)));
        ctx.setOutput(POSITION.name, new Vector3Field(positions));
        ctx.setOutput(NORMAL.name, new Vector3Field(normals));
        ctx.setOutput(NAMES.name, String.join(SEPARATOR, names));
    }
}
