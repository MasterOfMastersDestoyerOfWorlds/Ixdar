package ixdar.automation.endpoints.ui;

import static ixdar.automation.endpoints.ui.MultiviewScreenshot.CENTER;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.DSL;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.FIELD_OF_VIEW;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.GRID_COLUMNS;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.OUTLINE;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.OUTLINE_COLOUR_TOLERANCE;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.OUTLINE_MINIMUM_AREA;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.OUTLINE_SIMPLIFY_PIXELS;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.SVG;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.VIEW_AZIMUTH_ELEVATION_RADIANS;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.VIEW_COUNT;
import static ixdar.automation.endpoints.ui.MultiviewScreenshot.VIEW_LABELS;

import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.joml.Vector3f;

import ixdar.annotations.automation.ApiMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.automation.AutomationEndpoint;
import ixdar.automation.AutomationPortFile;
import ixdar.automation.endpoints.scene.SwitchModel;
import ixdar.geometry.mesh.data.sculpt.StrokeSketch;
import ixdar.graphics.image.PixelImage;
import ixdar.platform.Platforms;

@AutomationRouteAnnotation(path = "/ui/screenshot", method = ApiMethod.POST)
public class Screenshot extends AutomationEndpoint implements AutomationRoute {
    public static final String PATH = "path";
    public static final String INLINE = "inline";
    public static final String CROP = "crop";
    public static final String SCALE = "scale";
    public static final String DEFAULT_DIRECTORY = AutomationPortFile.TMP_DIRECTORY + "/screenshots";
    public static final int CROP_HEIGHT_INDEX = 3;
    public static final int CROP_FIELD_COUNT = 4;

    @Override
    public JsonObject endpointHandler(JsonObject body)
            throws Exception {
        String outputPath = body.has(PATH)
                ? body.get(PATH).getAsString()
                : "";
        boolean inline = body.has(INLINE) && body.get(INLINE).getAsBoolean();
        String crop = body.has(CROP) ? body.get(CROP).getAsString() : "";
        int scale = body.has(SCALE) ? Math.max(1, body.get(SCALE).getAsInt()) : 1;
        return runtime.runOnMainThread(() -> {
            PixelImage image = PixelImage.ofFramebuffer();
            int width = image.width;
            int height = image.height;
            PixelImage output = cropAndScale(image, crop, scale);
            Path out = outputFile(outputPath, "screenshot-");
            JsonObject result = new JsonObject();
            writeCapture(output, out, inline, result);
            result.addProperty("framebufferWidth", width);
            result.addProperty("framebufferHeight", height);
            result.addProperty(SCALE, scale);
            result.addProperty(CROP, crop == null ? "" : crop);
            result.addProperty("inlineBase64", inline);
            return result;
        });
    }

    /**
     * Resolve where a capture route writes its PNG, creating the parent directory. With no path the
     * file goes under the checkout's ignored {@link #DEFAULT_DIRECTORY}, so a capture never lands in a change.
     *
     * @param outputPath the requested path, absolute or relative to the checkout, or blank for the default
     * @param prefix file name prefix for a default path, followed by the current time in milliseconds
     * @return the file to write
     * @throws IOException if the output directory cannot be created
     */
    public static Path outputFile(String outputPath, String prefix) throws IOException {
        if (outputPath == null || outputPath.isBlank()) {
            return checkoutFile(DEFAULT_DIRECTORY + "/" + prefix + System.currentTimeMillis() + ".png");
        }
        return checkoutFile(outputPath);
    }

    /**
     * Resolve a path a route was asked to write against the checkout, creating its parent directory.
     *
     * @param path an absolute path, or one relative to the checkout root
     * @return the file to write
     * @throws IOException if the output directory cannot be created
     */
    public static Path checkoutFile(String path) throws IOException {
        Path out = Path.of(path);
        if (!out.isAbsolute()) {
            out = AutomationPortFile.checkoutRoot().resolve(path);
        }
        Path parent = out.getParent();
        if (parent != null) {
            Platforms.files().local().createDirectories(parent);
        }
        return out;
    }

