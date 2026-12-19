package ixdar.scenes.ring;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import ixdar.annotations.command.Subsystem;
import ixdar.annotations.scene.SceneAnnotation;
import ixdar.geometry.mesh.data.paths.query.SurfaceCreases;
import ixdar.geometry.mesh.data.paths.query.SurfacePicker;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.rings.RingRegions;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.graphics.render.model.MeshOverlayRuntime;
import ixdar.graphics.render.model.SurfaceLook;
import ixdar.graphics.render.model.SurfaceLook.Colour;
import ixdar.graphics.render.model.SurfaceLook.Light;
import ixdar.graphics.render.text.Font;
import ixdar.gui.ui.Drawing;
import ixdar.gui.ui.ErrorToasts;
import ixdar.gui.ui.text.HyperString;
import ixdar.nodegraph.nodes.data.SurfaceCreasesNode;
import ixdar.nodegraph.nodes.data.SurfaceMetricNode;
import ixdar.nodegraph.nodes.selection.SplineRingNode;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.platform.Platforms;
import ixdar.platform.input.Keys;
import ixdar.scenes.mesh.MeshNodeViewerScene;
import ixdar.tools.ControlHint;
import ixdar.tools.EditHistory;
import ixdar.tools.Item;
import ixdar.tools.Tool;
import ixdar.tools.connection.ConnectionTool;
import ixdar.tools.regions.RegionLayer;
import ixdar.tools.regions.RingRegionTool;
import ixdar.tools.ring.RingDslWriter;
import ixdar.tools.ring.RingTool;

/**
 * The mesh editing scene: the mesh viewer hosting the orbit, ring, region-select and connection
 * {@link Tool}s over the ring tool's rings. Ctrl+R, Ctrl+T and Ctrl+J pick a tool; Esc goes
 * to the active tool, else back to orbit.
 */
@SceneAnnotation(id = "ring-tool")
public class RingScene extends MeshNodeViewerScene {

    public static final String LOG_PREFIX = "[mesh-edit] ";

    public static final String SAVE_RINGS_ACTION = "save-rings";

    public static final int COORDINATES_PER_POINT = 3;

    public static final float ANCHOR_HIT_RADIUS_PIXELS = 8f;

    public static final float HALF = 0.5f;

    public static final float LABEL_BORDER_PIXELS = 2f;

    public static final float LABEL_ROW_PIXELS = 26f;

    public static final float LABEL_CURSOR_GAP_PIXELS = 14f;

    public static final String TOGGLE_NUMBERS_ACTION = "toggle-numbers";

    public static final String TOGGLE_LABELS_ACTION = "toggle-labels";

    public static final String REGIONS_LOOK = "regions";

    public static final String PARTS_LOOK = "parts";

    public static final String CREASES_LOOK = "creases";

    public static final String ALONG_LOOK = "crease-along";

    public static final String CAMERA_MOVING_REFUSAL =
            "the camera is still moving - click again once it stops";

    public static final String PICK_NOT_READY_REFUSAL =
            "the surface is not ready for picking yet - click again in a moment";

    public static final String MISSED_SURFACE_REFUSAL =
            "the click missed the mesh - click on the surface";

    public static final String NO_SURFACE_REFUSAL =
            "no mesh is shown yet - wait for the model to load, then click";

    /** The hover-to-preview ring tool, which holds the rings every tool works over. */
    public final RingTool ringTool = new RingTool(this);

    /** The region tool, which selects and extracts the regions the ring tool's rings enclose. */
    public final RingRegionTool regionTool = new RingRegionTool(this);

    /** The tool showing how two places are joined and the neck between them, to ring. */
    public final ConnectionTool connectionTool = new ConnectionTool(this);

    /** The region colours, shown in the region tool and, switched on, in every tool. */
    public final RegionLayer regionLayer = new RegionLayer(this);

    /** Id of the look G picks and back. */
    public String lookBeforeRegions = DEFAULT_LOOK;

