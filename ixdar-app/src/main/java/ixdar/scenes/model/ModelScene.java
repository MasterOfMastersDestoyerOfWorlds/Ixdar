package ixdar.scenes.model;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.joml.Vector3f;

import ixdar.annotations.command.Subsystem;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.platform.LaunchProperties;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.rings.RingRegions;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.InvalidMeshTopologyException;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.runtime.NodeGroup;
import ixdar.nodegraph.nodes.data.SceneModelNode;
import ixdar.graphics.render.color.ColorBox;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.color.Palettes;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.graphics.render.model.SurfaceLook;
import ixdar.graphics.render.model.SurfaceLook.Colour;
import ixdar.graphics.render.model.SurfaceLook.Light;
import ixdar.graphics.render.model.SurfaceLooks;
import ixdar.gui.terminal.Terminal;
import ixdar.gui.ui.menu.MenuScrollBox;
import ixdar.gui.ui.menu.model.SceneModelMenu;
import ixdar.models.CollectionManifest;
import ixdar.models.ModelCatalog;
import ixdar.models.ModelChoice;
import ixdar.models.ModelCollection;
import ixdar.models.ModelLoadLedger;
import ixdar.platform.Platforms;
import ixdar.platform.json.JsonValue;
import ixdar.platform.input.Keys;
import ixdar.scenes.Scene;
import ixdar.tools.ControlHint;
import ixdar.tools.Tool;
import ixdar.tools.debug.GraphDebugTool;
import ixdar.tools.graph.DslGraphView;
import ixdar.tools.orbit.OrbitTool;

/**
 * Base for scenes that view a switchable model: owns the ESC model dropdown,
 * the shared orbit input, and the load-a-model plumbing, with {@code initGL}
 * built from overridable hooks. {@link #requestModelLoad(ModelChoice)} only records
 * the switch — {@link #applyPendingModel} applies it on the render thread,
 * never in the key/mouse callback.
 */
public abstract class ModelScene extends Scene {

    public static final String DEFAULT_OFF = "test/resources/quadlayout/figure_8/botijo_in_tri.off";

    public static final String VIEW_SCENE_MENU = "SCENE_MENU";

    public static final int MENU_PANEL_WIDTH = 420;

    public static final float ZOOM_MIN_RADIUS_FRACTION = 0.01f;

    public static final float ZOOM_MAX_RADIUS_MUL = 5.0f;

    public static final float ZOOM_MIN_FLOOR = 0.0001f;

    public static final float CAMERA_AZIMUTH = (float) Math.toRadians(45.0);
    public static final float CAMERA_ELEVATION = (float) Math.toRadians(24.0);
    public static final float CAMERA_DISTANCE_MIN = 1.5f;
    public static final float CAMERA_DISTANCE_RADIUS_MUL = 2.5f;
    public static final float CAMERA_DISTANCE_DEFAULT = 3.5f;

    public static final float FOCUS_ORBIT_RADIUS_MUL = 3f;

    public static final float FOCUS_ORBIT_MIN_MUL = 0.5f;

    public static final String DEFAULT_LOOK = "default";

    public static final String TEXTURED_LOOK = "textured";

    public static final String WIREFRAME_ACTION = "toggle-wireframe";

    public static final String SAVE_VIEW_ACTION = "save-view";

    /** Model menu of this scene's models. */
    public SceneModelMenu sceneModelMenu;

    /** Authored graphs registered for the model menu, each of kind DSL, in registration order. */
    public final List<ModelChoice> graphs = new ArrayList<>();

    public ModelCatalog modelCatalog;

    /**
     * The models the scene has open and the overrides it runs them with: a directory of scans, or
     * the requested model opened alone; empty before the first request.
     */
    public ModelCollection modelCollection = new ModelCollection("", null, null,
            new ModelChoice[0], new JsonValue[0]);

    public String offPath;

    public HalfEdgeMesh halfEdgeMesh;

    /**
     * The mesh file's surface as {@link #loadModel} read it, which the graph debugger feeds its
     * runs; {@link #halfEdgeMesh} is whatever the scene draws now.
     */
    public HalfEdgeMesh loadedMesh;

    public HalfEdgeMeshRuntime runtime;

    /** The tool the scene opens with and Esc returns to, which only moves the camera. */
    public final OrbitTool orbitTool = new OrbitTool(this);

    /** Tool drawing the node tree of {@link #graph} in place of the 3D view. */
    public DslGraphView graphTool;

    /** Tool running the scene's graph to its breakpoint and stepping it from there. */
    public GraphDebugTool debugTool;

    /**
     * Model requested by the model menu or {@code model} command, applied on the render thread.
     */
    public volatile ModelChoice pendingModel;

    /** Serial and outcome of every requested model switch, read by automation waiting on one. */
    public final ModelLoadLedger modelLoads = new ModelLoadLedger();

    /**
     * The graph the scene ran last, its scene graph or a registered graph, whose node tree
     * node-inspect and the timing route read; {@code null} before any graph ran.
     */
    public NodeGraphRuntime graph;

    /** Center of the loaded mesh, used as the orbit target. */
    public final Vector3f meshCenter = new Vector3f();

    /** Azimuth the camera returns to when a model is framed. Scenes with a preferred view set it. */
    public float orbitAzimuth = CAMERA_AZIMUTH;

