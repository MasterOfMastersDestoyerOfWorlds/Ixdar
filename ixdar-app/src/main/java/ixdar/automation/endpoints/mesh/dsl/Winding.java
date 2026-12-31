package ixdar.automation.endpoints.mesh.dsl;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ixdar.annotations.automation.ApiMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.automation.AutomationEndpoint;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.runtime.WindingAudit;
import ixdar.platform.Platforms;

/**
 * Names the nodes of a DSL that wound faces inward or inconsistently, and the mirroring transforms
 * on given lines that hide such winding, by a {@link WindingAudit} run beside the shown graph.
 */
@AutomationRouteAnnotation(path = "mesh/dsl/winding", method = ApiMethod.POST)
public class Winding extends AutomationEndpoint implements AutomationRoute {

    public static final String NAME = "name";

    public static final String NODE = "node";

    public static final String PORT = "port";

    public static final String MIRROR_LINES = "mirror_lines";

    public static final String INWARD_SHELLS = "inward_shells";

    public static final String UNORIENTED_EDGES = "unoriented_edges";

    public static final String FOLDED_FACES = "folded_faces";

    public static final String LOCATION = "location";

    public static final String INPUT_PREFIX = "input_";

    public static final long WAIT_SECONDS = 1800L;

    private static final String[] KIND_NAMES_BY_WINDING_AUDIT_INDEX = { INWARD_SHELLS, UNORIENTED_EDGES,
        FOLDED_FACES };

    private static final long MILLIS_PER_SECOND = 1000L;

    /**
     * {@code POST /mesh/dsl/winding}: runs the DSL keeping every intermediate and reports the
     * output's winding, the nodes that introduced inward shells or unoriented edges, and each mirror
     * on a named line with the output's inward shells once it is undone.
     *
     * @param body {@code name}, optional {@code node}, {@code port} and {@code mirror_lines}
     * @throws IOException never thrown directly; declared to satisfy the route contract
     * @return {@code {ok, inward_shells, unoriented_edges, origins, mirrors}}, or {@code {ok: false, error}}
     */
    @Override
    public JsonObject endpointHandler(JsonObject body) throws IOException {
        String requested = body.has(NAME) ? body.get(NAME).getAsString() : "";
        Path file = resolvePath(requested);
        if (file == null || !Platforms.files().isRegularFile(file)) {
            return failure("DSL file not found: " + requested);
        }
        String node = body.has(NODE) ? body.get(NODE).getAsString() : "";
        String port = body.has(PORT) ? body.get(PORT).getAsString() : LoadDsl.GEOMETRY;
        List<String> mirrorLines = new ArrayList<>();
        if (body.has(MIRROR_LINES) && body.get(MIRROR_LINES).isJsonArray()) {
            for (JsonElement line : body.getAsJsonArray(MIRROR_LINES)) {
                mirrorLines.add(line.getAsString());
            }
        }
        String source = new String(Platforms.files().readAllBytes(file), StandardCharsets.UTF_8);
        try {
            return runtime.runOnMainThread(() -> {
                WindingAudit audit = new WindingAudit();
                audit.audit(() -> NodeGraphRuntime.fromSource(source, file),
                        file.getFileName().toString(), node, port, mirrorLines);
                JsonObject result = success();
                String[] kinds = KIND_NAMES_BY_WINDING_AUDIT_INDEX;
                for (int kind = 0; kind < kinds.length; kind++) {
                    result.addProperty(kinds[kind], audit.outputWinding[kind]);
                }
                JsonArray origins = new JsonArray();
                for (int origin = 0; origin < audit.origins.size(); origin++) {
                    GraphNodeContext record = audit.origins.get(origin);
                    JsonObject entry = new JsonObject();
                    entry.addProperty("path", record.path);
                    entry.addProperty("type", record.type);
                    entry.addProperty(LOCATION, record.location());
                    for (int kind = 0; kind < kinds.length; kind++) {
                        entry.addProperty(kinds[kind], audit.originOutputWinding.get(origin)[kind]);
                        entry.addProperty(INPUT_PREFIX + kinds[kind], audit.originInputWinding.get(origin)[kind]);
                    }
                    origins.add(entry);
                }
                result.add("origins", origins);
                JsonArray mirrors = new JsonArray();
                for (int mirror = 0; mirror < audit.mirrors.size(); mirror++) {
                    Vector3Value scale = audit.mirrorScales.get(mirror);
                    JsonObject entry = new JsonObject();
                    entry.addProperty(LOCATION, audit.mirrors.get(mirror).location());
                    entry.addProperty("scale", scale.x() + ", " + scale.y() + ", " + scale.z());
                    entry.addProperty("inward_shells_unmirrored", audit.outputInwardShellsUnmirrored.get(mirror));
                    mirrors.add(entry);
                }
                result.add("mirrors", mirrors);
                return result;
            }, WAIT_SECONDS * MILLIS_PER_SECOND);
        } catch (Exception failed) {
            return failure(failed.getMessage() == null ? failed.toString() : failed.getMessage());
        }
    }

    @Override
    public RouteDoc describe() {
        return RouteDoc.builder()
                .commandName("mesh-dsl-winding")
                .description("Run a .dsl file keeping every intermediate and name each node whose output winds"
                        + " more shells inside out, more edges inconsistently, or folds more faces through"
                        + " their own shell, than its inputs, and what each mirroring transform on the given"
                        + " lines hides.")
                .param(NAME, RouteParamType.STRING, true, "", "The .dsl file, absolute or relative to the checkout.",
                        "tmp/sword.dsl")
                .param(NODE, RouteParamType.STRING, false, "", "Statement whose output is audited; empty for the last.",
                        "out_stone")
                .param(PORT, RouteParamType.STRING, false, LoadDsl.GEOMETRY, "Output port of that statement.",
                        LoadDsl.GEOMETRY)
                .param(MIRROR_LINES, RouteParamType.STRING_LIST, false, "",
                        "file:line of transform_geometry statements to rerun with a positive scale, the file"
                                + " spelled from the DSL's folder.",
                        "lib/sword_parts.dsl:38")
                .responseHint("{ok, inward_shells, unoriented_edges, folded_faces, origins:[{path, type, location,"
                        + " inward_shells, unoriented_edges, folded_faces, input_inward_shells,"
                        + " input_unoriented_edges, input_folded_faces}], mirrors:[{location,"
                        + " scale, inward_shells_unmirrored}]}")
                .waitSeconds(WAIT_SECONDS)
                .build();
    }
}
