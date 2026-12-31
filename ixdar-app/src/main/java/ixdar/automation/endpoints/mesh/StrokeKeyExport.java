package ixdar.automation.endpoints.mesh;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Vector3f;

import ixdar.automation.AutomationEndpoint;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.SurfaceAnchors;
import ixdar.geometry.mesh.data.paths.query.NearestVertex;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.sculpt.AnchoredStroke;
import ixdar.geometry.mesh.data.sculpt.GoalProjection;
import ixdar.geometry.mesh.data.sculpt.SculptSync;
import ixdar.geometry.mesh.data.sculpt.StrokeKey;
import ixdar.geometry.mesh.data.sculpt.StrokeSculpt;
import ixdar.geometry.mesh.data.sculpt.StrokeSidecar;
import ixdar.geometry.mesh.data.sculpt.StrokeSketch;
import ixdar.platform.Platforms;

/** Emit synced stroke layers, measurement maps and reference overlays for a computed key. */
public final class StrokeKeyExport {
    public static final float NEAR_OFFSET = 0.01f;

    public static final float FAR_OFFSET = 0.03f;

    public static final float DOT_EDGE_FRACTION = 0.3f;

    public static final int REFERENCE_PIXELS = 1280;

    private StrokeKeyExport() {
    }

    /**
     * Write the layers and report the scores and file names from this reconstruction.
     *
     * @param out output folder
     * @param key computed strokes
     * @param base source geometry
     * @param template view layout
     * @param baseDsl model import statement
     * @param symmetry symmetry axis used by the solver
     * @param body map and reference options
     * @param result receives scores and layer statistics
     * @return generated paths, in export order
     * @throws IOException if an input or output file cannot be accessed
     */
    public static JsonArray write(Path out, StrokeKey key, GeometryBundle base, StrokeSketch template,
            String baseDsl, String symmetry, JsonObject body, JsonObject result) throws IOException {
        MeshTopology baseMesh = base.mesh();
        JsonArray files = new JsonArray();
        JsonArray rows = new JsonArray();
        for (int index = 0; index < key.counts.length; index++) {
            StrokeSidecar strokes = key.keyByCount.get(index);
            GeometryBundle sculpted = index == key.counts.length - 1 ? key.lastSculpt
                    : key.sculpt(strokes, base, template);
            String name = String.format(Locale.ROOT, "key_%03d", key.counts[index]);
            Path svg = out.resolve(name + StrokeKeyRoute.SVG_SUFFIX);
            strokes.written = new SculptSync(template, baseMesh, ((StrokeSculpt) sculpted.slots().get(
                    StrokeSculpt.SCULPT_SLOT)).refined, sculpted.mesh()).draw(strokes);
            Platforms.files().local().write(svg, strokes.written.getBytes(StandardCharsets.UTF_8));
            Platforms.files().local().write(out.resolve(Path.of(StrokeSidecar.sidecarPath(svg.toString())).getFileName()),
                    strokes.toText().getBytes(StandardCharsets.UTF_8));
            Path dsl = out.resolve(name + ".dsl");
            Platforms.files().local().write(dsl, (baseDsl + "sculpt = stroke_sculpt(geometry=base.mesh, svg=\"" + svg.getFileName()
                    + "\", symmetry=\"" + symmetry + "\")\n").getBytes(StandardCharsets.UTF_8));
            files.add(dsl.toString());
            JsonObject row = new JsonObject();
            row.addProperty("strokes", strokes.strokes.size());
            row.addProperty("chamfer", key.chamferByCount[index]);
            row.addProperty("hausdorff", key.hausdorffByCount[index]);
            row.addProperty("residual", key.residualByCount[index]);
            row.addProperty("sculpt_vertices", sculpted.mesh().vertexCount());
            row.addProperty("dsl", dsl.toString());
            JsonObject layers = new JsonObject();
            for (AnchoredStroke stroke : strokes.strokes) {
                layers.addProperty(stroke.layer, layers.has(stroke.layer) ? layers.get(stroke.layer).getAsInt() + 1 : 1);
            }
            row.add("layers", layers);
            rows.add(row);
        }
        result.add(StrokeKeyRoute.COUNTS, rows);
        StrokeSketch offered = key.candidateStrokes.sketch(template, baseMesh);
        List<String> grouped = new ArrayList<>();
        for (String layer : StrokeKey.LAYER_ORDER) {
            grouped.add("<g id=\"" + layer + "\">");
            for (int index = 0; index < offered.shapes.size(); index++) {
                grouped.add(key.candidateStrokes.strokes.get(index).layer.equals(layer) ? offered.shapes.get(index)
                        : "");
            }
            grouped.add("</g>");
        }
        offered.shapes = grouped;
        Path candidates = out.resolve("candidates.svg");
        Platforms.files().local().write(candidates, offered.toSvg().getBytes(StandardCharsets.UTF_8));
        files.add(candidates.toString());
        result.addProperty("candidates", key.candidateStrokes.strokes.size());
        float diagonal = baseMesh.boundsDiagonal();
        String[] binNames = { "sink_far", "within_near", "sink_near", "raise_far", "raise_near" };
        int[] binByVertex = new int[baseMesh.vertexCount()];
        int[] reachByVertex = new int[baseMesh.vertexCount()];
        for (int activeVertex = 0; activeVertex < binByVertex.length; activeVertex++) {
            float relative = key.projection.offset[activeVertex] / diagonal;
            binByVertex[activeVertex] = relative <= -FAR_OFFSET ? 0 : relative <= -NEAR_OFFSET ? 2
                    : relative < NEAR_OFFSET ? 1 : relative < FAR_OFFSET ? 4 : 3;
            reachByVertex[activeVertex] = key.projection.reachable[activeVertex] ? -1 : 0;
        }
        if (body.has(StrokeKeyRoute.MAPS) && body.get(StrokeKeyRoute.MAPS).getAsBoolean()) {
            String[] names = { "offset_map.svg", "unreachable_map.svg" };
            NearestVertex anchors = NearestVertex.over(baseMesh);
            double meanEdge = 0.0;
            for (int activeEdge = 0; activeEdge < baseMesh.edgeCount(); activeEdge++) {
                meanEdge += baseMesh.edgeLength(baseMesh.edgeIdAt(activeEdge)) / baseMesh.edgeCount();
            }
            for (int layer = 0; layer < names.length; layer++) {
                int[] bins = layer == 0 ? binByVertex : reachByVertex;
                String[] labels = layer == 0 ? binNames : new String[] { "unreachable" };
                StrokeSidecar map = new StrokeSidecar();
                Vector3f position = new Vector3f();
                for (int bin = 0; bin < labels.length; bin++) {
                    for (int activeVertex = 0; activeVertex < bins.length; activeVertex++) {
                        if (bins[activeVertex] != bin) {
                            continue;
                        }
                        int vertexId = baseMesh.vertexIdAt(activeVertex);
                        baseMesh.vertexPosition(vertexId, position);
                        Vector3f step = baseMesh.tangentFrame(vertexId).getColumn(0, new Vector3f())
                                .mul((float) meanEdge * DOT_EDGE_FRACTION).add(position);
                        AnchoredStroke dot = new AnchoredStroke();
                        dot.id = labels[bin] + StrokeSidecar.LAYER_ID_SEPARATOR + activeVertex;
                        dot.layer = labels[bin];
                        dot.attributes = String.format(Locale.ROOT, "data-kind=\"ridge\" data-depth=\"0\" data-radius=\"%.5f\" "
                                + "fill=\"none\"", meanEdge * DOT_EDGE_FRACTION);
                        dot.anchors = new SurfaceAnchors(2);
                        dot.anchors.anchor(baseMesh, anchors, position, 0);
                        dot.anchors.anchor(baseMesh, anchors, step, 1);
                        map.strokes.add(dot);
                    }
                }
                Path file = out.resolve(names[layer]);
                String drawing = new SculptSync(template, baseMesh, baseMesh, baseMesh).draw(map);
                Platforms.files().local().write(file, drawing.getBytes(StandardCharsets.UTF_8));
                files.add(file.toString());
            }
        }
        StrokeSidecar largest = key.keyByCount.get(key.counts.length - 1);
        if (body.has(StrokeKeyRoute.MANIFEST) && !body.get(StrokeKeyRoute.MANIFEST).getAsString().isBlank()) {
            JsonObject manifest = JsonParser.parseString(new String(Platforms.files().readAllBytes(AutomationEndpoint.existingFile("--manifest",
                    body.get(StrokeKeyRoute.MANIFEST).getAsString())), StandardCharsets.UTF_8)).getAsJsonObject();
            StrokeSketch pictures = new StrokeSketch();
            JsonArray shots = manifest.getAsJsonArray("shots");
            JsonArray center = manifest.getAsJsonArray("center");
            pictures.cellWidth = REFERENCE_PIXELS;
            pictures.cellHeight = REFERENCE_PIXELS;
            pictures.columns = shots.size();
            pictures.viewCameras = new float[shots.size()][];
            for (int axis = 0; axis < 3; axis++) {
                pictures.center.setComponent(axis, center.get(axis).getAsFloat());
            }
            for (int shot = 0; shot < shots.size(); shot++) {
                JsonObject camera = shots.get(shot).getAsJsonObject();
                pictures.viewCameras[shot] = new float[] { (float) Math.toRadians(camera.get("azimuth_deg")
                        .getAsDouble()), (float) Math.toRadians(camera.get("elevation_deg").getAsDouble()),
                    camera.get("distance").getAsFloat(), (float) Math.toRadians(camera.get("roll_deg")
                            .getAsDouble()), camera.get("fov_deg").getAsFloat(), pictures.center.x,
                    pictures.center.y, pictures.center.z };
            }
            pictures.distance = pictures.viewCameras[0][StrokeSketch.VIEW_DISTANCE];
            pictures.fieldOfViewDegrees = pictures.viewCameras[0][StrokeSketch.VIEW_FIELD_OF_VIEW];
            pictures.text = pictures.toSvg();
            GeometryBundle sculpted = key.lastSculpt;
            StrokeSidecar moved = StrokeSidecar.parse(largest.toText());
            Path overReferences = out.resolve(String.format(Locale.ROOT, "key_%03d_references.svg",
                    key.counts[key.counts.length - 1]));
            Vector3f frameCenter = new Vector3f(pictures.center);
            float frameRadius = manifest.get("radius").getAsFloat();
            Platforms.files().local().write(overReferences, new SculptSync(pictures, GoalProjection.moved(baseMesh, baseMesh,
                    frameCenter, frameRadius), GoalProjection.moved(((StrokeSculpt) sculpted.slots().get(
                            StrokeSculpt.SCULPT_SLOT)).refined, baseMesh, frameCenter, frameRadius),
                    GoalProjection.moved(sculpted.mesh(), baseMesh, frameCenter, frameRadius)).draw(moved)
                    .getBytes(StandardCharsets.UTF_8));
            files.add(overReferences.toString());
        }
        return files;
    }
}