    /** Elevation the camera returns to when a model is framed. Scenes with a preferred view set it. */
    public float orbitElevation = CAMERA_ELEVATION;

    /**
     * Distance {@link #frameMesh} last framed the model at, the default until a model is framed;
     * {@link #preserveOrbit} keeps the zoom as a multiple of it, so a model of another size is
     * framed rather than viewed from the last model's distance.
     */
    public float framedDistance = CAMERA_DISTANCE_DEFAULT;

    /** The looks {@link #setLooks} registered, the one picked and a tool's override. */
    public final SurfaceLooks looks = new SurfaceLooks();
    public final List<SurfaceLook> sceneLooks = new ArrayList<>();
    public SurfaceLook lastSceneLook;
    public Tool registeredViewTool;

    /** The clay lights key straight from the camera instead of from its upper left. */
    public boolean headlight;

    /** Whether the surface draws the wireframe edge overlay over the filled triangles. */
    public boolean wireframe;

    /** The palette worn before a paper look swapped in the paper one, restored when it goes. */
    public Palette paletteBeforeLook;

    /** A request waiting for the next cleared frame. */
    public volatile ViewCapture requestedView;

    /** The view being saved this frame, its face-id pass done, written once the frame is drawn. */
    public ViewCapture viewBeingSaved;

    /** The line reporting the last saved view, empty before one. */
    public String lastViewSaved = "";

    private SurfaceLook fieldShown;

    private HalfEdgeMeshRuntime fieldRuntime;

    /**
     * Hand {@link #modelCollection} the scene's model list, its loader and its override check,
     * which the terminal's model commands reach the scene through.
     */
    public ModelScene() {
        modelCollection.offered = this::availableModels;
        modelCollection.requestLoad = this::requestModelLoad;
        modelCollection.validateOverrideKey = key -> graphFor(null).validateOverrideKey(key);
    }

    /**
     * Offer the scene's looks, the first drawn until another is picked, then host the orbit tool
     * as the default and the DSL graph tool on ctrl+G; scenes add their own tools after these.
     */
    @Override
    public void setTools() {
        super.setTools();
        sceneLooks.clear();
        setLooks(sceneLooks);
        looks.registered.clear();
        looks.registered.addAll(sceneLooks);
        lastSceneLook = sceneLooks.getFirst();
        looks.picked = lastSceneLook;
        tools.add(orbitTool);
        defaultTool = orbitTool;
        graphTool = new DslGraphView(this);
        addToolSwitch(graphTool, new ControlHint("graph-tool", Keys.G, true,
                "the DSL's node graph and run times",
                () -> switchTool(activeTool == graphTool ? defaultTool : graphTool)));
        debugTool = new GraphDebugTool(this);
        addToolSwitch(debugTool, new ControlHint("debug-tool", Keys.D, true,
                "run the graph to its breakpoint, then step it node by node",
                () -> switchTool(activeTool == debugTool ? defaultTool : debugTool)));
    }

    /**
     * Draws a value the graph debugger reached, replacing the surface shown: the base draws a
     * half-edge mesh or a bundle holding one, lit by normals computed here since graph outputs
     * carry none. Scenes with values of their own override this.
     *
     * @param value   a node's output, or the in-flight value of a node being stepped inside
     * @param overlay what that node's last inner step changed, or {@code null}
     * @return false when the scene cannot draw that kind of value
     */
    public boolean showGraphValue(Object value, Object overlay) {
        MeshTopology mesh = value instanceof GeometryBundle bundle ? bundle.mesh()
                : value instanceof MeshTopology topology ? topology : null;
        if (!(mesh instanceof HalfEdgeMesh shown)) {
            return false;
        }
        halfEdgeMesh = shown;
        shown.computeNormals();
        runtime.upload(shown);
        return true;
    }

    /**
     * Show a graph output without changing the camera or evaluating the graph again.
     * @param output value to display
     * @param marks graph providing final edge marks, or null for an intermediate output
     */
    public void showGraphOutput(Object output, NodeGraphRuntime marks) {
        showGraphValue(output, null);
    }

    /**
     * Shows a failure the graph debugger hit; the base leaves it to the tool's status line, and
     * scenes whose failures carry geometry draw it.
     *
     * @param failure what the failed move threw
     */
    public void showGraphFailure(Exception failure) {
    }

    @Override
    public void refreshControls() {
        if (sceneLooks.contains(looks.picked)) {
            lastSceneLook = looks.picked;
        }
        looks.registered.clear();
        looks.registered.addAll(sceneLooks);
        registeredViewTool = activeTool;
        for (Tool tool = activeTool; tool != null; tool = tool.activeSubTool) {
            registeredViewTool = tool;
            tool.addLooks(looks.registered);
        }
        if (!looks.registered.contains(looks.picked)) {
            looks.picked = lastSceneLook;
        }
        super.refreshControls();
    }

    @Override
    public void initGL() {
        super.initGL();
        Platforms.get().setTitle(windowTitle());

        initInput();
        createCatalog();
        sceneTerminal = new Terminal(terminalRoot(), this);
        Terminal.current = sceneTerminal;
        sceneModelMenu = new SceneModelMenu(this);
        showToolbar = true;
        initPanes();
        refreshControls();
        initModel();
    }