    /**
     * Cut the requested region out of a capture and enlarge it nearest-neighbour, so a two-pixel
     * line stays crisp. The region is clamped to the image; a malformed one keeps the whole capture.
     *
     * @param image the full framebuffer capture
     * @param crop comma-separated {@code x,y,width,height}, or blank for the whole capture
     * @param scale integer enlargement factor, at least 1
     * @return the cropped and enlarged image, or {@code image} itself when neither applies
     */
    private PixelImage cropAndScale(PixelImage image, String crop, int scale) {
        PixelImage region = image;
        String[] fields = crop == null ? new String[0] : crop.trim().split("\\s*,\\s*");
        if (fields.length == CROP_FIELD_COUNT) {
            try {
                region = image.region(
                        Integer.parseInt(fields[0]),
                        Integer.parseInt(fields[1]),
                        Integer.parseInt(fields[2]),
                        Integer.parseInt(fields[CROP_HEIGHT_INDEX]));
            } catch (NumberFormatException notNumbers) {
                region = image;
            }
        }
        return region.scaled(scale);
    }

    @Override
    public RouteDoc describe() {
        return RouteDoc.builder()
                .commandName("screenshot")
                .description("Capture a PNG screenshot of the current framebuffer to a file.")
                .paramAliased(PATH, "out", RouteParamType.STRING, false, "",
                        "Output file path; empty writes under the checkout's tmp/screenshots/.", "/tmp/shot.png")
                .param(INLINE, RouteParamType.BOOL, false, "false",
                        "Also return the PNG as base64 in the response.", "true")
                .param(CROP, RouteParamType.STRING, false, "",
                        "Region to keep as x,y,width,height in pixels from the top-left; empty keeps all.",
                        "600,300,120,80")
                .param(SCALE, RouteParamType.INT, false, "1",
                        "Nearest-neighbour enlargement factor applied after cropping.", "4")
                .responseHint("{path, width, height, framebufferWidth, framebufferHeight, scale, crop, "
                        + "sha256, inlineBase64, base64?}")
                .build();
    }

