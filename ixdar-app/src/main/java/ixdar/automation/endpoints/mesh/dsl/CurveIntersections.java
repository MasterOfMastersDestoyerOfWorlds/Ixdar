package ixdar.automation.endpoints.mesh.dsl;

import java.nio.file.Path;

import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import ixdar.annotations.automation.APIMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.automation.AutomationEndpoint;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.nodes.data.LoadMeshNode;
import ixdar.scenes.model.ModelScene;

/** Locate curve segments that meet a surface in the graph's coordinate system. */
@AutomationRouteAnnotation(path = "/mesh/dsl/curve-intersections", method = APIMethod.POST)
public class CurveIntersections extends AutomationEndpoint implements AutomationRoute {
    private static final String CURVES = "curves";
    private static final String SURFACE = "surface";
    private static final String FILE = "file";
    private static final String SKIP = "skip";
    private static final String LIMIT = "limit";
    private static final int MAX_HITS = 1000;

    /** {@inheritDoc} */
    @Override
    public JsonObject endpointHandler(JsonObject body) {
        try {
            String source = body.has(CURVES) ? body.get(CURVES).getAsString().trim() : "";
            String surface = body.has(SURFACE) ? body.get(SURFACE).getAsString().trim() : "";
            String file = body.has(FILE) ? body.get(FILE).getAsString().trim() : "";
            int skip = body.has(SKIP) ? body.get(SKIP).getAsBigDecimal().intValueExact() : 0;
            int limit = body.has(LIMIT) ? body.get(LIMIT).getAsBigDecimal().intValueExact() : NodeInspect.DEFAULT_LIMIT;
            if (source.isEmpty() || surface.isEmpty() == file.isEmpty()) {
                return failure("Specify curves and exactly one of surface or file");
            }
            if (skip < 0 || limit < 0 || limit > MAX_HITS) {
                return failure("skip must be nonnegative and limit must be between 0 and " + MAX_HITS);
            }
            Object[] values = new Object[2];
            JsonObject status = runtime.runOnMainThread(() -> {
                if (!(runtime.canvas instanceof ModelScene scene) || scene.graph == null) {
                    return failure("Load a model scene with a DSL graph first");
                }
                String[] paths = { source, surface };
                for (int i = 0; i < paths.length; i++) {
                    if (!paths[i].isEmpty()) {
                        int dot = paths[i].lastIndexOf('.');
                        String path = dot < 0 ? paths[i] : paths[i].substring(0, dot);
                        String port = dot < 0 ? "geometry" : paths[i].substring(dot + 1);
                        values[i] = scene.graph.getNodeOutput(path, port);
                        var node = scene.graph.node(path);
                        if (i == 1 && values[i] == null && node != null && node.node instanceof LoadMeshNode
                                && port.equals(LoadMeshNode.GEOMETRY.name)
                                && node.getInputValue(LoadMeshNode.PATH.name) instanceof String input) {
                            values[i] = MeshLoader.resolve(node, input);
                        }
                    }
                }
                return success();
            });
            if (!status.get("ok").getAsBoolean()) {
                return status;
            }
            if (!(values[0] instanceof GeometryBundle bundle) || CurveGeometry.of(bundle) == null) {
                return failure("No retained curve geometry at " + source);
            }
            MeshTopology mesh = null;
            if (!file.isEmpty()) {
                mesh = MeshLoader.load(file);
            } else if (values[1] instanceof GeometryBundle target) {
                mesh = target.mesh();
            } else if (values[1] instanceof Path path) {
                mesh = MeshLoader.load(path.toString());
            }
            if (mesh == null || mesh.triangleCount() == 0) {
                return failure("Expected a mesh with faces at " + surface + file);
            }
            CurveGeometry curves = CurveGeometry.of(bundle);
            TriangleBvh tree = TriangleBvh.over(mesh, new int[mesh.triangleCount()]);
            int[] stack = new int[tree.nodeCount];
            JsonArray hits = new JsonArray();
            Vector3f start = new Vector3f();
            Vector3f delta = new Vector3f();
            int affected = 0;
            int tested = 0;
            int contacts = 0;
            for (int curve = 0; curve < curves.curveCount(); curve++) {
                int first = curves.firstPoint(curve);
                int size = curves.pointCount(curve);
                int before = contacts;
                for (int segment = skip; segment < (curves.closed[curve] ? size : size - 1); segment++) {
                    curves.positions.get(first + segment, start);
                    curves.positions.get(first + (segment + 1) % size, delta).sub(start);
                    if (delta.lengthSquared() == 0) {
                        continue;
                    }
                    tested++;
                    int triangle = tree.nearestHit(start, delta, Math.nextUp(1.0), stack);
                    if (triangle < 0) {
                        continue;
                    }
                    contacts++;
                    if (hits.size() < limit) {
                        JsonObject hit = new JsonObject();
                        hit.addProperty("curve", curve);
                        hit.addProperty("segment", segment);
                        hit.addProperty("face", tree.faceOfTriangle[triangle]);
                        hit.addProperty("t", tree.hitParameter);
                        start.fma((float) tree.hitParameter, delta);
                        hit.addProperty("x", start.x);
                        hit.addProperty("y", start.y);
                        hit.addProperty("z", start.z);
                        hits.add(hit);
                    }
                }
                if (contacts > before) {
                    affected++;
                }
            }
            JsonObject result = success();
            result.addProperty(CURVES, curves.curveCount());
            result.addProperty("testedSegments", tested);
            result.addProperty("affectedCurves", affected);
            result.addProperty("hitSegments", contacts);
            result.addProperty("truncated", contacts > hits.size());
            result.add("hits", hits);
            return result;
        } catch (Exception e) {
            return failure(e.toString());
        }
    }

    /** {@inheritDoc} */
    @Override
    public RouteDoc describe() {
        return RouteDoc.builder().commandName("curve-intersections")
                .description("Find curve centreline segments meeting a mesh in the same coordinates. "
                        + "Reports the first contact per segment, excluding its start. Does not test thickness or containment.")
                .param(CURVES, RouteParamType.STRING, true, "", "Curve node path with optional .port (default geometry).", "rooted")
                .param(SURFACE, RouteParamType.STRING, false, "", "Mesh node path with optional .port, exclusive with file.", "scalp")
                .param(FILE, RouteParamType.STRING, false, "", "Mesh file in graph coordinates, exclusive with surface.", "")
                .param(SKIP, RouteParamType.INT, false, "0", "Ignore this many initial segments per curve.", "1")
                .param(LIMIT, RouteParamType.INT, false, String.valueOf(NodeInspect.DEFAULT_LIMIT),
                        "Maximum hit records, 0 to " + MAX_HITS + ". Counts include every hit segment.", "10")
                .responseHint("{ok, curves, testedSegments, affectedCurves, hitSegments, truncated, hits:[{curve, segment, face, t, x, y, z}]} (zero-based indices)")
                .build();
    }
}