    /**
     * Offer the looks M cycles, in order, one line each; the first is drawn until another is
     * picked. Scenes call {@code super.setLooks(looks)} first, then add their own.
     *
     * @param looks the scene's looks, empty on entry
     */
    public void setLooks(List<SurfaceLook> looks) {
        looks.add(new SurfaceLook(DEFAULT_LOOK, "each face's material under the studio light", Colour.SURFACE, Light.STUDIO, null));
        looks.add(new SurfaceLook(TEXTURED_LOOK, "the model's own base-colour texture", Colour.TEXTURE, Light.VIEW, null));
        looks.add(new SurfaceLook("clay", "light grey clay, so shallow relief reads", Colour.CLAY, Light.CLAY, Palettes.PAPER));
        looks.add(new SurfaceLook("curvature", "concave dark, convex light", Colour.CURVATURE, Light.SOFT_CLAY, Palettes.PAPER));
        looks.add(new SurfaceLook("base-colour", "the material's colour alone, unlit", Colour.SURFACE, Light.UNLIT, null));
        looks.add(new SurfaceLook("metallic", "white where the material is metal", Colour.METALLIC, Light.UNLIT, null));
        looks.add(new SurfaceLook("roughness", "black mirror-smooth, white matte", Colour.ROUGHNESS, Light.UNLIT, null));
        looks.add(new SurfaceLook("normal", "the normal with the material's relief, as a colour", Colour.NORMAL, Light.UNLIT, null));
        looks.add(new SurfaceLook("highlights", "what the material reflects, without its matte colour", Colour.SURFACE, Light.HIGHLIGHTS, null));
    }

    /**
     * Pick the look the surface is drawn in until the next pick, and the light the clay looks key
     * from. A tool's override still draws in its place while set.
     *
     * @param id        an offered look's id
     * @param headlight whether the clay lights key from the camera
     * @throws IllegalArgumentException naming every offered look when none has that id
     */
    public void setLook(String id, boolean headlight) {
        looks.picked = looks.named(id);
        this.headlight = headlight;
        Platforms.get().log("[look] " + looks.picked.id + (headlight ? " with headlight" : ""));
    }

    /**
     * Hand the mouse to the camera's orbit, aimed at the mesh centre, and bind the input.
     */
    public void initInput() {
        mouse.controller = camera;
        camera.setTarget(meshCenter);
        camera.setOrbit(orbitAzimuth, orbitElevation, CAMERA_DISTANCE_DEFAULT);
        bindAutomationIfAvailable(Platforms.get());
        bindInputDirect(Platforms.get(), keys, mouse);
    }

    /**
     * Create the runtime and load the initial model, recording a failure in {@link #modelLoads}
     * instead of propagating it, so the scene comes up empty and a route can say why.
     */
    public void initModel() {
        runtime = createRuntime();
        ModelChoice initial = resolveInitialModel();
        int serial = modelLoads.request();
        long started = System.nanoTime();
        Exception failure = null;
        try {
            loadModelOrGraph(initial);
        } catch (Exception ex) {
            failure = ex;
            reportFailedLoad(initial.path, ex);
        }
        modelLoads.finish(serial, failure, started);
    }

    /**
     * Add the model menu's strip to the scene's views, so the menu is drawn into it.
     */
    @Override
    public void initPanes() {
        super.initPanes();
        chromeBackground = new ColorBox();
        webViews.put(VIEW_SCENE_MENU, sceneModelMenu.strip);
    }

    /**
     * Per-frame: apply a pending model switch, run the tools, hand the surface the shown look and
     * its palette, then draw the 3D pass, or the active tool's view when it replaces it, and the UI.
     */
    @Override
    public void drawScene() {
        if (runtime == null) {
            return;
        }
        applyPendingModel();
        updateScene();
        Tool viewTool = activeTool;
        for (Tool tool = activeTool; tool != null; tool = tool.activeSubTool) {
            viewTool = tool;
            tool.updateView();
        }
        if (viewTool != registeredViewTool) {
            refreshControls();
        }
        SurfaceLook shown = looks.shown();
        if (shown != null && shown.palette != null && palette != shown.palette) {
            paletteBeforeLook = paletteBeforeLook == null ? palette : paletteBeforeLook;
            palette = shown.palette;
        } else if ((shown == null || shown.palette == null) && paletteBeforeLook != null) {
            palette = paletteBeforeLook;
            paletteBeforeLook = null;
        }
        HalfEdgeMeshRuntime surface = surfaceRuntime();
        if (surface != null) {
            surface.setWireframe(wireframe);
            if (shown != null) {
                surface.look = shown;
                surface.headlight = headlight;
                if (shown.field != null && (fieldShown != shown || fieldRuntime != surface
                        || !surface.hasPerVertexScalar())) {
                    fieldShown = shown;
                    fieldRuntime = surface;
                    surface.setPerVertexScalar(shown.field.values(), shown.fieldMin, shown.fieldMax);
                }
            }
        }
        runtime.setSolidColor(palette.surface.toVector4f());
        if (requestedView != null) {
            viewBeingSaved = requestedView;
            requestedView = null;
            viewBeingSaved.begin();
        }
        if (activeTool.replacesView()) {
            activeTool.drawView();
        } else {
            renderScene();
            for (Tool tool = activeTool; tool != null; tool = tool.activeSubTool) {
                tool.drawSurfaceOverlay();
            }
        }
        super.drawScene();
    }