    /** Why the tools refused the last clicks and keys, shown at the top left until they fade. */
    public final ErrorToasts errorToasts = new ErrorToasts(this);

    /** The ring-labelled masks the graph left, drawn thick and numbered rather than as edges. */
    public Map<String, boolean[]> ringMarksByLabel = new LinkedHashMap<>();

    /** Whether every number is drawn, each ring's beside it and each region's on it; N flips it. */
    public boolean showNumbers;

    /**
     * Whether every label is drawn, each named region's part name on it, the regions then coloured
     * by part in every tool; P flips it.
     */
    public boolean showLabels;

    /**
     * The shown number of the ring the active tool hovers, drawn beside the cursor instead of on
     * its loop; {@code null} while the tool hovers no numbered ring.
     */
    public HyperString hoveredRingNumber;

    /** Whether the rings are drawn, in every tool, while the regions are assembled; H flips it. */
    public boolean showRings = true;

    /**
     * Whether the rings are drawn while the region tool's view is exploded, where they would float
     * at the assembled positions; H flips this one then, and collapsing returns to
     * {@link #showRings}.
     */
    public boolean showRingsExploded;

    /** Surface point under the cursor at the active tool's last {@link #pickCursor}. */
    public Vector3f cursorPoint = new Vector3f();

    /** The labels drawn this frame over the surface: ring numbers and region labels as shown. */
    public final List<HyperString> shownLabels = new ArrayList<>();

    /**
     * Whether the camera's view is the one the last frame had: labels keep their anchors while it
     * moves and are placed afresh once it holds still.
     */
    public boolean cameraStill;

    /** Direction of the view ray through the cursor at the last pick. */
    public Vector3f cursorRayDirection = new Vector3f();

    /** Face the last pick hit, or -1 when it missed or the camera was moving. */
    public int cursorFaceId = -1;

    /** Corner of {@link #cursorFaceId} nearest {@link #cursorPoint}, the vertex a click anchors to. */
    public int cursorVertexId = -1;

    /** Why the last {@link #pickCursor} found no surface point, as a refusal says it, or empty. */
    public String cursorMissReason = "";

    /** Framebuffer pixel the last pick read, x. */
    public int cursorFramebufferX;

    /** Framebuffer pixel the last pick read, y. */
    public int cursorFramebufferY;

    private final SurfacePicker cursorPicker = new SurfacePicker();
    private final Matrix4f lastFrameView = new Matrix4f();
    private final Vector3f cursorRayOrigin = new Vector3f();
    private final Vector3f anchorPixel = new Vector3f();
    private final Vector3f anchorPosition = new Vector3f();

    /** Host the ring, region and connection tools on ctrl+R, ctrl+T and ctrl+J, after the model scene's. */
    @Override
    public void setTools() {
        super.setTools();
        addToolSwitch(ringTool, new ControlHint("ring-tool", Keys.R, true, "draw and edit rings",
                () -> switchTool(ringTool)));
        addToolSwitch(regionTool, new ControlHint("region-tool", Keys.T, true,
                RingRegionTool.TOOL_PURPOSE, () -> switchTool(regionTool)));
        addToolSwitch(connectionTool, new ControlHint("connection-tool", Keys.J, true,
                "find the neck joining two places", () -> switchTool(connectionTool)));
    }

    @Override
    public String windowTitle() {
        return "Ixdar : Mesh Edit";
    }

    /**
     * The model scene's looks, then the region and part colours and the two crease looks.
     *
     * @param looks the scene's looks
     */
    @Override
    public void setLooks(List<SurfaceLook> looks) {
        super.setLooks(looks);
        looks.add(new SurfaceLook(REGIONS_LOOK, "each ring region in its own colour, in every tool", Colour.SURFACE, Light.VIEW, null));
        looks.add(new SurfaceLook(PARTS_LOOK, "each region in its part's colour, unlabelled ones grey", Colour.SURFACE, Light.VIEW, null));
        looks.add(new SurfaceLook(CREASES_LOOK, "groove strength, the field crease rings follow", Light.SOFT_CLAY,
                () -> shownCreases() == null ? null : shownCreases().strengthField()));
        looks.add(new SurfaceLook(ALONG_LOOK, "bend along the groove: low convex (a saddle-shaped groove, as round a limb), mid flat, high concave", Light.SOFT_CLAY,
                () -> shownCreases() == null ? null : shownCreases().alongBendField(), -1f, 1f));
    }