    /**
     * Encode the captured cells and publish the contact sheet with optional tracing data.
     * @param request endpoint providing image encoding and hashing
     * @param body output options
     * @param out destination for the PNG sheet
     * @param captures view images
     * @param dims cell width and height
     * @param framing camera metadata
     * @param viewDist orbit distance
     * @param reloaded optional reload statistics
     * @return response describing the published files
     * @throws Exception on encoding or output failure
     */
    public static JsonObject writeMultiview(MultiviewScreenshot request, JsonObject body, Path out, PixelImage[] captures,
            int[] dims, JsonObject framing, float viewDist, JsonObject reloaded) throws Exception {
        boolean inline = body.has(INLINE) && body.get(INLINE).getAsBoolean();
        int cellW = dims[0];
        int cellH = dims[1];
        if (cellW == 0 || cellH == 0) {
            JsonObject err = new JsonObject();
            err.addProperty(ERROR, "Framebuffer dimensions are 0");
            return err;
        }
        PixelImage composite = new PixelImage(GRID_COLUMNS * cellW, 2 * cellH);
        int blankViews = 0;
        for (int i = 0; i < VIEW_COUNT; i++) {
            if (captures[i] == null) {
                blankViews++;
                continue;
            }
            composite.blit(captures[i], (i % GRID_COLUMNS) * cellW, (i / GRID_COLUMNS) * cellH);
            if (captures[i].isUniform()) {
                blankViews++;
            }
        }

        JsonObject result = framing;
        result.addProperty(OK, blankViews < VIEW_COUNT);
        request.writeCapture(composite, out, inline, result);
        result.addProperty("views", VIEW_COUNT);
        result.addProperty("blankViews", blankViews);
        result.addProperty("cellWidth", cellW);
        result.addProperty("cellHeight", cellH);
        JsonArray viewOrder = new JsonArray();
        for (String label : VIEW_LABELS) {
            viewOrder.add(label);
        }
        result.add("viewOrder", viewOrder);
        if (reloaded != null) {
            result.addProperty(DSL, body.get(DSL).getAsString().trim());
            result.add(SwitchModel.SECONDS, reloaded.get(SwitchModel.SECONDS));
        }
        if (body.has(OUTLINE) && body.get(OUTLINE).getAsBoolean()) {
            JsonArray outlines = new JsonArray();
            for (int view = 0; view < VIEW_COUNT; view++) {
                if (captures[view] == null) {
                    continue;
                }
                int left = (view % GRID_COLUMNS) * cellW;
                int top = (view / GRID_COLUMNS) * cellH;
                int[] box = { Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE };
                JsonArray polylines = new JsonArray();
                for (int[] outline : captures[view].outlines(captures[view].get(0, 0),
                        OUTLINE_COLOUR_TOLERANCE, OUTLINE_SIMPLIFY_PIXELS, OUTLINE_MINIMUM_AREA)) {
                    StringBuilder points = new StringBuilder();
                    for (int index = 0; index < outline.length; index += 2) {
                        int x = outline[index] + left;
                        int y = outline[index + 1] + top;
                        points.append(index == 0 ? "" : " ").append(x).append(',').append(y);
                        box[0] = Math.min(box[0], x);
                        box[1] = Math.min(box[1], y);
                        box[2] = Math.max(box[2], x);
                        box[3] = Math.max(box[3], y);
                    }
                    polylines.add(points.toString());
                }
                JsonObject cell = new JsonObject();
                cell.addProperty("cell", view);
                cell.addProperty("view", VIEW_LABELS[view]);
                if (!polylines.isEmpty()) {
                    JsonArray bounds = new JsonArray();
                    for (int value : box) {
                        bounds.add(value);
                    }
                    cell.add("box", bounds);
                }
                cell.add("polylines", polylines);
                outlines.add(cell);
            }
            result.add(OUTLINE, outlines);
        }
        String svgPath = body.has(SVG) ? body.get(SVG).getAsString() : "";
        if (!svgPath.isBlank()) {
            JsonArray center = framing.getAsJsonArray(CENTER);
            String template = StrokeSketch.svgRoot(GRID_COLUMNS * cellW, 2 * cellH, GRID_COLUMNS * cellW,
                    2 * cellH, new Vector3f(center.get(0).getAsFloat(), center.get(1).getAsFloat(),
                        center.get(2).getAsFloat()), viewDist, framing.get(FIELD_OF_VIEW).getAsFloat(),
                    framing.get(StrokeSketch.ORTHOGRAPHIC).getAsBoolean(), cellW, cellH, GRID_COLUMNS,
                    StrokeSketch.angleViews(VIEW_AZIMUTH_ELEVATION_RADIANS))
                    + String.format(Locale.ROOT,
                    "<!-- Drawn over %s. Add one <polyline points=\"x,y ...\"> or <polygon> per stroke, "
                            + "all points of a stroke inside one cell, with data-radius (falloff radius) and "
                            + "data-depth (signed displacement, + raises; not on silhouettes or smooth strokes), "
                            + "both in world units (one pixel at the centre spans %.5f), optional "
                            + "data-kind=\"silhouette|ridge|valley\", data-mirror=\"x\", data-op=\"smooth\", "
                            + "data-profile=\"bowl\" on a polygon; stroke-width is only drawn. Cells:%s%n-->%n</svg>%n",
                    out.getFileName().toString(), 2.0 * viewDist * Math.tan(Math.toRadians(framing.get(FIELD_OF_VIEW).getAsFloat()) / 2.0)
                            / cellH, StrokeSketch.cellLayout(VIEW_LABELS, GRID_COLUMNS, cellW, cellH));
            Path svgFile = Screenshot.checkoutFile(svgPath);
            Platforms.files().local().write(svgFile, template.getBytes(StandardCharsets.UTF_8));
            result.addProperty(SVG, svgFile.toAbsolutePath().toString());
        }
        if (blankViews == VIEW_COUNT) {
            result.addProperty(ERROR, "every view rendered blank; the scene drew nothing");
        }
        return result;
    }
}