    /**
     * Give the scene a chance to store this frame with its own evidence.
     * @param capture the drawn frame, saved normally unless the scene calls {@link ViewCapture#saveImage}
     * @throws IOException when a scene cannot store the image
     */
    public void saveView(ViewCapture capture) throws IOException {
    }

    /**
     * Write the view ctrl+P asked for, now that the frame is drawn exactly as it will be shown,
     * and report where it went in the log and the terminal.
     */
    @Override
    public void frameDrawn() {
        ViewCapture capture = viewBeingSaved;
        if (capture == null) {
            return;
        }
        viewBeingSaved = null;
        try {
            lastViewSaved = capture.finish();
        } catch (IOException failure) {
            lastViewSaved = "could not save the view: " + failure.getMessage();
        }
        Platforms.get().log("[view] " + lastViewSaved);
        if (sceneTerminal != null) {
            sceneTerminal.history.addLine(lastViewSaved, palette.text);
        }
    }

    /**
     * The bundle the shown surface came from, whose slots name what made each face; the base
     * scene shows a bare mesh.
     *
     * @return the shown bundle, or {@code null} when the surface carries none
     */
    public GeometryBundle shownBundle() {
        return null;
    }

    /**
     * The surface the scene draws, whose faces a pick or a saved view names.
     *
     * @return the shown surface, or {@code null} before one is loaded
     */
    public MeshTopology halfEdgeSurface() {
        return halfEdgeMesh;
    }

    /**
     * The part label of every face of {@link #halfEdgeSurface}, from the labels the shown bundle
     * carries resolved against its ring regions.
     *
     * @param names receives the labels' names, which the returned indices point into
     * @return label index per active face, {@code -1} where none covers it; {@code null} when the
     *         surface carries no labels
     */
    public int[] partLabelsOfFaces(List<String> names) {
        GeometryBundle bundle = shownBundle();
        MeshLabels labels = MeshLabels.inBundle(bundle);
        if (labels.names.isEmpty() || bundle.mesh() != halfEdgeSurface()) {
            return null;
        }
        RingRegions regions = MeshLabels.regionsOf(bundle);
        MeshLabels resolved = new MeshLabels(labels);
        resolved.resolve(regions, Palettes.DARK.categories);
        names.addAll(resolved.names);
        return resolved.labelByActiveFace(regions);
    }

    /**
     * Per-frame work run after a pending model switch and before the 3D pass: one frame of every
     * hosted tool. Scenes with more call {@code super.updateScene()} first.
     */
    public void updateScene() {
        for (Tool tool : tools) {
            tool.perFrame();
        }
    }

    /**
     * Draw the base chrome (terminal), the scene's overlay text unless the active tool's view
     * covers the 3D view it labels, then the ESC model menu when visible.
     */
    @Override
    public void drawUI() {
        activeTool.drawOverlay(camera2D, 2);
        super.drawUI();
        if (!activeTool.replacesView()) {
            drawSceneOverlayText();
        }
        if (sceneModelMenu != null && sceneModelMenu.isVisible()) {
            camera2D.updateView(VIEW_SCENE_MENU);
            chromeBackground.draw(palette.background, camera2D);
            sceneModelMenu.draw(camera2D);
            camera2D.resetView();
        }
    }

    /**
     * Scene-specific 2D overlay text, drawn over the 3D view and under the ESC menu. The base
     * scene draws none.
     */
    public void drawSceneOverlayText() {
    }

    /**
     * The scene's 3D render pass, invoked each frame after any pending model switch
     * is applied.
     */
    public abstract void renderScene();

    /**
     * Create the runtime this scene renders through, before the initial
     * {@link #loadModel}.
     *
     * @return the scene's mesh runtime
     */
    public abstract HalfEdgeMeshRuntime createRuntime();

    /**
     * Window title shown for this scene.
     *
     * @return the title string
     */
    public String windowTitle() {
        return "Ixdar";
    }

    /**
     * Build the model catalog. Base scans {@code test/resources/quadlayout}; scenes
     * with a different catalog override this and leave {@link #modelCatalog}
     * unused.
     */
    public void createCatalog() {
        modelCatalog = ModelCatalog.quadLayout(Path.of(ModelCatalog.QUADLAYOUT_DIR));
    }

    /**
     * Working directory the scene terminal starts in.
     *
     * @return the terminal root path
     */
    public String terminalRoot() {
        return ModelCatalog.QUADLAYOUT_DIR;
    }

    /**
     * Resolve the initial model: {@code -Dixdar.model} (display-name token or path), else
     * {@link #DEFAULT_OFF}, through {@link #availableModels()}, registered graphs included; a token
     * no model matches is a mesh file path. Scenes with a different default override this.
     *
     * @return the initial model
     */
    public ModelChoice resolveInitialModel() {
        String common = LaunchProperties.model();
        String token = common != null && !common.isBlank() ? common : DEFAULT_OFF;
        ModelChoice match = ModelCatalog.resolve(availableModels(), token);
        if (match != null) {
            return match;
        }
        // A graph path opens as a graph, as the model route opens one, never as a mesh file.
        return token.endsWith(ModelCatalog.DSL_EXTENSION) ? ModelCatalog.launchChoice(token, null)
                : new ModelChoice(token, token);
    }

