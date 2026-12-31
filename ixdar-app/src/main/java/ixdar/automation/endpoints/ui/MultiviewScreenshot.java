package ixdar.automation.endpoints.ui;


import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.joml.Vector3f;

import ixdar.annotations.automation.ApiMethod;
import ixdar.annotations.automation.AutomationRoute;
import ixdar.annotations.automation.AutomationRouteAnnotation;
import ixdar.annotations.automation.RouteDoc;
import ixdar.annotations.automation.RouteParamType;
import ixdar.automation.AutomationEndpoint;
import ixdar.automation.endpoints.scene.SwitchModel;
import ixdar.geometry.mesh.data.sculpt.StrokeSketch;
import ixdar.graphics.cameras.Camera3D;
import ixdar.graphics.image.PixelImage;
import ixdar.graphics.image.ReferenceOutlines;
import ixdar.graphics.render.model.SurfaceLook;
import ixdar.scenes.mesh.MeshNodeViewerScene;
import ixdar.scenes.model.ModelScene;

@AutomationRouteAnnotation(path = "ui/multiview", method = ApiMethod.POST)
public class MultiviewScreenshot extends AutomationEndpoint implements AutomationRoute {
    public static final String PATH = "path";
    public static final String INLINE = "inline";
    public static final String SVG = "svg";
    public static final String CENTER = "center";
    public static final String FIELD_OF_VIEW = "fov";
    public static final String DSL = "dsl";
    public static final String OUTLINE = "outline";
    public static final String CAMERA = "camera";
    public static final int OUTLINE_COLOUR_TOLERANCE = 24;
    public static final float OUTLINE_SIMPLIFY_PIXELS = 1.5f;
    public static final int OUTLINE_MINIMUM_AREA = 64;
    public static final int VIEW_COUNT = 8;
    public static final int GRID_COLUMNS = 4;
    public static final int SAVED_ORBIT_FIELDS = 5;
    public static final int VIEW_ROLL_INDEX = 4;
    public static final int VIEW_DIST_INDEX = 3;
    public static final float[][] VIEW_AZIMUTH_ELEVATION_RADIANS = ReferenceOutlines.VIEW_AZIMUTH_ELEVATION_RADIANS;
    public static final String[] VIEW_LABELS = ReferenceOutlines.VIEW_LABELS;

    /**
     * Capture 8 viewpoints framed on a selection into a 4x2 grid PNG, in {@code viewOrder}.
     * Each view sets the orbit, then reads the next frame in a second main-thread call: reading
     * in the same call re-enters {@code drawScene()} and hangs.
     */
    @Override
    public JsonObject endpointHandler(JsonObject body) throws Exception {
        String selection = Frame.selectionExpression(body);
        float padding = body.has(Frame.PADDING) ? body.get(Frame.PADDING).getAsFloat()
                : Camera3D.DEFAULT_FRAME_PADDING;
        String lookName = body.has(ShadingSet.SHADING) ? body.get(ShadingSet.SHADING).getAsString() : "";
        boolean headlight = body.has(ShadingSet.HEADLIGHT) && body.get(ShadingSet.HEADLIGHT).getAsBoolean();
        String dsl = body.has(DSL) ? body.get(DSL).getAsString().trim() : "";
        String cameraPath = body.has(CAMERA) ? body.get(CAMERA).getAsString().trim() : "";
        StrokeSketch cameraTemplate = cameraPath.isEmpty() ? null
                : StrokeSketch.read(existingFile("--camera", cameraPath).toString());
        JsonObject reloaded = null;
        if (!dsl.isEmpty()) {
            SwitchModel reload = new SwitchModel();
            reload.runtime = runtime;
            JsonObject request = new JsonObject();
            request.addProperty(SwitchModel.PATH, dsl);
            reloaded = reload.endpointHandler(request);
            if (!reloaded.get(OK).getAsBoolean()) {
                reloaded.addProperty(DSL, dsl);
                return reloaded;
            }
        }
        String[] savedLook = new String[1];
        boolean[] savedHeadlight = new boolean[1];
        boolean[] savedToolbar = new boolean[1];
        try {
            float[][] views = VIEW_AZIMUTH_ELEVATION_RADIANS;

            float[] saved = new float[SAVED_ORBIT_FIELDS]; // az, el, dist, viewDist, roll
            Vector3f savedTarget = new Vector3f();
            JsonObject framing = runtime.runOnMainThread(() -> {
                if (!(runtime.canvas instanceof MeshNodeViewerScene mvs)) {
                    return failure("MeshNodeViewerScene is not active");
                }
                SurfaceLook look;
                try {
                    look = mvs.looks.named(lookName.isBlank() ? ModelScene.DEFAULT_LOOK : lookName);
                } catch (IllegalArgumentException unknown) {
                    return failure(unknown.getMessage());
                }
                SelectionBounds selected = new SelectionBounds();
                if (selection == null || !selected.resolve(mvs, selection)) {
                    return failure(selection == null ? "a point needs a radius" : selected.error);
                }
                Camera3D orbit = mvs.camera;
                saved[0] = orbit.azimuth;
                saved[1] = orbit.elevation;
                saved[2] = orbit.distance;
                saved[VIEW_ROLL_INDEX] = orbit.roll;
                orbit.roll = 0f;
                savedTarget.set(orbit.orbitTarget);
                Vector3f center = new Vector3f();
                float radius = selected.sphere(center);
                if (cameraTemplate != null) {
                    double half = Math.toRadians(cameraTemplate.fieldOfViewDegrees) / 2.0;
                    center.set(cameraTemplate.center);
                    radius = (float) (cameraTemplate.distance * Math.sin(Math.min(half,
                            Math.atan(Math.tan(half) * orbit.aspectRatio()))) / (1.0 + padding));
                }
                saved[VIEW_DIST_INDEX] = orbit.frame(center, radius, padding,
                        mvs.camera.aspectRatio());
                JsonObject framed = new JsonObject();
                framed.addProperty(Frame.SELECTION, selected.name.isEmpty() ? selected.kind
                        : selected.kind + ":" + selected.name);
                framed.add(CENTER, runtime.vector3Array(center));
                framed.addProperty(Frame.RADIUS, radius);
                framed.addProperty(Frame.DISTANCE, saved[VIEW_DIST_INDEX]);
                framed.addProperty(ShadingSet.SHADING, look.id);
                framed.addProperty(FIELD_OF_VIEW, orbit.fov);
                framed.addProperty(StrokeSketch.ORTHOGRAPHIC, mvs.isOrthographic());
                savedLook[0] = mvs.looks.picked.id;
                savedHeadlight[0] = mvs.headlight;
                savedToolbar[0] = mvs.showToolbar;
                mvs.showToolbar = false;
                mvs.setLook(look.id, headlight);
                return framed;
            });
            if (framing.has(ERROR)) {
                return framing;
            }

            PixelImage[] captures = new PixelImage[VIEW_COUNT];
            int[] dims = new int[2];
            float viewDist = saved[VIEW_DIST_INDEX];

            for (int i = 0; i < VIEW_COUNT; i++) {
                final float az = views[i][0];
                final float el = views[i][1];
                final float dist = viewDist;

                runtime.runOnMainThread(() -> {
                    if (runtime.canvas instanceof MeshNodeViewerScene mvs) {
                        mvs.camera.setOrbit(az, el, dist);
                    }
                    return new JsonObject();
                });

                final int viewIndex = i;
                runtime.runOnMainThread(() -> {
                    PixelImage img = PixelImage.ofFramebuffer();
                    dims[0] = img.width;
                    dims[1] = img.height;
                    captures[viewIndex] = img;
                    return new JsonObject();
                });
            }

            runtime.runOnMainThread(() -> {
                if (runtime.canvas instanceof MeshNodeViewerScene mvs) {
                    mvs.camera.moveTarget(savedTarget);
                    mvs.camera.roll = saved[VIEW_ROLL_INDEX];
                    mvs.camera.setOrbit(saved[0], saved[1], saved[2]);
                }
                return new JsonObject();
            });

            String output = body.has(PATH) ? body.get(PATH).getAsString() : "";
            return Screenshot.writeMultiview(this, body, Screenshot.outputFile(output, "multiview-"),
                    captures, dims, framing, viewDist, reloaded);

        } catch (Exception e) {
            return failure(e.getMessage());
        } finally {
            runtime.runOnMainThread(() -> {
                if (savedLook[0] != null && runtime.canvas instanceof MeshNodeViewerScene mvs) {
                    mvs.setLook(savedLook[0], savedHeadlight[0]);
                    mvs.showToolbar = savedToolbar[0];
                }
                return new JsonObject();
            });
        }
    }

