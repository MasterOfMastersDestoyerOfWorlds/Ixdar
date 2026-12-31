package ixdar.automation.endpoints.mesh;

import java.io.IOException;
import java.nio.file.Path;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import ixdar.annotations.automation.ApiMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.automation.AutomationEndpoint;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.scenes.mesh.MeshNodeViewerScene;

@AutomationRouteAnnotation(path = "/mesh/topology", method = ApiMethod.POST)
public class Topology extends AutomationEndpoint implements AutomationRoute {
    public static final String PATH = "path";
    public static final String DUPLICATE_TOLERANCE = "duplicate_tolerance";

    public static final double DEFAULT_DUPLICATE_TOLERANCE = 1e-6;

    public static final long WAIT_SECONDS = 600;

    public static final int PATCH_BOUNDS_FLOATS = 6;

    public static final String FACES = "faces";

    public static final String INWARD_FACE_LIMIT = "inward_face_limit";

    public static final String INWARD_FACES = "inward_faces";

    /**
     * {@code POST /mesh/topology}: counts, edge-connected shells and boundary loops of a mesh
     * file, or of the active viewer mesh when no path is given.
     *
     * @param body optional {@code path} and {@code duplicate_tolerance}
     * @throws IOException when the mesh file cannot be read
     * @return the analysis, or an error object when no mesh can be resolved
     */
    @Override
    public JsonObject endpointHandler(JsonObject body) throws IOException {
        String path = body.has(PATH) ? body.get(PATH).getAsString() : "";
        double tolerance = body.has(DUPLICATE_TOLERANCE)
                ? body.get(DUPLICATE_TOLERANCE).getAsDouble()
                : DEFAULT_DUPLICATE_TOLERANCE;
        int inwardFaceLimit = body.has(INWARD_FACE_LIMIT) ? body.get(INWARD_FACE_LIMIT).getAsInt() : 0;
        if (!path.isEmpty()) {
            Path file = resolvePath(path);
            if (file == null) {
                return failure("File not found: " + path);
            }
            return report(MeshLoader.load(file.toAbsolutePath().toString()), tolerance, inwardFaceLimit, path);
        }
        try {
            return runtime.runOnMainThread(() -> {
                if (!(runtime.canvas instanceof MeshNodeViewerScene viewer)) {
                    return failure("MeshNodeViewerScene is not active");
                }
                MeshTopology mesh = viewer.getMesh();
                if (mesh == null) {
                    return failure("Mesh not loaded yet");
                }
                return report(mesh, tolerance, inwardFaceLimit, "");
            });
        } catch (Exception failed) {
            return failure(failed.getMessage() == null ? failed.toString() : failed.getMessage());
        }
    }

    @Override
    public RouteDoc describe() {
        return RouteDoc.builder()
                .description("Report mesh topology: element counts, shells with their Euler characteristic, "
                        + "boundary loops, non-manifold edges and duplicate-position vertices.")
                .param(PATH, RouteParamType.STRING, false, "",
                        "Mesh file to analyse; empty analyses the active viewer mesh.",
                        "/home/acw/crawfish/IMG_4109.glb")
                .param(DUPLICATE_TOLERANCE, RouteParamType.FLOAT, false,
                        String.valueOf(DEFAULT_DUPLICATE_TOLERANCE),
                        "Distance below which two vertices count as one position; 0 skips the scan.",
                        "1e-6")
                .param(INWARD_FACE_LIMIT, RouteParamType.INT, false, "0",
                        "Most inward faces to list by centre in inward_face_centres, so they can be framed and picked.", "20")
                .responseHint("{ok, source, vertex_count, edge_count, face_count, face_side_count, "
                        + "triangle_count, euler_characteristic, inward_face_count, "
                        + "boundary_edge_count, "
                        + "non_manifold_edge_count, unoriented_edge_count, isolated_vertex_count, "
                        + "non_manifold_boundary_vertex_count, unwalked_boundary_edge_count, "
                        + "duplicate_position_vertex_count, distinct_position_count, shell_count, "
                        + "boundary_loop_count, inward_shell_count, folded_face_count, "
                        + "shells:[{faces, vertices, edges, boundary_edges, boundary_loops, euler, "
                        + "signed_volume, inward_faces, unoriented_edges, wound_inward, "
                        + "reversed_normal_faces, shaded_inward, folded_faces, fold_depth, min_x, min_y, min_z, extent_x, extent_y, extent_z}, ...], "
                        + "orientation_patches:[{faces, inward_faces, bounds}, ...], inward_face_centres:[[x, y, z], ...], text}")
                .waitSeconds(WAIT_SECONDS)
                .build();
    }