    /**
     * Load {@code path}: build the surface mesh, upload it, and frame the orbit
     * camera. Scenes override to add their pipeline (calling
     * {@code super.loadModel}) or to load differently.
     *
     * @param path mesh file path to load
     * @throws IOException if the mesh file cannot be read
     * @throws InvalidMeshTopologyException if the file holds a mesh with no half-edge form
     */
    public void loadModel(String path) throws IOException {
        offPath = path;
        if (!(MeshLoader.load(path) instanceof HalfEdgeMesh loaded)) {
            throw new InvalidMeshTopologyException(getClass().getSimpleName()
                    + NodeGraphRuntime.NEEDS_MANIFOLD_MESH);
        }
        halfEdgeMesh = loaded;
        loadedMesh = loaded;
        halfEdgeMesh.computeNormals();
        runtime.upload(halfEdgeMesh);
        frameLoadedModel();
    }

    /**
     * Open {@code choice} in {@link #modelCollection}, then load it by kind: a graph through
     * {@link #loadGraph}, a mesh file through {@link #loadModel}. A graph must never enter a scene's
     * file pipeline, which is why the split happens here and not inside {@code loadModel} overrides.
     *
     * @param choice the requested model
     * @throws IOException if a mesh file cannot be read
     */
    public void loadModelOrGraph(ModelChoice choice) throws IOException {
        modelCollection = modelCollection.open(choice);
        if (choice.kind == ModelChoice.Kind.DSL) {
            loadGraph(choice);
        } else {
            loadModel(choice.path);
        }
    }

    /**
     * Execute a graph fresh as {@link #graph} with the overrides {@link #modelCollection} gives it:
     * its own literal ones, then the collection's. Scenes showing its product override this and
     * call it first.
     *
     * @param choice graph to execute, a classpath resource or a file
     * @throws IllegalStateException when an override is invalid or a node fails
     * @return the executed runtime, for the override to read outputs from
     */
    public NodeGraphRuntime loadGraph(ModelChoice choice) {
        NodeGraphRuntime run;
        try {
            run = NodeGraphRuntime.fromResource(choice.path);
            graph = run;
            run.releaseAfterLastReader(null);
            run.executeGraphResult(run.lastId(), NodeGraphRuntime.RESULT,
                    modelCollection.overridesFor(choice));
        } catch (Exception failure) {
            throw new IllegalStateException("graph " + choice.path + " failed", failure);
        }
        offPath = choice.path;
        return run;
    }

    /**
     * Graph a mesh-file model runs through, built in Java, whose {@code scene_model()} node is fed
     * the loaded model; {@code null} for a scene that runs no graph over its model.
     *
     * @return the scene graph, or {@code null}
     */
    public NodeGroup sceneGraph() {
        return null;
    }

    /**
     * Starts a run of the scene graph over {@link #halfEdgeMesh} with the collection's overrides and
     * makes it {@link #graph}. Nothing evaluates until the scene reads an output through
     * {@link #sceneOutput}, which runs only what that output depends on.
     *
     * @throws IllegalArgumentException when an override names no path or port of the graph
     * @return the prepared run
     */
    public NodeGraphRuntime runSceneGraph() {
        NodeGraphRuntime run = new NodeGraphRuntime(sceneGraph());
        run.graphInputs.put(SceneModelNode.BINDING, GeometryBundle.ofMesh(halfEdgeMesh));
        graph = run;
        run.setOverrides(modelCollection.overrides);
        List<String> pulls = declaredPulls();
        if (pulls != null) {
            run.releaseAfterLastReader(pulls);
        }
        return run;
    }

    /**
     * The scene graph outputs this scene reads through {@link #sceneOutput}, so the run can release
     * every other value once its last reader has run; {@code null}, the default, keeps them all.
     *
     * @return {@code path.port} references, or {@code null}
     */
    public List<String> declaredPulls() {
        return null;
    }

    /**
     * An output of the current {@link #graph}, evaluating only what it depends on.
     *
     * @param reference {@code path.port}, e.g. {@code layout.seamless}
     * @throws IllegalStateException when no graph ran or a node fails with a checked exception
     * @return the output's value
     */
    public Object sceneOutput(String reference) {
        if (graph == null) {
            throw new IllegalStateException("no scene graph has run");
        }
        try {
            return graph.pull(reference);
        } catch (RuntimeException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new IllegalStateException(reference + " failed", failure);
        }
    }

    /**
     * Sets, or with a {@code null} value clears, an override on {@link #modelCollection} by path.
     * The key is checked against the graph the given model runs, so a typo fails here and not on
     * the next load.
     *
     * @param key   override key, e.g. {@code layout/field.curvature_bias}
     * @param value the port's value, or {@code null} to clear the key
     * @param model the model the override is meant for, or {@code null} for the current one
     * @throws IllegalArgumentException when the key names no path or port of that graph
     */
    public void setOverride(String key, Object value, ModelChoice model) {
        if (value == null) {
            modelCollection.overrides.remove(key);
            return;
        }
        graphFor(model).validateOverrideKey(key);
        modelCollection.overrides.put(key, value);
    }

