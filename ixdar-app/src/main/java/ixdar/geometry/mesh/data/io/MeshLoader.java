package ixdar.geometry.mesh.data.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.InvalidMeshTopologyException;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.api.NodeContext;
import ixdar.platform.LaunchProperties;
import ixdar.platform.Platforms;

/**
 * Loads OBJ, PLY, OFF and glTF mesh files into a {@link HalfEdgeMesh}, or an {@link ArrayMesh} when
 * the file's faces have no half-edge form.
 * Supports vertex positions and optional normals; glTF also carries texture coordinates.
 */
public final class MeshLoader {
    public static final String COMMENT_PREFIX = "#";
    public static final String S = "\\s+";
    public static final String END_HEADER = "end_header";
    public static final String ELEMENT_VERTEX = "element vertex";
    public static final String OFF_HEADER = "OFF";

    public static final int FLOATS_PER_VERTEX = 3;

    public static final String MODULE_DIRECTORY = "ixdar-app";

    public static final String RESOURCE_DIRECTORY = "src/main/resources";

    public static final String POM_FILE = "pom.xml";

    public static final String DATA_ROOT_VARIABLE = "IXDAR_DATA_ROOT";
    public static final String PLACEHOLDER_START = "${";
    public static final String DATA_ROOT_PLACEHOLDER = PLACEHOLDER_START + DATA_ROOT_VARIABLE + "}";
    public static final String LEADING_SLASHES = "^[/\\\\]+";

    public static final String OBJ_EXTENSION = ".obj";
    public static final String PLY_EXTENSION = ".ply";
    public static final String OFF_EXTENSION = ".off";
    public static final String GLB_EXTENSION = ".glb";
    public static final String GLTF_EXTENSION = ".gltf";

    public static final List<String> MESH_EXTENSIONS = List.of(
            OBJ_EXTENSION, PLY_EXTENSION, OFF_EXTENSION, GLB_EXTENSION, GLTF_EXTENSION);

    private MeshLoader() {
    }

    /**
     * Load a mesh from an OBJ, PLY, OFF or glTF file. Auto-detects format by extension.
     *
     * @param path File path, absolute or relative to either the working directory or
     *             {@link #MODULE_DIRECTORY}
     * @throws IOException              if file cannot be read or parsed
     * @throws IllegalArgumentException if {@code path} is null/empty or has an
     *                                  unsupported extension
     * @return the loaded geometry, as {@link #indexedMesh} builds it
     */
    public static MeshTopology load(String path) throws IOException {
        String lower = path == null ? "" : path.toLowerCase();
        if (isGltf(lower)) {
            return loadGltfGeometry(resolve(path)).mesh();
        }
        return loadBundle(path).mesh();
    }

    /**
     * The mesh a file's flat arrays describe: a {@link HalfEdgeMesh} keeping the file's vertex and
     * face order, or an {@link ArrayMesh} over the arrays when the faces have no half-edge form.
     *
     * @param positions    one point per vertex; the mesh keeps it
     * @param normals      one normal per vertex of {@code positions}, or {@code null} to compute them
     *                     from the faces; an indexed mesh keeps it
     * @param faceIndices  vertex indices grouped by {@code vertsPerFace}
     * @param vertsPerFace corners per face
     * @return the half-edge mesh, else the indexed mesh of a non-manifold or degenerate file
     */
    public static MeshTopology indexedMesh(PackedPoints positions, PackedPoints normals, int[] faceIndices,
            int vertsPerFace) {
        try {
            HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocate(positions, faceIndices, vertsPerFace);
            mesh.computeNormals();
            if (normals != null) {
                int given = Math.min(normals.size(), mesh.vertexNormals.size());
                mesh.vertexNormals.slice(0, given).copyFrom(normals.slice(0, given));
            }
            return mesh;
        } catch (InvalidMeshTopologyException noHalfEdgeForm) {
            return ArrayMesh.fromDecoded(positions, normals, faceIndices, vertsPerFace);
        }
    }


    /**
     * Split polygons in input order before half-edge allocation so OBJ and PLY share the same diagonals.
     *
     * @param positions mesh vertices
     * @param normals optional vertex normals
     * @param faces polygon corners in file order
     * @param weldedOf vertex remapping after welding, or null for source indices
     * @return triangulated mesh
     */
    public static MeshTopology triangleFans(PackedPoints positions, PackedPoints normals, List<int[]> faces,
            int[] weldedOf) {
        int indexCount = 0;
        for (int[] face : faces) {
            if (face.length >= HalfEdgeMesh.TRIANGLE_CORNERS) {
                indexCount += (face.length - 2) * HalfEdgeMesh.TRIANGLE_CORNERS;
            }
        }
        int[] faceIndices = new int[indexCount];
        int[] fan = new int[0];
        int cursor = 0;
        for (int[] face : faces) {
            if (fan.length < HalfEdgeMesh.TRIANGLE_CORNERS * face.length) {
                fan = new int[HalfEdgeMesh.TRIANGLE_CORNERS * face.length];
            }
            int triangles = MeshTopology.triangleCorners(TriangulationRule.FAN, face.length, true,
                    fan);
            for (int slot = 0; slot < HalfEdgeMesh.TRIANGLE_CORNERS * triangles; slot++) {
                int vertex = face[fan[slot]];
                faceIndices[cursor++] = weldedOf == null ? vertex : weldedOf[vertex];
            }
        }

        if (faceIndices.length == 0) {
            return new HalfEdgeMesh();
        }
        return indexedMesh(positions, normals, faceIndices, HalfEdgeMesh.TRIANGLE_CORNERS);
    }

