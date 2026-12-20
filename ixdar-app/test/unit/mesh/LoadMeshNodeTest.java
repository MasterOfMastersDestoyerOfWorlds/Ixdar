package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.nodegraph.api.MapNodeContext;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.nodes.data.LoadMeshNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.platform.LaunchProperties;

/**
 * The {@code load_mesh} node loads a mesh file through its port interface and
 * matches what {@link MeshLoader} returns directly.
 */
class LoadMeshNodeTest {

    private static final String OFF_PATH =
            "test/resources/quadlayout/figure_7/sphere_base_in_tri.off";

    private static final String DATA_ROOT = "test/resources";

    private static final String BELOW_DATA_ROOT = "quadlayout/figure_7/sphere_base_in_tri.off";

    private static final String DSL_RESOURCES = "src/main/resources/dsl";

    private static final String LOAD_MESH_CALL = "load_mesh(path=\"";

    private static final String SCAN = "crawfish/IMG_4111.glb";

    private static final String FORWARD = "scans/mesh.off";

    private static final String DSL_EXTENSION = ".dsl";

    @Test
    void plyTriangulationMatchesObjOnlyWhenRequested(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("quad.ply");
        Files.writeString(file, """
                ply
                format ascii 1.0
                element vertex 4
                property float x
                property float y
                property float z
                element face 1
                property list uchar int vertex_indices
                end_header
                0 0 0
                1 0 0
                1 1 0
                0 1 0
                4 0 1 2 3
                """);
        Path obj = folder.resolve("quad.obj");
        Files.writeString(obj, "v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nf 1 2 3 4\n");
        MeshTopology expected = MeshLoader.load(obj.toString());
        assertEquals(1, MeshLoader.load(file.toString()).faceCount());
        String source = "surface = " + LOAD_MESH_CALL + "quad.ply\", triangulate_ply=true)\n";
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(source, folder.resolve("quad.dsl"));
        MeshTopology actual = runtime.executeGraphToMesh("surface", LoadMeshNode.GEOMETRY.name);
        assertEquals(expected.faceCount(), actual.faceCount());
        for (int face = 0; face < expected.faceCount(); face++) {
            for (int corner = 0; corner < expected.faceVertexCount(face); corner++) {
                assertEquals(expected.faceVertexAt(face, corner), actual.faceVertexAt(face, corner));
            }
        }
    }

    @Test
    void loadsAnOffFileIntoAGeometryBundle() throws Exception {
        MeshTopology expected = MeshLoader.load(OFF_PATH);

        LoadMeshNode node = new LoadMeshNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(LoadMeshNode.PATH.name, OFF_PATH);
        node.evaluate(context);
        GeometryBundle bundle = context.getOutput(LoadMeshNode.GEOMETRY.name, GeometryBundle.class);

        assertEquals(expected.vertexCount(), bundle.mesh().vertexCount(),
                "the node loads the same vertices as the loader");
        assertEquals(expected.faceCount(), bundle.mesh().faceCount(),
                "the node loads the same faces as the loader");
        assertTrue(bundle.mesh().vertexCount() > 0, "the loaded mesh is not empty");
    }

    @Test
    void emptyPathReturnsAnEmptyBundle() {
        LoadMeshNode node = new LoadMeshNode();
        MapNodeContext context = new MapNodeContext(node);
        node.evaluate(context);
        GeometryBundle bundle = context.getOutput(LoadMeshNode.GEOMETRY.name, GeometryBundle.class);

        assertEquals(0, bundle.mesh().vertexCount(), "no path loads nothing");
    }

    @Test
    void missingFileThrows() {
        LoadMeshNode node = new LoadMeshNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(LoadMeshNode.PATH.name, "no/such/mesh.off");

        assertThrows(UncheckedIOException.class, () -> node.evaluate(context));
    }

    /**
     * DSL-152: a graph read from a file loads a mesh named forward from that file's folder, not
     * from the working directory.
     *
     * @param folder a scratch folder holding the DSL file and its mesh
     * @throws Exception when the graph fails
     */
    @Test
    void aGraphFileLoadsAMeshBesideIt(@TempDir Path folder) throws Exception {
        Files.createDirectories(folder.resolve("scans"));
        Files.copy(Path.of(OFF_PATH), folder.resolve("scans/sphere.off"));
        Path dsl = folder.resolve("model.dsl");
        String source = "mesh = " + LOAD_MESH_CALL + "scans/sphere.off\")\n";
        Files.writeString(dsl, source);

        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(source, dsl);
        GeometryBundle bundle = (GeometryBundle) runtime.executeGraphResult("mesh", LoadMeshNode.GEOMETRY.name);

        assertEquals(MeshLoader.load(OFF_PATH).faceCount(), bundle.mesh().faceCount(),
                "the path resolves from the DSL file's folder");
    }

    /**
     * DSL-152: a DSL path may not step back, start at a root, a drive or a home directory, or
     * hide a placeholder; each is refused naming the rule.
     */
    @Test
    void backwardAndAbsolutePathsAreRefused() {
        Path folder = Path.of("repo", "parts").toAbsolutePath();
        for (String path : List.of("../mesh.off", "scans/../../mesh.off", "/mesh.off", "\\mesh.off",
                "C:/Code/mesh.off", "~/mesh.off", "a/${HOME}/mesh.off",
                MeshLoader.DATA_ROOT_PLACEHOLDER + "/../mesh.off")) {
            String refused = assertThrows(IllegalArgumentException.class,
                    () -> MeshLoader.resolve(inFolder(folder), path), path).getMessage();
            assertTrue(refused.contains("must point forward"), refused);
        }
        assertEquals(folder.resolve(FORWARD), MeshLoader.resolve(inFolder(folder), FORWARD));
    }