    /**
     * The parsed graph a model runs: the model itself when it is a graph, else the scene graph.
     *
     * @param model the model, or {@code null} for the current one
     * @throws IllegalArgumentException when the model runs no graph
     * @return the parsed graph, not executed
     */
    public NodeGraphRuntime graphFor(ModelChoice model) {
        ModelChoice choice = model != null ? model : currentModel();
        if (choice != null && choice.kind == ModelChoice.Kind.DSL) {
            return NodeGraphRuntime.fromResource(choice.path);
        }
        if (sceneGraph() != null) {
            return new NodeGraphRuntime(sceneGraph());
        }
        if (graph != null) {
            return graph;
        }
        throw new IllegalArgumentException("this scene runs no graph over its model");
    }

    /**
     * Steps a float scene override, as a key control nudging a group parameter does.
     *
     * @param key      override key
     * @param delta    amount added to the current value
     * @param floor    smallest value the step may reach
     * @param fallback value before the first step, the parameter's default
     * @return the new value
     */
    public float stepOverride(String key, float delta, float floor, float fallback) {
        float current = modelCollection.overrides.get(key) instanceof Number number
                ? number.floatValue() : fallback;
        float next = Math.max(floor, current + delta);
        modelCollection.overrides.put(key, next);
        return next;
    }

    /**
     * Parses an override value the way the DSL parses a literal: a number is a float, true and
     * false are booleans, anything else is a string.
     *
     * @param text the value as typed
     * @return the literal
     */
    public static Object parseOverrideValue(String text) {
        String trimmed = text.trim();
        if ("true".equalsIgnoreCase(trimmed) || "false".equalsIgnoreCase(trimmed)) {
            return Boolean.parseBoolean(trimmed);
        }
        try {
            return Float.parseFloat(trimmed);
        } catch (NumberFormatException notANumber) {
            return trimmed;
        }
    }

    /**
     * Registers an authored graph for the model menu; subclasses call this from their
     * constructor the way they add {@code ControlHint} rows.
     *
     * @param choice graph of kind DSL, with the literal overrides it runs with, to list and load
     */
    public void registerGraph(ModelChoice choice) {
        graphs.add(choice);
    }

    /**
     * Frame the orbit camera and zoom bounds around {@link #halfEdgeMesh}, shared by the file
     * and graph load paths.
     */
    public void frameLoadedModel() {
        runtime.frameCamera(camera);
        frameMesh(halfEdgeMesh);
    }

    /**
     * Centres the orbit on a mesh and pulls the camera back far enough to frame it, also setting
     * the zoom bounds. A null mesh resets the target to the origin and the default distance.
     *
     * @param target mesh to frame, or {@code null} to reset to the origin
     */
    public void frameMesh(MeshTopology target) {
        if (target != null) {
            meshCenter.set(target.center(new Vector3f()));
        } else {
            meshCenter.set(0f, 0f, 0f);
        }
        camera.setTarget(meshCenter);
        float meshRadius = target != null ? target.radius() : 0f;
        camera.setDistanceBounds(
                Math.max(ZOOM_MIN_FLOOR, meshRadius * ZOOM_MIN_RADIUS_FRACTION),
                Math.max(CAMERA_DISTANCE_MIN, meshRadius * ZOOM_MAX_RADIUS_MUL));
        float orbitDist = target != null
                ? Math.max(CAMERA_DISTANCE_MIN, meshRadius * CAMERA_DISTANCE_RADIUS_MUL)
                : CAMERA_DISTANCE_DEFAULT;
        framedDistance = orbitDist;
        camera.setOrbit(orbitAzimuth, orbitElevation, orbitDist);
    }

    /**
     * Frame the active tool's view, or, for a tool over the 3D view, the whole model from where the
     * camera looks now: the orbit back on the centre at the distance {@link #frameMesh} chose.
     *
     * @return whether the active tool framed its own view
     */
    @Override
    public boolean frameAll() {
        boolean toolFramed = super.frameAll();
        if (!toolFramed) {
            camera.setTarget(meshCenter);
            camera.setOrbit(camera.azimuth, camera.elevation, framedDistance);
        }
        return toolFramed;
    }

    /**
     * Reload without yanking the camera. Saves the orbit orientation and the zoom relative to
     * {@link #framedDistance}, runs {@code reload}, and puts them back if it succeeded, so an
     * unzoomed view frames the new mesh whatever its size. The reload sets the target and bounds.
     *
     * @param reload work that replaces the displayed mesh, reporting whether it succeeded
     * @return whatever {@code reload} reported
     */
    public boolean preserveOrbit(BooleanSupplier reload) {
        float savedAzimuth = camera.azimuth;
        float savedElevation = camera.elevation;
        float savedZoom = camera.distance / framedDistance;
        boolean loaded = reload.getAsBoolean();
        if (loaded) {
            camera.setOrbit(savedAzimuth, savedElevation, savedZoom * framedDistance);
        }
        return loaded;
    }

    /**
     * Re-centres the orbit on a group of dot clouds and pulls the camera in to frame them.
     *
     * @param clouds point clouds to frame together
     */
    public void focusOrbitOn(List<PackedPoints> clouds) {
        Vector3f centroid = new Vector3f();
        float radius = HalfEdgeMeshRuntime.cloudRadius(clouds, centroid);
        camera.setTarget(centroid);
        camera.setDistanceBounds(radius * FOCUS_ORBIT_MIN_MUL,
                Math.max(CAMERA_DISTANCE_MIN, halfEdgeMesh.radius() * CAMERA_DISTANCE_RADIUS_MUL));
        camera.setOrbit(orbitAzimuth, orbitElevation, radius * FOCUS_ORBIT_RADIUS_MUL);
    }

