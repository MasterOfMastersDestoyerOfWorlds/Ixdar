package ixdar.automation.endpoints.mesh.dsl;

import java.io.File;
import java.io.IOException;

import com.google.gson.JsonObject;

import java.nio.file.Files;
import java.util.Map;

import ixdar.annotations.automation.APIMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.devtools.ValidateDsl;
import ixdar.automation.AutomationEndpoint;
import ixdar.platform.LaunchProperties;

@AutomationRouteAnnotation(path = "/mesh/dsl/validate", method = APIMethod.POST)
public class Validate extends AutomationEndpoint implements AutomationRoute {
    public static final String DSL = "dsl";
    public static final String EXPORT = "export";
    public static final int MAX_PATH_LENGTH = 4096;

    @Override
    public JsonObject endpointHandler(JsonObject body) throws IOException {
        String dslSource = body.has(DSL) ? body.get(DSL).getAsString() : "";
        String exportPath = body.has(EXPORT)
                ? body.get(EXPORT).getAsString()
                : null;

        if (dslSource.isEmpty()) {
            return failure("Missing required field: dsl (DSL source text or file path)");
        }

        File sourceFile = dslFile(dslSource);
        if (sourceFile != null) {
            dslSource = Files.readString(sourceFile.toPath());
        }

        String skillDir = LaunchProperties.userHome() + "/.ix/voyage/skills";
        Map<String, Object> result = ValidateDsl.validate(
                dslSource,
                sourceFile == null ? null : sourceFile.toPath(),
                skillDir,
                exportPath);
        JsonObject json = GSON.toJsonTree(result).getAsJsonObject();
        if (sourceFile != null) {
            json.addProperty("dslPath", sourceFile.getAbsolutePath());
        }
        return json;
    }

    /**
     * Interpret the {@code dsl} value as a filename when one exists, so callers can pass
     * either source text or a path. A relative path is tried against the working directory
     * and then the checkout root, so both spellings a caller might type resolve.
     *
     * @param dslValue the request's {@code dsl} field
     * @return the existing file it names, or {@code null} when it is source text
     */
    private static File dslFile(String dslValue) {
        if (dslValue.indexOf('\n') >= 0 || dslValue.length() > MAX_PATH_LENGTH) {
            return null;
        }
        File named = resolvePath(dslValue);
        return named != null && named.isFile() ? named : null;
    }

    @Override
    public RouteDoc describe() {
        return RouteDoc.builder()
                .description("Validate DSL source text, or the contents of a .dsl file path, against the skill schema.")
                .param(DSL, RouteParamType.STRING, true, "",
                        "DSL source text, or a path to a .dsl file; relative paths resolve against the scene's working directory.",
                        "ixdar-app/src/main/resources/dsl/skull.dsl")
                .param(EXPORT, RouteParamType.STRING, false, "",
                        "Optional path to export the probed output mesh as OBJ.", "~/probe.obj")
                .responseHint("{valid, nodeCount, errors:[...], warnings:[...], meshProbe:{...}, dslPath?}")
                .build();
    }
}
