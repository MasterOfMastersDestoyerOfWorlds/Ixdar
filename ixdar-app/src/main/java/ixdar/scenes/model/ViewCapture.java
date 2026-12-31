package ixdar.scenes.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.GltfJson;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.graphics.cameras.Camera3D;
import ixdar.graphics.image.PixelImage;
import ixdar.graphics.image.PngWriter;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.models.ModelChoice;
import ixdar.nodegraph.nodes.data.TagGeometryNode;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.platform.Platforms;
import ixdar.platform.json.JsonValue;

/**
 * One captured frame. The scene can store it with its own evidence, otherwise the standard
 * screenshot includes the camera and parts on screen in its text and a JSON sidecar.
 */
public final class ViewCapture {

    public static final String VIEW_TEXT_KEY = "ixdar.view";

    public static final String COMMENT_TEXT_KEY = "Comment";

    public static final String SIDECAR_EXTENSION = ".json";

    public static final String PNG_EXTENSION = ".png";

    public static final String FOLDER = "tmp/screenshots";

    public static final String PIXELS = "pixels";

    public static final String SHARE = "share";

    public static final String CAMERA = "camera";

    public static final String ORBIT_TARGET = "orbitTarget";

    public static final String AZIMUTH = "azimuth";

    public static final String ELEVATION = "elevation";

    public static final String DISTANCE = "distance";

    public static final String FIELD_OF_VIEW = "fov";

    public static final String ROLL = "roll";

    public static final String ORTHOGRAPHIC = "orthographic";

    public static final String STATEMENT = "statement";

    public static final String LABEL = "label";

    public static final String UNATTRIBUTED = "(no statement or label)";

    public static final String AT = "at";

    public static final String COMMENT = "comment";

    public static final String DEF_PREFIX = "def ";

    public static final String COMMENT_MARK = "#";

    public static final double PERCENT_TENTHS = 1000.0;

    public static final double PERCENT = 100.0;

    public static final String FIRST_CLAUSE_END = "\\. |: |; | \\(";

    public static final float SHARE_RESOLUTION = 1e5f;

    public static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    /** The scene the view is of. */
    public final ModelScene scene;
    public int width;
    public int height;
    public PixelImage image;
    public String result;

    /** Active face of {@link #pickedMesh} under every pixel, rows from the bottom; empty when none. */
    public int[] faceIndexByPixel;

    /** The surface the face-id pass drew, whose faces {@link #faceIndexByPixel} indexes. */
    public MeshTopology pickedMesh;

    /**
     * Queue the crop without touching the framebuffer on the input thread.
     *
     * @param scene the scene whose current view is saved
     * @param requestedWidth width from the left edge, zero for full width
     * @param requestedHeight height from the top edge, zero for full height
     */
    public ViewCapture(ModelScene scene, int requestedWidth, int requestedHeight) {
        this.scene = scene;
        width = requestedWidth;
        height = requestedHeight;
    }

    /** Resolve the crop and run the face-id pass on the cleared frame before the scene draws. */
    public void begin() {
        int frameWidth = Platforms.get().getFrameBufferWidth();
        int frameHeight = Platforms.get().getFrameBufferHeight();
        width = width > 0 ? Math.min(frameWidth, width) : frameWidth;
        height = height > 0 ? Math.min(frameHeight, height) : frameHeight;
        HalfEdgeMeshRuntime runtime = scene.surfaceRuntime();
        MeshTopology surface = scene.halfEdgeSurface();
        if (runtime == null || surface == null || surface.faceCount() == 0) {
            faceIndexByPixel = new int[0];
            pickedMesh = null;
            return;
        }
        if (runtime.pickMesh != surface || !runtime.facePickReady()) {
            runtime.uploadFacePickBuffer(surface, new boolean[0]);
        }
        pickedMesh = runtime.pickMesh;
        scene.camera.resetView();
        int[] faces = runtime.faceIndexImage(scene.camera);
        if (faces.length == 0 || width == frameWidth && height == frameHeight) {
            faceIndexByPixel = faces;
        } else {
            faceIndexByPixel = new int[width * height];
            for (int row = 0; row < height; row++) {
                System.arraycopy(faces, (frameHeight - height + row) * frameWidth, faceIndexByPixel, row * width, width);
            }
        }
    }