    /**
     * Apply a model switch requested since the last frame, on the render thread, reporting a
     * failure rather than propagating it, and record the outcome in {@link #modelLoads}.
     */
    public void applyPendingModel() {
        if (pendingModel == null) {
            return;
        }
        ModelChoice choice = pendingModel;
        int serial = modelLoads.requestedSerial;
        pendingModel = null;
        long started = System.nanoTime();
        Exception failure = null;
        try {
            loadModelOrGraph(choice);
        } catch (Exception ex) {
            failure = ex;
            reportFailedLoad(choice.path, ex);
        }
        modelLoads.finish(serial, failure, started);
        if (failure == null) {
            Platforms.get().log(String.format(" loaded %s (%.1fs)", choice.path,
                    modelLoads.finishedSeconds));
        }
    }

    /**
     * Log a failed model load with the whole cause chain and its frames: the throwing
     * class and line are the only thing that tells a stale-state failure apart from an
     * unreadable file.
     *
     * @param path the model path that could not be loaded
     * @param ex   the failure
     */
    public void reportFailedLoad(String path, Exception ex) {
        Platforms.get().log(" failed to load " + path + ": " + ex);
        for (Throwable level = ex; level != null; level = level.getCause()) {
            if (level != ex) {
                Platforms.get().log(" caused by: " + level);
            }
            for (StackTraceElement frame : level.getStackTrace()) {
                Platforms.get().log("     at " + frame);
            }
        }
    }

    /**
     * Models this scene can switch between, in display order: the catalog's files followed by
     * the registered graphs.
     *
     * @return the model list (never {@code null}; may be empty)
     */
    public List<ModelChoice> availableModels() {
        List<ModelChoice> choices = new ArrayList<>(modelCatalog.choices);
        choices.addAll(graphs);
        return choices;
    }

    /**
     * The model the scene last opened: the member under {@link #modelCollection}'s cursor.
     *
     * @return the current choice, or {@code null} before the first load
     */
    public ModelChoice currentModel() {
        return modelCollection.current();
    }

    /**
     * Request that the scene load {@code choice} and recompute, applied on the next
     * frame. Render thread only; the switch's serial is {@link ModelLoadLedger#requestedSerial}.
     *
     * @param choice the model to load
     */
    public void requestModelLoad(ModelChoice choice) {
        pendingModel = choice;
        modelLoads.request();
    }

    /**
     * Open a directory of scans as the scene's collection, the overrides carried over: its members
     * replace the model catalog and its manifest is (re)written, so membership is recorded before
     * anything is merged.
     *
     * @param directory choice naming the directory of scans
     */
    public void openCollection(ModelChoice directory) {
        modelCollection = modelCollection.open(directory);
        modelCatalog = ModelCatalog.ofCollection(modelCollection);
        writeCollectionManifest();
    }

    /**
     * Persist the open collection's membership and keep flags. A write failure is logged rather
     * than thrown: a read-only scan directory must not take the scene down mid-frame.
     */
    public void writeCollectionManifest() {
        if (!modelCollection.hasManifest()) {
            return;
        }
        try {
            CollectionManifest.write(modelCollection);
        } catch (IOException ex) {
            Platforms.get().log(" collection manifest write failed for "
                    + modelCollection.manifestPath + ": " + ex.getMessage());
        }
    }

    /**
     * The collection member under the cursor.
     *
     * @return the current member index, or {@code -1} when no collection of scans is open or it is
     *     empty
     */
    public int currentMemberIndex() {
        return modelCollection.hasManifest() ? modelCollection.index() : -1;
    }

    /**
     * Move the collection cursor onto the member that was just loaded and record its size, so the
     * menu can show counts without re-parsing.
     *
     * @param memberPath absolute path of the mesh that was loaded
     * @param vertexCount vertices of the parsed mesh
     * @param triangleCount triangles of the parsed mesh
     */
    public void noteMemberLoaded(String memberPath, int vertexCount, int triangleCount) {
        int member = modelCollection.selectPath(memberPath);
        if (member >= 0) {
            modelCollection.memberVertexCount[member] = vertexCount;
            modelCollection.memberTriangleCount[member] = triangleCount;
        }
    }

    /**
     * Step the collection cursor forward and request that member.
     */
    public void nextMember() {
        loadMember(modelCollection.next());
    }

    /**
     * Step the collection cursor back and request that member.
     */
    public void prevMember() {
        loadMember(modelCollection.prev());
    }

    /**
     * Flip the current member between kept and rejected and rewrite the manifest.
     */
    public void toggleKeepCurrentMember() {
        int member = currentMemberIndex();
        if (member < 0) {
            return;
        }
        modelCollection.memberKeep[member] = !modelCollection.memberKeep[member];
        writeCollectionManifest();
        Platforms.get().log(" " + modelCollection.members[member].displayName
                + (modelCollection.memberKeep[member] ? " kept" : " rejected"));
    }

    /**
     * Request a collection member, ignoring {@code -1} so callers need no empty-collection check.
     *
     * @param member member index to load, or {@code -1} to do nothing
     */
    public void loadMember(int member) {
        if (member >= 0) {
            requestModelLoad(modelCollection.members[member]);
        }
    }