    /**
     * The ring tool's one crease lookup on the shown surface, measured the first time a crease
     * look asks.
     *
     * @return the creases, or {@code null} while there is no surface or they cannot be measured
     */
    private SurfaceCreases shownCreases() {
        MeshTopology surface = halfEdgeSurface();
        return surface != null && ringTool.readyCreases(surface) ? ringTool.creases : null;
    }

    /**
     * Whether the picked look is one of the region looks, which colour the regions in every tool.
     *
     * @return true while regions or parts is picked
     */
    public boolean regionLookPicked() {
        return looks.isPicked(REGIONS_LOOK) || looks.isPicked(PARTS_LOOK);
    }

    /**
     * Draw the surface through a runtime that also draws general overlays, since the rings are
     * point sets and coloured line groups over it; it also tells the camera what hides a point,
     * for the ring numbers anchored in 3D.
     *
     * @return the installed overlay runtime
     */
    @Override
    public HalfEdgeMeshRuntime createRuntime() {
        meshRuntime = new MeshOverlayRuntime();
        camera.pointVisibility = meshRuntime;
        return meshRuntime;
    }

    /**
     * Run one frame of every tool and the region layer, then gather the labels shown: ring numbers
     * while numbered and shown, the hovered ring's set aside for the cursor, and region labels
     * while the regions are assembled and current.
     */
    @Override
    public void updateScene() {
        super.updateScene();
        cameraStill = camera.view.equals(lastFrameView);
        lastFrameView.set(camera.view);
        regionLayer.perFrame();
        shownLabels.clear();
        hoveredRingNumber = null;
        if (showNumbers && ringsShown()) {
            Item hovered = activeTool.hovered();
            for (HyperString number : ringTool.ringNumbers) {
                if (hovered != null && hovered.label.equals(String.valueOf(number.getData()))) {
                    hoveredRingNumber = number;
                } else {
                    shownLabels.add(number);
                }
            }
        }
        if (!regionLayer.explosion.exploded() && !regionTool.showingExtraction
                && regionLayer.regions != null && !regionLayer.building()) {
            shownLabels.addAll(regionLayer.regionLabels);
        }
    }

    /**
     * Why a tool cannot read the face under the cursor now: the camera is moving, the view itself
     * refuses picks ({@link #pickRefusal()}), or the surface's face-pick buffer is not uploaded.
     *
     * @param runtime the surface's runtime, or {@code null} before one is created
     * @return the refusal a click gets, or empty when a pick can run
     */
    public String cursorPickRefusal(HalfEdgeMeshRuntime runtime) {
        if (cameraMoving()) {
            return CAMERA_MOVING_REFUSAL;
        }
        String viewRefusal = pickRefusal();
        if (!viewRefusal.isEmpty()) {
            return viewRefusal;
        }
        return runtime == null || !runtime.facePickReady() ? PICK_NOT_READY_REFUSAL : "";
    }

