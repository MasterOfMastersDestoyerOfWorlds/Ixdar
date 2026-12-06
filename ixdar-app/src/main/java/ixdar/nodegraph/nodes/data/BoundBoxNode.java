package ixdar.nodegraph.nodes.data;

import java.util.List;

import org.joml.Vector3f;

import java.util.Map;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.GeometryBundles;
import ixdar.geometry.mesh.data.representation.MeshTopology;

@MeshNodeAnnotation(id = "bound_box", category = NodeCategory.FIELD_DATA)
public class BoundBoxNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort MIN = new OutputPort("min", PortType.VECTOR3);
    public static final OutputPort MAX = new OutputPort("max", PortType.VECTOR3);

    @Override
    public String description() {
        return "Computes the axis-aligned bounding box of a geometry's mesh, or of its curve points when it has no mesh, outputting its min and max corner vectors.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input geometry bundle to measure.",
                MIN.name, "Lower corner: <min_x, min_y, min_z>.",
                MAX.name, "Upper corner: <max_x, max_y, max_z>. Extent = max - min."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(MIN, MAX);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle geometry = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        MeshTopology mesh = GeometryBundles.meshPart(geometry);
        Vector3f min = new Vector3f();
        Vector3f max = new Vector3f();
        CurveGeometry curves = CurveGeometry.of(geometry);
        if (mesh != null && mesh.vertexCount() > 0) {
            mesh.boundsMin(min);
            mesh.boundsMax(max);
        } else if (curves != null && curves.pointCount() > 0) {
            min.set(Float.MAX_VALUE);
            max.set(-Float.MAX_VALUE);
            for (int point = 0; point < curves.positions.size(); point++) {
                Vector3f position = curves.positions.at(point);
                min.min(position);
                max.max(position);
            }
        }
        ctx.setOutput(MIN.name, new Vector3Value(min.x, min.y, min.z));
        ctx.setOutput(MAX.name, new Vector3Value(max.x, max.y, max.z));
    }
}