    /**
     * A model scene shows its models besides the view.
     *
     * @param subsystem a scene-held subsystem
     * @return {@link #modelCollection} for {@link Subsystem#MODEL}, else what every scene shows
     */
    @Override
    public Object dataset(Subsystem subsystem) {
        return subsystem == Subsystem.MODEL ? modelCollection : super.dataset(subsystem);
    }

    /**
     * Escape closes an open model menu, else goes to the active tool, else returns to the default
     * tool.
     */
    @Override
    public void escapePressed() {
        if (sceneModelMenu != null && sceneModelMenu.isVisible()) {
            sceneModelMenu.toggle();
        } else if (!activeTool.escapePressed()) {
            switchTool(defaultTool);
        }
    }

    /**
     * The Escape row's text in the controls: close the menu, else the active tool's Esc, else the
     * default tool.
     *
     * @return the description
     */
    public String escapeDescription() {
        String toolEscape = activeTool.escapeDescription();
        return "close menu, else " + (toolEscape.isEmpty() ? "" : toolEscape + ", else ")
                + toolLabel(defaultTool);
    }

    /**
     * The runtime the surface is actually drawn through, which the face-id pick buffer and any
     * overlay live on. Scenes that swap runtimes on a model change override this.
     *
     * @return the live surface runtime, or {@code null} before one is created
     */
    public HalfEdgeMeshRuntime surfaceRuntime() {
        return runtime;
    }

    /**
     * Whether the input layer is moving the camera: the scene's trap reports a camera drag, held
     * still or moving, or a wheel zoom still settling.
     *
     * @return true from a drag's first move until its release, and through a zoom and its settle
     */
    public boolean cameraMoving() {
        return mouse != null && (mouse.isCameraDragging() || mouse.isZooming());
    }

    /**
     * The scene's key controls by section, shown as the ctrl+I menu's Controls section.
     *
     * @return the sections of {@link #controls}
     */
    public List<List<ControlHint>> controls() {
        return controls;
    }

    /**
     * The scene terminal's box, then the model menu's models and controls boxes while it shows.
     *
     * @return the shown panes' boxes
     */
    @Override
    public List<MenuScrollBox> panes() {
        List<MenuScrollBox> panes = super.panes();
        if (sceneModelMenu != null && sceneModelMenu.isVisible()) {
            panes.add(sceneModelMenu.modelsBox);
            panes.add(sceneModelMenu.controlsBox);
        }
        return panes;
    }

    /**
     * Fill the scene's section of {@link #controls}: orbit/scroll, Ctrl+R, M for look, W for
     * wireframe unless already bound, Ctrl+I for the menu and Esc to close it.
     *
     * @param controls the scene's section
     */
    @Override
    public void setControls(List<ControlHint> controls) {
        if (mouse.controller == camera) {
            controls.add(new ControlHint(Keys.DRAG, "orbit the camera"));
            controls.add(new ControlHint(Keys.SCROLL, "zoom"));
        }
        boolean controlRBound = false;
        boolean wireframeBound = false;
        for (List<ControlHint> section : this.controls) {
            for (ControlHint hint : section) {
                controlRBound |= hint.key == Keys.R && hint.controlHeld && !hint.shiftHeld;
                wireframeBound |= (hint.key == Keys.W && !hint.controlHeld && !hint.shiftHeld)
                        || WIREFRAME_ACTION.equals(hint.actionName);
            }
        }
        if (!controlRBound) {
            controls.add(new ControlHint("recentre-orbit", Keys.R, true,
                    "re-centre the orbit on the model", camera::resetTarget));
        }
        if (looks.registered.size() > 1) {
            controls.add(new ControlHint("cycle-look", Keys.M, "cycle the look: "
                    + looks.names() + " (now " + looks.picked.id + ")", this::cycleLook));
        }
        if (!wireframeBound) {
            controls.add(new ControlHint(WIREFRAME_ACTION, Keys.W, "toggle wireframe", this::toggleWireframe));
        }
        controls.add(new ControlHint(SAVE_VIEW_ACTION, Keys.P, true,
                "save the view: PNG under tmp/screenshots, clipboard, camera and parts on screen",
                () -> requestedView = new ViewCapture(this, 0, 0)));
        controls.add(new ControlHint("toggle-menu", Keys.I, true, "menu", () -> sceneModelMenu.toggle()));
        controls.add(new ControlHint("escape", Keys.ESCAPE, escapeDescription(), this::escapePressed));
        super.setControls(controls);
    }

    /** Toggle the wireframe edge overlay on the active surface runtime. */
    public void toggleWireframe() {
        wireframe = !wireframe;
        HalfEdgeMeshRuntime surface = surfaceRuntime();
        if (surface != null) {
            surface.setWireframe(wireframe);
        }
        Platforms.get().log("[wireframe] " + (wireframe ? "on" : "off"));
    }

    /** Pick the next registered look. */
    private void cycleLook() {
        setLook(looks.next().id, headlight);
        refreshControls();
    }

    @Override
    public void activate(boolean state) {
        super.activate(state);
        if (!state) {
            disposeRuntime();
        }
    }

    @Override
    public void shutdown() {
        disposeRuntime();
        super.shutdown();
    }

    private void disposeRuntime() {
        if (runtime != null) {
            runtime.dispose();
            runtime = null;
        }
    }
}