    /**
     * Read the drawn frame and save it: the PNG with the view in its text, the sidecar beside it,
     * and the picture on the clipboard. Call it once the frame is fully drawn.
     *
     * @return the line reporting the PNG's path and whether the clipboard took it
     * @throws IOException when the PNG or the sidecar cannot be written
     */
    public String finish() throws IOException {
        image = PixelImage.ofFramebuffer(width, height);
        scene.saveView(this);
        if (result != null) {
            return result;
        }
        Path folder = MeshLoader.checkoutRoot().resolve(FOLDER);
        Platforms.files().local().createDirectories(folder);
        String name = "view-" + LocalDateTime.now().format(STAMP);
        Path png = folder.resolve(name + PNG_EXTENSION);
        Path sidecar = folder.resolve(name + SIDECAR_EXTENSION);
        ModelChoice current = scene.currentModel();
        String model = current != null && current.path != null ? current.path
                : scene.offPath == null ? "" : scene.offPath;
        boolean orthographic = scene.surfaceRuntime() != null && scene.surfaceRuntime().isOrthographic();

        GeometryBundle bundle = scene.shownBundle();
        List<GraphNodeContext> statements = scene.graph == null ? List.of() : scene.graph.topLevelStatements();
        int[] objectOfFace = bundle == null || bundle.mesh() != pickedMesh ? new int[0]
                : objectByActiveFace(bundle, statements);
        Path modelFile = model.isEmpty() ? null : Path.of(model);
        List<String> lines = modelFile != null && model.endsWith(".dsl") && Platforms.files().isRegularFile(modelFile)
                ? Platforms.files().local().readAllLines(modelFile) : List.of();
        List<String> objects = new ArrayList<>();
        Map<String, String> phraseOf = new HashMap<>();
        for (GraphNodeContext statement : statements) {
            GraphNodeContext base = statement.chainBase();
            int defIndex = -1;
            for (int index = 0; index < lines.size() && defIndex < 0; index++) {
                defIndex = lines.get(index).startsWith(DEF_PREFIX + base.type + "(") ? index : -1;
            }
            int[] commentedLines = { statement.sourceLine - 1, defIndex };
            String[] comments = new String[commentedLines.length];
            for (int which = 0; which < commentedLines.length; which++) {
                List<String> above = new ArrayList<>();
                for (int index = commentedLines[which] - 1; commentedLines[which] > 0 && index >= 0
                        && index < lines.size() && lines.get(index).strip().startsWith(COMMENT_MARK); index--) {
                    above.add(0, lines.get(index).strip().substring(COMMENT_MARK.length()).strip());
                }
                comments[which] = String.join(" ", above);
            }
            String objectName = statement.nodeAssignmentId();
            String source = statement.sourceLine > 0 && statement.sourceLine <= lines.size()
                    ? lines.get(statement.sourceLine - 1).strip() : objectName + " = " + statement.type + "(...)";
            String described = comments[1].isEmpty() ? comments[0] : comments[1];
            described = described.split(FIRST_CLAUSE_END, 2)[0];
            phraseOf.put(objectName, objectName + " (" + (base != statement ? statement.type + " of " + base.nodeAssignmentId()
                    + ", " : "") + base.type + (described.isEmpty() ? "" : ": " + described) + ")");
            List<List<String>> statementAndBase = List.of(
                    new ArrayList<>(List.of(STATEMENT, GltfJson.text(objectName),
                            AT, GltfJson.text(model + ":" + statement.sourceLine),
                            "source", GltfJson.text(source))),
                    new ArrayList<>(List.of(
                            STATEMENT, GltfJson.text(base == statement ? "(this statement)" : base.nodeAssignmentId()),
                            defIndex < 0 ? "node" : "def", GltfJson.text(base.type),
                            AT, GltfJson.text(model + ":" + (defIndex < 0 ? base.sourceLine : defIndex + 1)))));
            for (int which = 0; which < statementAndBase.size(); which++) {
                if (!comments[which].isEmpty()) {
                    statementAndBase.get(which).addAll(List.of(COMMENT, GltfJson.text(comments[which])));
                }
            }
            if (base != statement || defIndex >= 0) {
                statementAndBase.get(0).addAll(List.of("buildsFrom",
                        GltfJson.inOrder(statementAndBase.get(1).toArray(new String[0]))));
            }
            objects.add(GltfJson.inOrder(statementAndBase.get(0).toArray(new String[0])));
        }
        List<String> labelNames = new ArrayList<>();
        int[] labelOfFace = pickedMesh == null ? null : scene.partLabelsOfFaces(labelNames);
        List<String> labelParts = new ArrayList<>();
        for (String label : labelNames) {
            labelParts.add(GltfJson.object(LABEL, GltfJson.text(label)));
        }
        String statementSummary = partSummary(STATEMENT, objects, objectOfFace, faceIndexByPixel);
        String labelSummary = labelOfFace == null ? "[]"
                : partSummary(LABEL, labelParts, labelOfFace, faceIndexByPixel);
        List<String> readable = new ArrayList<>();
        String[] keys = { STATEMENT, LABEL };
        String[] summaries = { statementSummary, labelSummary };
        for (int kind = 0; kind < keys.length; kind++) {
            int tooSmallToPrint = 0;
            for (JsonValue part : Platforms.get().parseJson(summaries[kind]).items) {
                String partName = part.getString(keys[kind], "");
                long tenths = Math.round(part.getDouble(SHARE, 0) * PERCENT_TENTHS);
                if (tenths == 0) {
                    tooSmallToPrint++;
                    continue;
                }
                readable.add(tenths / (PERCENT_TENTHS / PERCENT) + "% "
                        + (kind == 0 ? phraseOf.getOrDefault(partName, partName) : "label " + partName));
            }
            if (tooSmallToPrint > 0) {
                readable.add(tooSmallToPrint + (kind == 0 ? " more objects" : " more labels") + " under 0.05%");
            }
        }
        String camera = cameraJson(scene.camera, orthographic);
        String view = GltfJson.indented(GltfJson.inOrder(
                "summary", GltfJson.text("Share of the frame by top-level DSL object, then by mesh label: "
                        + String.join("; ", readable)),
                "statements", statementSummary,
                "labels", labelSummary,
                "model", GltfJson.text(model),
                "scene", GltfJson.text(scene.sceneId),
                "sceneClass", GltfJson.text(scene.getClass().getName()),
                "png", GltfJson.text(png.toString()),
                "time", GltfJson.text(LocalDateTime.now().toString()),
                CAMERA, camera,
                "viewport", GltfJson.object("width", GltfJson.number(image.width),
                        "height", GltfJson.number(image.height)),
                "recreate", GltfJson.text("ixdar-cli run-scene --scene " + scene.sceneId + " --mesh \""
                        + model + "\" --keep-alive; ixdar-cli orbit-set --view \"" + sidecar + "\"")));
        saveImage(png, Map.of(VIEW_TEXT_KEY, view,
                COMMENT_TEXT_KEY, scene.sceneId + " " + model + " " + camera));
        Platforms.files().local().write(sidecar, view.getBytes(StandardCharsets.UTF_8));
        return result;
    }