    /**
     * Pick the surface under the cursor for the active tool: the face from the GPU id buffer, the
     * point the view ray hits on it and the face corner nearest that point. Nothing is picked
     * while the camera moves; {@link #cursorMissReason} says why nothing was.
     *
     * @param runtime the surface's runtime, its face-pick buffer uploaded
     * @param surface the shown surface
     * @return true when {@link #cursorVertexId} names a vertex under the cursor
     */
    public boolean pickCursor(HalfEdgeMeshRuntime runtime, MeshTopology surface) {
        cursorFaceId = -1;
        cursorVertexId = -1;
        cursorMissReason = cursorPickRefusal(runtime);
        int width = Platforms.get().getWindowWidth();
        int height = Platforms.get().getWindowHeight();
        cursorFramebufferX = width <= 0 ? 0
                : Math.round(mouse.lastX * (float) Platforms.get().getFrameBufferWidth()
                        / width);
        cursorFramebufferY = height <= 0 ? 0
                : Math.round(mouse.lastY * (float) Platforms.get().getFrameBufferHeight()
                        / height);
        int faceIndex = !cursorMissReason.isEmpty() ? -1
                : runtime.faceIndexAtPixel(camera, cursorFramebufferX, cursorFramebufferY);
        if (faceIndex < 0 || faceIndex >= surface.faceCount()
                || !runtime.rayThroughPixel(camera, cursorFramebufferX, cursorFramebufferY,
                        cursorRayOrigin, cursorRayDirection)
                || !cursorPicker.pickNear(surface, surface.faceIdAt(faceIndex), cursorRayOrigin,
                        cursorRayDirection)) {
            cursorMissReason = cursorMissReason.isEmpty() ? MISSED_SURFACE_REFUSAL
                    : cursorMissReason;
            return false;
        }
        cursorFaceId = cursorPicker.faceId;
        cursorPoint = cursorPicker.point;
        cursorVertexId = cursorPicker.nearestCornerVertexId(surface);
        return cursorVertexId >= 0;
    }

    /**
     * The viewer's refusal, or the region tool's view when it does not draw the
     * surface where it lies: an exploded view or a shown extraction.
     *
     * @return the reason, or empty when the shown surface can be picked
     */
    @Override
    public String pickRefusal() {
        if (regionTool.showingExtraction) {
            return "the region tool shows an extraction; E returns to the surface";
        }
        if (regionLayer.explosion.exploded()) {
            return "collapse the exploded view (X in the region tool, or xp 0) to pick the surface";
        }
        return super.pickRefusal();
    }

    /**
     * The anchor the cursor is over at the last pick: the nearest whose projection lies within
     * {@link #ANCHOR_HIT_RADIUS_PIXELS} of the cursor and which the surface does not hide.
     *
     * @param runtime        the surface's runtime, which projects anchors to pixels
     * @param surface        the shown surface
     * @param anchorVertexId the anchors, each a vertex of {@code surface}
     * @return the anchor's index in {@code anchorVertexId}, or -1 for none
     */
    public int anchorUnderCursor(HalfEdgeMeshRuntime runtime, MeshTopology surface,
            int[] anchorVertexId) {
        if (cursorVertexId < 0) {
            return -1;
        }
        int hovered = -1;
        double nearestPixels = Double.POSITIVE_INFINITY;
        double eyeToHit = camera.position.distance(cursorPoint);
        double depthReach = ANCHOR_HIT_RADIUS_PIXELS * worldPerPixel();
        for (int anchor = 0; anchor < anchorVertexId.length; anchor++) {
            int vertexId = anchorVertexId[anchor];
            surface.vertexPosition(vertexId, anchorPosition);
            boolean onCursorFace = false;
            for (int corner = 0; corner < surface.faceVertexCount(cursorFaceId); corner++) {
                onCursorFace |= surface.faceVertexAt(cursorFaceId, corner) == vertexId;
            }
            Vector3f projected = !onCursorFace && camera.position.distance(anchorPosition) > eyeToHit + depthReach
                    ? null : runtime.projectToPixels(camera, anchorPosition);
            if (projected == null) {
                continue;
            }
            anchorPixel.set(projected);
            double pixels = Math.hypot(Math.floor(anchorPixel.x) - cursorFramebufferX,
                    Math.floor(anchorPixel.y) - cursorFramebufferY);
            if (pixels <= ANCHOR_HIT_RADIUS_PIXELS && pixels < nearestPixels) {
                nearestPixels = pixels;
                hovered = anchor;
            }
        }
        return hovered;
    }

