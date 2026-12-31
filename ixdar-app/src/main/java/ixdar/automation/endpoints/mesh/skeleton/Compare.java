package ixdar.automation.endpoints.mesh.skeleton;

import java.io.IOException;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ixdar.annotations.automation.ApiMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.automation.AutomationEndpoint;
import ixdar.geometry.mesh.data.analysis.skeleton.MeshSkeletonComparator;
import ixdar.geometry.mesh.data.analysis.skeleton.MeshSkeletonExtractor;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.MeshTopology;

/**
 * Compare skeletons of two meshes: extract TEASAR from both, match branches,
 * compute errors, and return parameter recommendations. Pure CPU — no GL
 * context needed.
 */
@AutomationRouteAnnotation(id = "SkeletonCompare", path = "mesh/skeleton/compare", method = ApiMethod.POST)
public class Compare extends AutomationEndpoint implements AutomationRoute {
    public static final String GENERATED = "generated";
    public static final String REFERENCE = "reference";
    public static final String RESOLUTION = "resolution";
    public static final int DEFAULT_VOXEL_RESOLUTION = 128;
    @Override
    public JsonObject endpointHandler(JsonObject body) throws IOException {
        return compare(body, false);
    }

    /**
     * Run the same mesh loading and skeleton extraction for both comparison routes.
     * @param body request paths and resolution
     * @param detailed include per-joint deltas
     * @return comparison or a load error
     */
    public static JsonObject compare(JsonObject body, boolean detailed) {
        try {
            String generatedPath = body.has(GENERATED)
                    ? body.get(GENERATED).getAsString()
                    : "";
            String referencePath = body.has(REFERENCE)
                    ? body.get(REFERENCE).getAsString()
                    : "";
            int resolution = body.has(RESOLUTION)
                    ? body.get(RESOLUTION).getAsInt()
                    : DEFAULT_VOXEL_RESOLUTION;
            if (generatedPath.isEmpty() || referencePath.isEmpty()) {
                return failure("Provide 'generated' and 'reference' OBJ paths");
            }
            Path genFile = existingFile("--generated", generatedPath);
            Path refFile = existingFile("--reference", referencePath);

            MeshTopology genMesh = MeshLoader.load(genFile.toAbsolutePath().toString());
            MeshTopology refMesh = MeshLoader.load(refFile.toAbsolutePath().toString());

            MeshSkeletonExtractor.SkeletonResult genSkel = MeshSkeletonExtractor.extract(genMesh, resolution);
            MeshSkeletonExtractor.SkeletonResult refSkel = MeshSkeletonExtractor.extract(refMesh, resolution);

            Object comparison = detailed ? MeshSkeletonComparator.compareDetailed(genSkel, refSkel)
                    : MeshSkeletonComparator.compare(genSkel, refSkel);

            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            JsonObject result = JsonParser.parseString(
                    gson.toJson(comparison)).getAsJsonObject();
            result.addProperty(OK, true);
            result.addProperty("generated_path", genFile.toAbsolutePath().toString());
            result.addProperty("reference_path", refFile.toAbsolutePath().toString());
            result.addProperty(RESOLUTION, resolution);

            return result;
        } catch (Exception e) {
            return failure(e.getMessage());
        }
    }

    @Override
    public RouteDoc describe() {
        return RouteDoc.builder()
                .description("Compare TEASAR skeletons of two meshes and recommend parameter fixes.")
                .param(GENERATED, RouteParamType.STRING, true, "",
                        "Path to the generated mesh OBJ.", "out/generated.obj")
                .param(REFERENCE, RouteParamType.STRING, true, "",
                        "Path to the reference mesh OBJ.", "meshes/target.obj")
                .param(RESOLUTION, RouteParamType.INT, false, String.valueOf(DEFAULT_VOXEL_RESOLUTION),
                        "Voxel grid resolution for skeleton extraction.", "256")
                .responseHint("{ok, generated_path, reference_path, resolution, ...branchErrors}")
                .build();
    }
}