    /**
     * Write the frame once and pass those same bytes to the clipboard.
     * @param png destination file
     * @param text optional PNG text fields
     * @throws IOException if the image cannot be written
     */
    public void saveImage(Path png, Map<String, String> text) throws IOException {
        byte[] encoded = PngWriter.toBytes(image, text);
        Platforms.files().local().write(png, encoded);
        String refusal = Platforms.get().copyImageToClipboard(image, encoded);
        result = "saved the view to " + png + (refusal.isEmpty() ? ", on the clipboard"
                : "; not on the clipboard: " + refusal);
    }

    /**
     * The parts a frame shows, most pixels first, each with its pixel count and share of the
     * frame; covered pixels no part claims come last as {@link #UNATTRIBUTED}, unseen parts not at all.
     *
     * @param partKey          the key that names a part ({@link #STATEMENT} or {@link #LABEL}),
     *                         under which the unclaimed row is written
     * @param parts            each part as a non-empty JSON object
     * @param partOfFace       part index per active face, -1 for none
     * @param faceIndexByPixel active face per pixel, -1 where no face shows
     * @return a JSON array of the parts' objects with {@link #PIXELS} and {@link #SHARE} added
     */
    public static String partSummary(String partKey, List<String> parts, int[] partOfFace,
            int[] faceIndexByPixel) {
        long[] pixelsOfPart = new long[parts.size() + 1];
        for (int faceIndex : faceIndexByPixel) {
            if (faceIndex >= 0) {
                int part = faceIndex < partOfFace.length ? partOfFace[faceIndex] : -1;
                pixelsOfPart[part >= 0 && part < parts.size() ? part : parts.size()]++;
            }
        }
        List<Integer> shown = new ArrayList<>();
        for (int part = 0; part <= parts.size(); part++) {
            if (pixelsOfPart[part] > 0) {
                shown.add(part);
            }
        }
        shown.sort((first, second) -> first == parts.size() ? 1 : second == parts.size() ? -1
                : Long.compare(pixelsOfPart[second], pixelsOfPart[first]));
        List<String> items = new ArrayList<>();
        for (int part : shown) {
            String object = part == parts.size() ? GltfJson.object(partKey, GltfJson.text(UNATTRIBUTED))
                    : parts.get(part);
            float share = Math.round(SHARE_RESOLUTION * pixelsOfPart[part]
                    / (float) Math.max(1, faceIndexByPixel.length)) / SHARE_RESOLUTION;
            items.add(object.substring(0, object.length() - 1) + "," + GltfJson.text(PIXELS) + ":"
                    + pixelsOfPart[part] + "," + GltfJson.text(SHARE) + ":" + share + "}");
        }
        return GltfJson.array(items);
    }