    /**
     * Model units one screen pixel spans at the cursor's surface point, the scale a
     * pixel reach is in.
     *
     * @return the span, or 0 before the framebuffer has a size
     */
    public double worldPerPixel() {
        return camera.worldPerPixel(cursorPoint);
    }

    /**
     * Draw the surface, then the ring overlays and their markers over it; while the
     * region tool shows an extraction, draw that mesh on its own instead.
     */
    @Override
    public void renderScene() {
        if (regionTool.showingExtraction && regionTool.extractedRuntime != null) {
            camera.resetView();
            regionTool.extractedRuntime.render(camera);
            return;
        }
        super.renderScene();
        if (surfaceRuntime() instanceof MeshOverlayRuntime overlay) {
            overlay.showLineGroups = ringsShown();
            overlay.renderOverlays(camera);
            overlay.renderHighlights(camera);
        }
    }

    /**
     * Drop the confirmed rings before the switch lands, since they describe a surface that is
     * about to leave the screen.
     */
    @Override
    public void applyPendingModel() {
        if (pendingModel != null) {
            ringTool.discardConfirmedRings("loading " + pendingModel.path);
        }
        super.applyPendingModel();
    }

    /**
     * Draw the labels {@link #updateScene} gathered at their anchors, each ring number hidden where
     * the surface is in front of it, and the hovered ring's number just right of the cursor; then
     * the refusals at the top left.
     */
    @Override
    public void drawSceneOverlayText() {
        if (surfaceRuntime() != null) {
            if (showNumbers && ringsShown()) {
                ringTool.placeRingNumbers(camera);
            }
            Font font = Drawing.getDrawing().font;
            font.drawAnchoredStrings(shownLabels, LABEL_ROW_PIXELS, camera2D);
            if (hoveredRingNumber != null) {
                float halfWidth = HALF * LABEL_ROW_PIXELS / font.fontHeight
                        * font.getWidth(hoveredRingNumber.plainLines().get(0));
                font.drawHyperString(hoveredRingNumber, mouse.normalizedPosX + LABEL_CURSOR_GAP_PIXELS
                        + halfWidth, mouse.normalizedPosY, LABEL_ROW_PIXELS, camera2D);
            }
        }
        errorToasts.draw(camera2D, 0f);
    }

    /**
     * Keep the last metric and crease field wired to rings. The tool checks each source mesh
     * against the displayed surface before adopting it.
     *
     * {@inheritDoc}
     */
    @Override
    public List<String> viewerOutputs(NodeGraphRuntime run, String resolvedNode, String finalPort) {
        List<String> shown = super.viewerOutputs(run, resolvedNode, finalPort);
        boolean haveMetric = false;
        boolean haveCreases = false;
        for (int index = run.root.declared.size() - 1; index >= 0; index--) {
            GraphNodeContext ring = run.root.declared.get(index);
            if (!RingDslWriter.METRIC_RING_NODES.contains(ring.type)) {
                continue;
            }
            if (!haveMetric && ring.inputSources.get(SplineRingNode.METRIC.name) instanceof GraphNodeContext source
                    && source.node instanceof SurfaceMetricNode) {
                shown.add(source.nodeAssignmentId() + NodeGraphRuntime.PORT_SEPARATOR + SurfaceMetricNode.METRIC.name);
                haveMetric = true;
            }
            if (!haveCreases && ring.inputSources.get(SplineRingNode.CREASES.name) instanceof GraphNodeContext source
                    && source.node instanceof SurfaceCreasesNode) {
                shown.add(source.nodeAssignmentId() + NodeGraphRuntime.PORT_SEPARATOR + SurfaceCreasesNode.CREASES.name);
                haveCreases = true;
            }
            if (haveMetric && haveCreases) {
                break;
            }
        }
        return shown;
    }