    /**
     * Load a mesh file together with the attributes the format carries: glTF texture coordinates
     * ride {@link CornerUvField#SLOT} per face corner and the PBR material rides
     * {@link MaterialData#SLOT}; the text formats contribute no slots.
     *
     * @param path File path, absolute or relative to either the working directory or
     *             {@link #MODULE_DIRECTORY}
     * @throws IOException              if file cannot be read or parsed
     * @throws IllegalArgumentException if {@code path} is null/empty or has an
     *                                  unsupported extension
     * @return bundle wrapping the loaded mesh
     */
    public static GeometryBundle loadBundle(String path) throws IOException {
        return loadBundle(path, false);
    }

    /**
     * Load a file with an explicit choice of polygon handling for PLY.
     *
     * @param path mesh file
     * @param triangulatePly split PLY polygons into triangle fans
     * @return mesh and file attributes
     * @throws IOException on a file read or parse error
     * @throws IllegalArgumentException on an empty path or unsupported extension
     */
    public static GeometryBundle loadBundle(String path, boolean triangulatePly) throws IOException {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("File path cannot be empty");
        }
        if (!isSupported(path)) {
            throw new IllegalArgumentException(
                    "Unsupported file format: " + path + ". Only " + String.join(", ", MESH_EXTENSIONS)
                            + " are supported");
        }
        String lower = path.toLowerCase();
        Path file = resolve(path);
        if (isGltf(lower)) {
            return loadGltf(file);
        }
        byte[] bytes = Platforms.files().readAllBytes(file);
        if (lower.endsWith(OBJ_EXTENSION)) {
            return GeometryBundle.ofMesh(
                    ObjMeshParser.load(new String(bytes, StandardCharsets.UTF_8)));
        } else if (lower.endsWith(PLY_EXTENSION)) {
            return GeometryBundle.ofMesh(triangulatePly ? PlyMeshParser.load(bytes, true)
                    : PlyMeshParser.load(bytes));
        }
        return GeometryBundle.ofMesh(OffMeshParser.load(bytes));
    }

    /**
     * Load the mesh file a node's path port names, resolved as {@link #resolve(NodeContext, String)}
     * does, so a node passes its context and the port's value and nothing else.
     *
     * @param ctx  the running node's context, which knows the DSL file's folder
     * @param path the port's value
     * @throws IOException              if the file cannot be read or parsed
     * @throws IllegalArgumentException if the path does not point forward or names no mesh format
     * @return bundle wrapping the loaded mesh
     */
    public static GeometryBundle loadBundle(NodeContext ctx, String path) throws IOException {
        return loadBundle(resolve(ctx, path).toString());
    }

    /**
     * Resolve a path as every file the program reads or writes does: against the checkout, then
     * under {@link #MODULE_DIRECTORY}, then under its {@link #RESOURCE_DIRECTORY}, so
     * {@code dsl/skull/base.ply} works; a {@link #DATA_ROOT_PLACEHOLDER} path resolves below
     * {@link #dataRoot()}. A file that exists nowhere resolves in the checkout, so there is one
     * {@code tmp/}.
     *
     * @param path file name or path as the caller wrote it
     * @return the data-root path, else the first candidate that exists, else the checkout one, absolute
     */
    public static Path resolve(String path) {
        if (path.startsWith(DATA_ROOT_PLACEHOLDER)) {
            String below = path.substring(DATA_ROOT_PLACEHOLDER.length()).replaceFirst(LEADING_SLASHES, "");
            return dataRoot().resolve(below);
        }
        Path checkout = checkoutRoot();
        Path module = checkout.resolve(MODULE_DIRECTORY);
        Path file = checkout.resolve(path);
        for (Path candidate : new Path[] { file, module.resolve(path), module.resolve(RESOURCE_DIRECTORY).resolve(path) }) {
            if (Platforms.files().exists(candidate)) {
                return candidate;
            }
        }
        return file;
    }

    /**
     * Resolve a path a node's port names: forward from the folder of the DSL file the node runs in,
     * or below {@link #dataRoot()} for a {@link #DATA_ROOT_PLACEHOLDER} path; a graph built from
     * text resolves as {@link #resolve(String)} does.
     *
     * @param ctx  the running node's context, which knows the DSL file's folder
     * @param path the port's value
     * @throws IllegalArgumentException when the path holds {@code ..}, is absolute, or starts with a
     *                                  drive, a slash or {@code ~}
     * @return the absolute file
     */
    public static Path resolve(NodeContext ctx, String path) {
        Path folder = ctx.sourceFolder();
        boolean underDataRoot = path.startsWith(DATA_ROOT_PLACEHOLDER);
        String rest = underDataRoot ? path.substring(DATA_ROOT_PLACEHOLDER.length()).replaceFirst(LEADING_SLASHES, "")
                : path;
        boolean backward = rest.isEmpty() || rest.startsWith("/") || rest.startsWith("\\") || rest.startsWith("~")
                || rest.contains(PLACEHOLDER_START) || rest.matches("^[A-Za-z]:.*");
        for (String segment : rest.split("[/\\\\]")) {
            backward |= segment.equals("..");
        }
        if (backward) {
            throw new IllegalArgumentException("'" + path + "': a DSL file path must point forward from the DSL"
                    + " file's folder (no '..', no drive, no leading slash or ~) or start with "
                    + DATA_ROOT_PLACEHOLDER);
        }
        Path file = underDataRoot || folder == null ? resolve(path) : folder.resolve(path);
        return file.toAbsolutePath().normalize();
    }

    /**
     * The checkout the program runs in: the nearest ancestor of the working directory (the module,
     * when launched as F5 and the CLI launch it) holding a {@value #POM_FILE} whose
     * {@link #MODULE_DIRECTORY} holds its own, else the working directory.
     *
     * @return absolute path to the checkout root
     */
    public static Path checkoutRoot() {
        Path workingDirectory = Path.of(LaunchProperties.workingDirectory()).toAbsolutePath()
                .normalize();
        for (Path candidate = workingDirectory; candidate != null; candidate = candidate.getParent()) {
            if (Platforms.files().isRegularFile(candidate.resolve(POM_FILE))
                    && Platforms.files().isRegularFile(candidate.resolve(MODULE_DIRECTORY).resolve(POM_FILE))) {
                return candidate;
            }
        }
        return workingDirectory;
    }

    /**
     * This machine's data root, whose folders hold data kept out of the repositories (the crawfish
     * scans live in {@code crawfish/}): the {@link LaunchProperties#DATA_ROOT} property, else the
     * {@link #DATA_ROOT_VARIABLE} variable, else the user's home directory.
     *
     * @return the data root, which need not exist
     */
    public static Path dataRoot() {
        String property = LaunchProperties.dataRoot();
        if (property != null && !property.isBlank()) {
            return Path.of(property);
        }
        String variable = System.getenv(DATA_ROOT_VARIABLE);
        if (variable != null && !variable.isBlank()) {
            return Path.of(variable);
        }
        return Path.of(LaunchProperties.userHome());
    }

    /**
     * Whether {@code path} names a file {@link #load} can read, judged by extension alone.
     *
     * @param path file name or path, any case
     * @return {@code true} when the extension is one of {@link #MESH_EXTENSIONS}
     */
    public static boolean isSupported(String path) {
        String lower = path.toLowerCase();
        for (String extension : MESH_EXTENSIONS) {
            if (lower.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code lowerCasePath} names a glTF container, binary or JSON.
     *
     * @param lowerCasePath already lower-cased file name or path
     * @return {@code true} for {@code .glb} and {@code .gltf}
     */
    public static boolean isGltf(String lowerCasePath) {
        return lowerCasePath.endsWith(GLB_EXTENSION) || lowerCasePath.endsWith(GLTF_EXTENSION);
    }

    /**
     * Read a glTF container through {@link GltfMeshParser}, adding the material slot. The parser is
     * plain Java over the platform's JSON reader, so this path works in the browser build too.
     *
     * @param file resolved path of the glTF file
     * @throws IOException if the file is missing or the parser rejects it
     * @return the parsed bundle carrying the file's UV and material slots
     */
    private static GeometryBundle loadGltf(Path file) throws IOException {
        if (!Platforms.files().exists(file)) {
            throw new IOException("No such glTF file: " + file);
        }
        return GltfMaterialReader.loadBundle(file.toString());
    }

    /**
     * Read a glTF container's geometry alone, leaving its images unread. {@link #load} takes this
     * path so a scan's textures are not decoded for a caller that only wants the mesh.
     *
     * @param file resolved path of the glTF file
     * @throws IOException if the file is missing or the parser rejects it
     * @return the parser's geometry-only bundle
     */
    private static GeometryBundle loadGltfGeometry(Path file) throws IOException {
        if (!Platforms.files().exists(file)) {
            throw new IOException("No such glTF file: " + file);
        }
        return GltfMeshParser.load(file.toString());
    }
}