    /**
     * The top-level statement each face belongs to, read from the DSL-name tags the run put on the
     * file's objects; a face takes the object of its first tagged corner.
     *
     * @param bundle     the shown bundle, its tags indexed by vertex id
     * @param statements the top-level statements of the file, in order
     * @return index into {@code statements} per active face of the bundle's mesh, -1 where none
     */
    public static int[] objectByActiveFace(GeometryBundle bundle, List<GraphNodeContext> statements) {
        MeshTopology mesh = bundle.mesh();
        Map<String, boolean[]> tags = TagGeometryNode.getTags(bundle);
        int[] objectOfVertex = new int[mesh.vertexIdBound()];
        Arrays.fill(objectOfVertex, -1);
        for (int statement = 0; tags != null && statement < statements.size(); statement++) {
            boolean[] mask = tags.get(statements.get(statement).nodeAssignmentId());
            for (int vertexId = 0; mask != null && vertexId < Math.min(mask.length, objectOfVertex.length);
                    vertexId++) {
                objectOfVertex[vertexId] = mask[vertexId] && objectOfVertex[vertexId] < 0 ? statement
                        : objectOfVertex[vertexId];
            }
        }
        int[] objectOfFace = new int[mesh.faceCount()];
        for (int activeFace = 0; activeFace < objectOfFace.length; activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            objectOfFace[activeFace] = -1;
            for (int corner = 0; corner < mesh.faceVertexCount(faceId) && objectOfFace[activeFace] < 0; corner++) {
                objectOfFace[activeFace] = objectOfVertex[mesh.faceVertexAt(faceId, corner)];
            }
        }
        return objectOfFace;
    }