    @Override
    public RouteDoc describe() {
        return Frame.selectionParams(RouteDoc.builder()
                .commandName("multiview")
                .description("Capture 8 orbit viewpoints, each framed on a selection (the whole "
                        + "mesh by default), and composite them into a 4x2 grid PNG.")
                .paramAliased(PATH, "out", RouteParamType.STRING, false, "",
                        "Output file path; empty writes under the checkout's tmp/screenshots/.", "/tmp/multiview.png")
                .param(INLINE, RouteParamType.BOOL, false, "false",
                        "Also return the composite PNG as base64 in the response.", "true")
                .param(ShadingSet.SHADING, RouteParamType.STRING, false, "default",
                        "Surface look for the capture only, any the scene registered (default, "
                                + "clay, curvature; the ring scene adds regions and parts); the "
                                + "scene's own look is restored after.", "curvature")
                .param(ShadingSet.HEADLIGHT, RouteParamType.BOOL, false, String.valueOf(false),
                        "Clay and curvature key light from each view's camera.", String.valueOf(true))
                .param(SVG, RouteParamType.STRING, false, "",
                        "Also write a blank SVG drawing template here, its root recording this "
                                + "capture's camera, for a stroke_sculpt pass to be drawn on.",
                        "src/main/resources/dsl/skull/pass1.svg")
                .param(CAMERA, RouteParamType.STRING, false, "",
                        "Capture through the camera an SVG template records (multiview --svg, fit_references, a "
                                + "pass's SVG): its centre, framed at its distance, instead of the selection.",
                        "dsl/skull3/outlines.svg")
                .param(OUTLINE, RouteParamType.BOOL, false, String.valueOf(false),
                        "Also return each cell's silhouette of the mesh as closed polylines in the "
                                + "--svg template's coordinates, with each cell's bounding box.",
                        String.valueOf(true))
                .param(DSL, RouteParamType.STRING, false, "",
                        "Reload this .dsl file, as model --path does, before capturing; when it fails "
                                + "to load, nothing is captured and the load's error is returned.",
                        "ixdar-app/src/main/resources/dsl/stroke_sculpt_head.dsl"))
                .responseHint("{ok, selection, center, radius, distance, fov, orthographic, shading, path, "
                        + "width, height, views, blankViews, cellWidth, cellHeight, viewOrder, sha256, svg?, "
                        + "dsl?, seconds?, outline?: [{cell, view, box, polylines}], error?, base64?}")
                .waitSeconds(SwitchModel.WAIT_SECONDS)
                .build();
    }
}
