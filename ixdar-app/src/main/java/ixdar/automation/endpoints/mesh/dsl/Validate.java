package ixdar.automation.endpoints.mesh.dsl;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

import com.google.gson.JsonObject;

import ixdar.annotations.automation.ApiMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.automation.AutomationEndpoint;
import ixdar.devtools.ValidateDsl;
import ixdar.platform.LaunchProperties;
import ixdar.platform.Platforms;

@AutomationRouteAnnotation(path = "/mesh/dsl/validate", method = ApiMethod.POST)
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

        Path named = dslSource.indexOf('\n') >= 0 || dslSource.length() > MAX_PATH_LENGTH ? null : resolvePath(dslSource);
        Path sourceFile = named != null && Platforms.files().isRegularFile(named) ? named : null;
        if (sourceFile != null) {
            dslSource = Platforms.files().local().readString(sourceFile);
        }

        String skillDir = LaunchProperties.userHome() + "/.ix/voyage/skills";
        Map<String, Object> result = ValidateDsl.validate(
                dslSource,
                sourceFile,
                skillDir,
                exportPath);
        JsonObject json = GSON.toJsonTree(result).getAsJsonObject();
        if (sourceFile != null) {
            json.addProperty("dslPath", sourceFile.toAbsolutePath().toString());
        }
        return json;
    }

    @Override
    public RouteDoc describe() {
        return RouteDoc.builder()
                .description("Validate DSL text or a file against the node registry. A valid nonempty graph runs for"
                        + " a mesh probe. Check meshProbe separately from valid.")
                .param(DSL, RouteParamType.STRING, true, "",
                        "DSL source text, or a path to a .dsl file; relative paths resolve against the scene's working directory.",
                        "ixdar-app/src/main/resources/dsl/skull.dsl")
                .param(EXPORT, RouteParamType.STRING, false, "",
                        "Optional path to export the probed output mesh as OBJ.", "~/probe.obj")
                .responseHint("{valid, nodeCount, errors:[...], warnings:[...], meshProbe:{...}, dslPath?}")
                .build();
    }
}