    /**
     * The camera as the sidecar keeps it: pose, orbit and lens, enough for {@link #applyView}.
     *
     * @param camera       the scene's camera
     * @param orthographic whether the surface is drawn orthographically
     * @return the camera's JSON object
     */
    public static String cameraJson(Camera3D camera, boolean orthographic) {
        Vector3f[] vectors = { camera.position, camera.target, camera.up, camera.orbitTarget };
        String[] rendered = new String[vectors.length];
        for (int slot = 0; slot < vectors.length; slot++) {
            rendered[slot] = GltfJson.floats(vectors[slot].x, vectors[slot].y, vectors[slot].z);
        }
        return GltfJson.object(
                "position", rendered[0],
                "target", rendered[1],
                "up", rendered[2],
                ORBIT_TARGET, rendered[rendered.length - 1],
                AZIMUTH, GltfJson.decimal(camera.azimuth),
                ELEVATION, GltfJson.decimal(camera.elevation),
                DISTANCE, GltfJson.decimal(camera.distance),
                ROLL, GltfJson.decimal(camera.roll),
                FIELD_OF_VIEW, GltfJson.decimal((float) camera.fov),
                ORTHOGRAPHIC, String.valueOf(orthographic),
                "orthographicHalfHeight", GltfJson.decimal(camera.position.distance(camera.target)
                        * (float) Math.tan(Math.toRadians(camera.fov / 2.0))));
    }

    /**
     * Put a scene's camera where a saved view had it: orbit centre, angles, distance (the zoom
     * bounds widened to reach it), roll, field of view and projection.
     *
     * @param view  a sidecar's JSON, or a PNG's {@link #VIEW_TEXT_KEY} text, parsed
     * @param scene the scene whose camera moves
     * @throws IllegalArgumentException when the view holds no camera
     */
    public static void applyView(JsonValue view, ModelScene scene) {
        JsonValue saved = view.get(CAMERA);
        if (saved == null || !saved.isObject()) {
            throw new IllegalArgumentException("the view holds no camera");
        }
        Camera3D camera = scene.camera;
        JsonValue target = saved.get(ORBIT_TARGET);
        if (target != null && target.size() == PackedPoints.XYZ) {
            camera.setTarget(new Vector3f((float) target.item(0).numberValue,
                    (float) target.item(1).numberValue, (float) target.item(2).numberValue));
        }
        float distance = (float) saved.getDouble(DISTANCE, camera.distance);
        camera.minDistance = Math.min(camera.minDistance, distance);
        camera.maxDistance = Math.max(camera.maxDistance, distance);
        camera.fov = saved.getDouble(FIELD_OF_VIEW, camera.fov);
        camera.roll = (float) saved.getDouble(ROLL, camera.roll);
        camera.setOrbit((float) saved.getDouble(AZIMUTH, camera.azimuth),
                (float) saved.getDouble(ELEVATION, camera.elevation), distance);
        if (scene.surfaceRuntime() != null) {
            scene.surfaceRuntime().setOrthographic(saved.getBoolean(ORTHOGRAPHIC, false));
        }
    }

    /**
     * The saved view a file holds: a sidecar's JSON, or a PNG's {@link #VIEW_TEXT_KEY} text.
     *
     * @param file the sidecar or the PNG
     * @return the parsed view
     * @throws IOException when the file cannot be read
     * @throws IllegalArgumentException when a PNG carries no view
     */
    public static JsonValue readView(Path file) throws IOException {
        byte[] bytes = Platforms.files().readAllBytes(file);
        String text = file.getFileName().toString().toLowerCase().endsWith(PNG_EXTENSION)
                ? PngWriter.readText(bytes).get(VIEW_TEXT_KEY)
                : new String(bytes, StandardCharsets.UTF_8);
        if (text == null) {
            throw new IllegalArgumentException(file + " carries no " + VIEW_TEXT_KEY + " text");
        }
        return Platforms.get().parseJson(text);
    }
}