    /**
     * DSL-152: every bundled graph names its files by the rule, so each one loads on any machine
     * and from any worktree.
     *
     * @throws IOException when a graph cannot be read
     */
    @Test
    void everyBundledGraphPathPointsForward() throws IOException {
        Pattern port = Pattern.compile("\\b(path|svg|template)=\"([^\"<]+)\"");
        List<String> broken = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of(DSL_RESOURCES))) {
            for (Path graph : files.filter(file -> file.toString().endsWith(DSL_EXTENSION)).toList()) {
                Matcher found = port.matcher(Files.readString(graph));
                while (found.find()) {
                    try {
                        MeshLoader.resolve(inFolder(graph.toAbsolutePath().getParent()), found.group(2));
                    } catch (IllegalArgumentException refused) {
                        broken.add(graph + ": " + found.group(2));
                    }
                }
            }
        }
        assertTrue(broken.isEmpty(), String.join("\n", broken));
    }

    private static MapNodeContext inFolder(Path folder) {
        return new MapNodeContext(new LoadMeshNode()).in(folder);
    }

    /**
     * TOOL-43: a path that starts with the data-root placeholder loads the file below the data
     * root the JVM property names, wherever the working directory is.
     */
    @Test
    void placeholderPathLoadsBelowTheDataRoot() throws Exception {
        String before = LaunchProperties.dataRoot();
        System.setProperty(LaunchProperties.DATA_ROOT, Path.of(DATA_ROOT).toAbsolutePath().toString());
        try {
            LoadMeshNode node = new LoadMeshNode();
            MapNodeContext context = new MapNodeContext(node);
            context.setInput(LoadMeshNode.PATH.name,
                    MeshLoader.DATA_ROOT_PLACEHOLDER + "/" + BELOW_DATA_ROOT);
            node.evaluate(context);
            GeometryBundle bundle = context.getOutput(LoadMeshNode.GEOMETRY.name, GeometryBundle.class);

            assertEquals(MeshLoader.load(OFF_PATH).faceCount(), bundle.mesh().faceCount(),
                    "the placeholder path loads the same file as its working-directory path");
        } finally {
            if (before == null) {
                System.clearProperty(LaunchProperties.DATA_ROOT);
            } else {
                System.setProperty(LaunchProperties.DATA_ROOT, before);
            }
        }
    }

    /**
     * TOOL-43: the data-root property wins over the environment, and a placeholder path resolves
     * below it however many separators follow the placeholder.
     */
    @Test
    void placeholderResolvesBelowThePropertyDataRoot() {
        String before = LaunchProperties.dataRoot();
        Path root = Path.of("some", "data", "root").toAbsolutePath();
        System.setProperty(LaunchProperties.DATA_ROOT, root.toString());
        try {
            assertEquals(root, MeshLoader.dataRoot(), "the property names the data root");
            assertEquals(root.resolve(SCAN), MeshLoader.resolve(MeshLoader.DATA_ROOT_PLACEHOLDER + "/" + SCAN),
                    "the placeholder resolves below the data root");
            assertEquals(root.resolve(SCAN), MeshLoader.resolve(MeshLoader.DATA_ROOT_PLACEHOLDER + "//" + SCAN),
                    "a doubled separator still resolves below the data root");
        } finally {
            if (before == null) {
                System.clearProperty(LaunchProperties.DATA_ROOT);
            } else {
                System.setProperty(LaunchProperties.DATA_ROOT, before);
            }
        }
    }

    /**
     * TOOL-43: with neither the property nor the variable set, the data root is the home
     * directory, where the crawfish scans live on the machines that have them.
     */
    @Test
    void unsetDataRootIsTheHomeDirectory() {
        assumeTrue(System.getenv(MeshLoader.DATA_ROOT_VARIABLE) == null, "the variable is unset");
        String before = LaunchProperties.dataRoot();
        System.clearProperty(LaunchProperties.DATA_ROOT);
        try {
            assertEquals(Path.of(System.getProperty("user.home")), MeshLoader.dataRoot(),
                    "the home directory is the default data root");
        } finally {
            if (before != null) {
                System.setProperty(LaunchProperties.DATA_ROOT, before);
            }
        }
    }

    /**
     * TOOL-43: every tracked crawfish graph loads its scan through the data root, so the same graph
     * loads on every machine; an absolute path names one machine's home directory.
     *
     * @throws IOException when a graph cannot be read
     */
    @Test
    void trackedCrawfishGraphsLoadTheirScansThroughTheDataRoot() throws IOException {
        List<Path> graphs = new ArrayList<>();
        try (Stream<Path> files = Files.list(Path.of(DSL_RESOURCES, "crawfish"))) {
            files.filter(file -> file.toString().endsWith(DSL_EXTENSION)).forEach(graphs::add);
        }
        for (String graph : List.of("crawfish_repaired.dsl", "crawfish_union.dsl",
                "crawfish_repair_export.dsl", "fixtures/crawfish_rings.dsl")) {
            graphs.add(Path.of(DSL_RESOURCES, graph));
        }
        assertTrue(graphs.size() > 4, "the crawfish scan graphs are found");
        for (Path graph : graphs) {
            for (String line : Files.readAllLines(graph)) {
                int load = line.indexOf(LOAD_MESH_CALL);
                if (load >= 0) {
                    assertTrue(line.startsWith(MeshLoader.DATA_ROOT_PLACEHOLDER,
                            load + LOAD_MESH_CALL.length()), graph + " loads " + line);
                }
            }
        }
    }
}