    /**
     * Runs the analysis and renders it as the route's JSON body.
     *
     * @param mesh mesh to analyse
     * @param tolerance duplicate-position distance to pass the analysis
     * @param inwardFaceLimit most inward faces to list by centre
     * @param source path the mesh came from, empty when it is the active viewer mesh
     * @return the response payload
     */
    private static JsonObject report(MeshTopology mesh, double tolerance, int inwardFaceLimit, String source) {
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.duplicateTolerance = tolerance;
        analysis.analyze(mesh);
        JsonObject result = success();
        result.addProperty("source", source);
        result.addProperty("vertex_count", analysis.vertexCount);
        result.addProperty("edge_count", analysis.edgeCount);
        result.addProperty("face_count", analysis.faceCount);
        result.addProperty("face_side_count", analysis.faceSideCount);
        result.addProperty("triangle_count", analysis.triangleCount);
        result.addProperty("euler_characteristic", analysis.eulerCharacteristic);
        result.addProperty("inward_face_count", analysis.inwardFaceCount);
        result.addProperty("boundary_edge_count", analysis.boundaryEdgeCount);
        result.addProperty("non_manifold_edge_count", analysis.nonManifoldEdgeCount);
        result.addProperty("unoriented_edge_count", analysis.unorientedEdgeCount);
        result.addProperty("isolated_vertex_count", analysis.isolatedVertexCount);
        result.addProperty("non_manifold_boundary_vertex_count",
                analysis.nonManifoldBoundaryVertexCount);
        result.addProperty("unwalked_boundary_edge_count", analysis.unwalkedBoundaryEdgeCount);
        result.addProperty("duplicate_position_vertex_count", analysis.duplicatePositionVertexCount);
        result.addProperty("distinct_position_count", analysis.distinctPositionCount);
        result.addProperty("shell_count", analysis.shellCount);
        result.addProperty("boundary_loop_count", analysis.boundaryLoopCount);
        result.addProperty("inward_shell_count", analysis.inwardShellCount());
        result.addProperty("folded_face_count", analysis.foldedFaceCount());
        JsonArray shells = new JsonArray();
        for (int shell = 0; shell < analysis.shellFaceCounts.length; shell++) {
            JsonObject entry = new JsonObject();
            entry.addProperty(FACES, analysis.shellFaceCounts[shell]);
            entry.addProperty("vertices", analysis.shellVertexCounts[shell]);
            entry.addProperty("edges", analysis.shellEdgeCounts[shell]);
            entry.addProperty("boundary_edges", analysis.shellBoundaryEdgeCounts[shell]);
            entry.addProperty("boundary_loops", analysis.shellBoundaryLoopCounts[shell]);
            entry.addProperty("euler", analysis.shellEulerCharacteristics[shell]);
            entry.addProperty("signed_volume", analysis.shellSignedVolumes[shell]);
            entry.addProperty(INWARD_FACES,analysis.shellInwardFaceCounts[shell]);
            entry.addProperty("unoriented_edges", analysis.shellUnorientedEdgeCounts[shell]);
            entry.addProperty("wound_inward", analysis.isWoundInward(shell));
            entry.addProperty("reversed_normal_faces", analysis.shellReversedNormalFaceCounts[shell]);
            entry.addProperty("shaded_inward", analysis.isShadedInward(shell));
            entry.addProperty("folded_faces", analysis.foldedFaceCount(shell));
            entry.addProperty("fold_depth", analysis.foldDepth(shell));
            int box = shell * PATCH_BOUNDS_FLOATS;
            entry.addProperty("min_x", analysis.shellBounds[box]);
            entry.addProperty("min_y", analysis.shellBounds[box + 1]);
            entry.addProperty("min_z", analysis.shellBounds[box + 2]);
            entry.addProperty("extent_x", analysis.shellBounds[box + 3] - analysis.shellBounds[box]);
            entry.addProperty("extent_y", analysis.shellBounds[box + 4] - analysis.shellBounds[box + 1]);
            entry.addProperty("extent_z", analysis.shellBounds[box + 5] - analysis.shellBounds[box + 2]);
            shells.add(entry);
        }
        result.add("shells", shells);
        JsonArray patches = new JsonArray();
        for (int patch = 0; patch < analysis.patchFaceCounts.length; patch++) {
            JsonObject entry = new JsonObject();
            entry.addProperty(FACES, analysis.patchFaceCounts[patch]);
            entry.addProperty(INWARD_FACES,analysis.patchInwardFaceCounts[patch]);
            JsonArray bounds = new JsonArray();
            for (int corner = 0; corner < PATCH_BOUNDS_FLOATS; corner++) {
                bounds.add(analysis.patchBounds[patch * PATCH_BOUNDS_FLOATS + corner]);
            }
            entry.add("bounds", bounds);
            patches.add(entry);
        }
        result.add("orientation_patches", patches);
        JsonArray centres = new JsonArray();
        float[] centroids = analysis.inwardFaceCentroids(inwardFaceLimit);
        for (int face = 0; face * PackedPoints.XYZ < centroids.length; face++) {
            JsonArray centre = new JsonArray();
            for (int axis = 0; axis < PackedPoints.XYZ; axis++) {
                centre.add(centroids[face * PackedPoints.XYZ + axis]);
            }
            centres.add(centre);
        }
        result.add("inward_face_centres", centres);
        result.addProperty("text", analysis.toText());
        return result;
    }
}