    /**
     * Peel the graph's ring labels into the thick numbered overlay and leave every other label to
     * the viewer's feature-edge drawing.
     *
     * @param marksByLabel edge-id-indexed masks by label; empty leaves the view untouched
     */
    @Override
    public void showEdgeMarks(Map<String, boolean[]> marksByLabel) {
        HalfEdgeMeshRuntime runtime = surfaceRuntime();
        if (runtime == null || halfEdgeSurface() == null) {
            return;
        }
        if (marksByLabel.isEmpty()) {
            if (!ringMarksByLabel.isEmpty()) {
                ringMarksByLabel = new LinkedHashMap<>();
                ringTool.graphRingsChanged();
            }
            return;
        }
        ringMarksByLabel = new LinkedHashMap<>();
        Map<String, boolean[]> featureMarks = new LinkedHashMap<>();
        for (Map.Entry<String, boolean[]> entry : marksByLabel.entrySet()) {
            if (RingTool.isRingLabel(entry.getKey())) {
                ringMarksByLabel.put(entry.getKey(), entry.getValue());
            } else {
                featureMarks.put(entry.getKey(), entry.getValue());
            }
        }
        ringTool.graphRingsChanged();
        Platforms.get().log(RingTool.LOG_PREFIX + "ring overlay: " + ringMarksByLabel.keySet());
        if (featureMarks.isEmpty()) {
            runtime.setFeatureEdgeOverlay(List.of());
            return;
        }
        super.showEdgeMarks(featureMarks);
    }

    /**
     * Write the rings the tool holds, then the region tool's part labels as the .dsl's closing
     * block of label statements. Ctrl+S or a click on the menu row reaches here; a bare S does
     * not, and nothing else touches the working .dsl. A refused save is shown.
     */
    public void saveRingsPressed() {
        boolean ringsDue = ringTool.active || ringTool.unsavedRingCount() > 0;
        if (ringsDue) {
            ringTool.saveRings();
            errorToasts.show(ringTool.toolName(), ringTool.lastError);
        }
        if (!regionLayer.labelsUnsaved || ringsDue && !ringTool.lastError.isEmpty()) {
            return;
        }
        String target = workingDslPath();
        regionTool.lastError = target == null ? "this scene has no working .dsl; "
                + regionLayer.partLabels.names.size() + " part label(s) stay unsaved" : "";
        try {
            if (target != null) {
                Path path = Path.of(target);
                RingDslWriter.writeAtomically(path, RingDslWriter.withLabels(
                        new String(Files.readAllBytes(path), StandardCharsets.UTF_8),
                        regionLayer.partLabels));
                regionLayer.labelsUnsaved = false;
                regionTool.lastRow = "saved " + regionLayer.partLabels.names.size()
                        + " part label(s) to " + target + "; " + regionLayer.partsSummary();
                Platforms.get().log(RingRegionTool.LOG_PREFIX + regionTool.lastRow);
            }
        } catch (IOException | RuntimeException failure) {
            regionTool.lastError = "could not write the part labels to " + target + ": "
                    + failure.getMessage();
        }
        errorToasts.show(regionTool.toolName(), regionTool.lastError);
    }

    /**
     * Undo or redo the active tool's own history while it has a step, else the ring tool's, which
     * holds ring edits and A's collapse; refusals show as toasts.
     *
     * @param backward true for an undo, false for a redo
     */
    @Override
    public void stepHistory(boolean backward) {
        EditHistory<?> own = activeTool.history();
        boolean ownStep = own != null && (backward ? own.undoDepth > 0 : own.redoDepth() > 0);
        stepHistoryOf(ownStep ? activeTool : ringTool, backward);
        errorToasts.show(activeTool.toolName(), activeTool.lastError);
    }

