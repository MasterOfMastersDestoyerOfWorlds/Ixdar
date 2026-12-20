package ixdar.nodegraph.nodes.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.platform.LaunchProperties;

/**
 * Loads a mesh from an OBJ, PLY, OFF or glTF file into the graph, glTF texture coordinates riding
 * {@link CornerUvField#SLOT}; paths resolve as {@link MeshLoader#resolve} does.
 */
@MeshNodeAnnotation(id = "load_mesh", desktopOnly = true, category = NodeCategory.FIELD_DATA)
public class LoadMeshNode implements MeshNode {

    public static final InputPort PATH = new InputPort("path", PortType.STRING, "");
    public static final InputPort TRIANGULATE_PLY = new InputPort("triangulate_ply", PortType.BOOLEAN, false);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(PATH, TRIANGULATE_PLY);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public String description() {
        return "Loads a mesh from an OBJ, PLY, OFF or glTF (.glb/.gltf) file beside the DSL file or below"
                + " its folder, or below this machine's data root with a " + MeshLoader.DATA_ROOT_PLACEHOLDER
                + " prefix; '..', absolute paths and drives are refused.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                PATH.name, "File to load, forward from the DSL file's folder (source.glb, scans/left.ply);"
                        + " .obj, .ply, .off, .glb and .gltf are supported. A"
                        + " path starting " + MeshLoader.DATA_ROOT_PLACEHOLDER + " names a file below"
                        + " this machine's data root: the " + LaunchProperties.DATA_ROOT
                        + " property, else the " + MeshLoader.DATA_ROOT_VARIABLE
                        + " variable, else the home directory.",
                TRIANGULATE_PLY.name, "Split PLY polygons into triangle fans as OBJ does, for triangle-only"
                        + " operations such as repair_mesh. Other formats are unaffected.",
                GEOMETRY.name, "The loaded mesh as a geometry bundle; glTF files weld duplicate "
                        + "positions and add the " + CornerUvField.SLOT
                        + " slot holding TEXCOORD_0 as a per-corner UvField."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        Object pathInput = FieldBroadcast.getInputOrDefault(ctx, PATH.name, PATH.defaultValue);
        String path = pathInput instanceof String text ? text : "";
        if (path.isEmpty()) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }
        try {
            boolean triangulate = FieldBroadcast.boolAt(FieldBroadcast.getInputOrDefault(ctx,
                    TRIANGULATE_PLY.name, TRIANGULATE_PLY.defaultValue), 0, false);
            ctx.setOutput(GEOMETRY.name, triangulate
                    ? MeshLoader.loadBundle(MeshLoader.resolve(ctx, path).toString(), true)
                    : MeshLoader.loadBundle(ctx, path));
        } catch (IOException e) {
            throw new UncheckedIOException("load_mesh failed for " + path, e);
        }
    }
}