    /**
     * The hints every tool shares, after the tool keys and the active tool's own hints the scene
     * lists first. Ctrl+I and Esc come from the model scene, so no tool may bind either; a tool
     * takes Esc through {@link Tool#escapePressed} instead.
     *
     * @param controls the scene's section
     */
    @Override
    public void setControls(List<ControlHint> controls) {
        controls.add(new ControlHint("toggle-region-colours", Keys.G, "region colours in every tool",
                this::toggleRegionColours));
        controls.add(new ControlHint("collapse-slivers", Keys.A,
                "collapse slivers: one ring keeps each lens, the other becomes bisectors", this::collapseSlivers));
        controls.add(new ControlHint("show-hidden-regions", Keys.U, "show hidden regions", regionLayer::showAll));
        controls.add(new ControlHint(SAVE_RINGS_ACTION, Keys.S, true, "save rings", this::saveRingsPressed));
        controls.add(new ControlHint("toggle-rings", Keys.H, "show / hide rings", this::toggleRings));
        controls.add(new ControlHint(TOGGLE_NUMBERS_ACTION, Keys.N, "all numbers: rings and regions (R3)",
                this::toggleNumbers));
        controls.add(new ControlHint(TOGGLE_LABELS_ACTION, Keys.P, "all labels: part names, coloured by part",
                this::toggleLabels));
        super.setControls(controls);
    }

    /**
     * pick the regions look, or back to the look picked before it; each toggle here reports its
     * new state as the active tool's last row, which the reply carries.
     */
    private void toggleRegionColours() {
        boolean on = !regionLookPicked();
        if (on) {
            lookBeforeRegions = looks.picked.id;
        }
        setLook(on ? REGIONS_LOOK : lookBeforeRegions, headlight);
        refreshControls();
        activeTool.lastRow = ControlHint.toggled("region colours outside the region tool", on);
    }

    /** collapse the sliver lenses between rings, from any tool. */
    private void collapseSlivers() {
        ringTool.collapseSlivers();
        activeTool.lastRow = ringTool.lastRow;
        errorToasts.show(ringTool.toolName(), ringTool.lastError);
    }

    /** flip the ring visibility that applies now, the exploded view's or the assembled one. */
    private void toggleRings() {
        if (regionLayer.explosion.exploded()) {
            showRingsExploded = !showRingsExploded;
        } else {
            showRings = !showRings;
        }
        activeTool.lastRow = ControlHint.toggled("rings shown", ringsShown());
    }

    /** show or hide every ring and region number; off at the start. */
    private void toggleNumbers() {
        showNumbers = !showNumbers;
        regionLayer.labelsShownChanged();
        activeTool.lastRow = ControlHint.toggled("numbers shown", showNumbers);
    }

    /** show or hide every part name; part colours go with the names, so the regions recolour. */
    private void toggleLabels() {
        showLabels = !showLabels;
        regionLayer.labelsShownChanged();
        regionLayer.redraw();
        activeTool.lastRow = ControlHint.toggled("labels shown", showLabels);
    }

    /**
     * Whether the ring lines and numbers are drawn this frame: the exploded view's own setting
     * while the regions are exploded, else the viewer's.
     *
     * @return true when the rings are drawn
     */
    public boolean ringsShown() {
        return regionLayer.explosion.exploded() ? showRingsExploded : showRings;
    }

    /**
     * The ring scene shows its ring regions besides the model and the view.
     *
     * @param subsystem a scene-held subsystem
     * @return {@link #regionLayer} for {@link Subsystem#RINGS}, else what the model scene shows
     */
    @Override
    public Object dataset(Subsystem subsystem) {
        return subsystem == Subsystem.RINGS ? regionLayer : super.dataset(subsystem);
    }

    /**
     * The part labels as the editor holds them now, edits not yet saved included, once its
     * regions are built over the shown surface; the bundle's saved labels before that.
     *
     * @param names receives the labels' names
     * @return label index per active face, {@code -1} where none covers it, or {@code null}
     */
    @Override
    public int[] partLabelsOfFaces(List<String> names) {
        RingRegions regions = regionLayer.regions;
        if (regions == null || regions.mesh != halfEdgeSurface() || regionLayer.partLabels.names.isEmpty()) {
            return super.partLabelsOfFaces(names);
        }
        names.addAll(regionLayer.partLabels.names);
        return regionLayer.partLabels.labelByActiveFace(regions);
    }
}
