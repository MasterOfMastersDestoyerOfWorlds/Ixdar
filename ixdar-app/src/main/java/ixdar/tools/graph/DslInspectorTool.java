package ixdar.tools.graph;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import ixdar.annotations.tool.ToolAnnotation;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.graphics.cameras.Camera3D;
import ixdar.graphics.render.model.QuadLayoutOverlay;
import ixdar.graphics.render.model.SurfaceLook;
import ixdar.graphics.render.color.Palettes;
import ixdar.platform.Platforms;
import ixdar.gui.ui.text.HyperString;
import ixdar.nodegraph.nodes.curve.ProfileLoftNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.platform.input.Keys;
import ixdar.scenes.model.ModelScene;
import ixdar.tools.ControlHint;
import ixdar.tools.Tool;

/** Inspect the mesh outputs of a DSL and their construction curves without editing the graph. */
@ToolAnnotation(id = DslInspectorTool.NAME)
public final class DslInspectorTool extends Tool {
    public static final String NAME = "dsl-inspector";
    private static final String FINAL_MESH = "Final mesh";
    public final ModelScene scene;
    /** Construction layers shown together in each step of the C cycle. */
    public enum Construction {
        NETWORK, SECTIONS, RAILS, PATCHES, POINTS, OFF
    }

    public Construction construction = Construction.NETWORK;
    private QuadLayoutOverlay loft;
    private final List<SurfaceLook> diagnostics = List.of(
            new SurfaceLook("reflection-stripes", "reflection stripes", Palettes.PAPER, camera -> loft.drawQuality(camera, 1)),
            new SurfaceLook("relative-curvature", "relative curvature", Palettes.PAPER, camera -> loft.drawQuality(camera, 2)),
            new SurfaceLook("seam-angles", "mesh seam angles", Palettes.PAPER, camera -> loft.drawQuality(camera, 3)),
            new SurfaceLook("patch-distortion", "patch distortion", Palettes.PAPER, camera -> loft.drawQuality(camera, 4)));
    private final List<GeometryBundle> stages = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private NodeGraphRuntime source;
    private GeometryBundle original;
    private GeometryBundle displayed;
    private int index;
    private int direction;
    private final Vector3f finalTarget = new Vector3f();
    private float finalDistance;

    /**
     * Bind to the viewer that owns the displayed mesh.
     * @param scene viewer whose camera and model are being inspected
     */
    public DslInspectorTool(ModelScene scene) {
        this.scene = scene;
    }

    @Override
    public void addLooks(List<SurfaceLook> looks) {
        if (loft != null && loft.hasQualitySurface()) {
            looks.addAll(diagnostics);
        }
    }

    @Override
    public void drawSurfaceOverlay() {
        if (loft == null || !loft.hasQualitySurface()) {
            return;
        }
        loft.showLoftPoints = construction == Construction.NETWORK || construction == Construction.POINTS;
        loft.showLoftSections = construction == Construction.NETWORK || construction == Construction.SECTIONS;
        loft.showLoftRails = construction == Construction.NETWORK || construction == Construction.RAILS;
        loft.showLayoutPatches = construction == Construction.PATCHES && !diagnostics.contains(scene.looks.shown());
        loft.showLayoutBoundaries = construction == Construction.PATCHES;
        var gl = Platforms.gl();
        gl.depthMask(false);
        try {
            gl.polygonOffset(0f, 0f);
            loft.renderOverlays(scene.camera);
        } finally {
            gl.polygonOffset(0f, 1f);
            gl.depthMask(true);
        }
    }

    @Override
    public String toolName() {
        return NAME;
    }

    @Override
    public String desc() {
        return "Inspect DSL mesh stages, profile points, sections, rails and patches";
    }

    @Override
    public void activate() {
        source = scene.graph;
        original = scene.shownBundle();
        stages.clear();
        labels.clear();
        index = 0;
        direction = 0;
        lastRow = FINAL_MESH;
        lastError = "";
    }

    @Override
    public void deactivate() {
        if (source == scene.graph && original != null && index < stages.size() && scene.shownBundle() == stages.get(index)) {
            selectStage(stages.size());
        }
        stages.clear();
        labels.clear();
        if (loft != null) {
            loft.dispose();
            loft = null;
        }
        displayed = null;
        original = null;
        source = null;
    }

    @Override
    public void updateView() {
        if (source != scene.graph || scene.shownBundle() != (index < stages.size() ? stages.get(index) : original)) {
            activate();
        }
        if (direction != 0) {
            int step = direction;
            direction = 0;
            if (source == null || original == null) {
                lastError = "Open a DSL mesh to inspect construction";
                return;
            }
            if (stages.isEmpty()) {
                var run = new NodeGraphRuntime(source.program, source.groups);
                run.folder = source.folder;
                run.graphInputs.putAll(source.graphInputs);
                try {
                    run.executeGraphResult(run.lastId(), NodeGraphRuntime.GEOMETRY, source.overrides);
                } catch (Exception failure) {
                    lastError = failure.getMessage();
                    return;
                }
                for (var record : run.topLevelStatements()) {
                    if (record.nodeAssignmentId().equals(run.lastId())) {
                        continue;
                    }
                    for (var output : record.getOutputsSnapshot().entrySet()) {
                        if (output.getValue() instanceof GeometryBundle bundle && bundle.mesh() != null && bundle.mesh().faceCount() > 0) {
                            stages.add(bundle);
                            labels.add(record.nodeAssignmentId() + "." + output.getKey());
                        }
                    }
                }
                index = stages.size();
            }
            if (stages.isEmpty()) {
                lastError = "No intermediate mesh outputs";
                return;
            }
            selectStage(Math.floorMod(index + step, stages.size() + 1));
        }
        var bundle = scene.shownBundle();
        if (displayed == bundle) {
            return;
        }
        displayed = bundle;
        if (loft != null) {
            loft.clearMeshState();
        }
        if (bundle != null && bundle.mesh() != null && bundle.slots().containsKey(ProfileLoftNode.PATCH_NETWORK)) {
            if (loft == null) {
                loft = new QuadLayoutOverlay() {
                    @Override
                    public void updateProjection(Camera3D camera) {
                        scene.surfaceRuntime().updateProjection(camera);
                    }
                };
            }
            loft.setLoftSurfaces(bundle);
        }
        scene.refreshControls();
    }

    /**
     * Display a cached mesh output with its own bounds, retaining the final model's camera.
     * @param stage zero-based output index, with the final model following the intermediate outputs
     */
    private void selectStage(int stage) {
        boolean end = stage == stages.size();
        GeometryBundle bundle = end ? original : stages.get(stage);
        if (index == stages.size()) {
            finalTarget.set(scene.camera.orbitTarget);
            finalDistance = scene.camera.distance;
        }
        index = stage;
        float azimuth = scene.camera.azimuth;
        float elevation = scene.camera.elevation;
        scene.showGraphOutput(bundle, end ? scene.graph : null);
        scene.frameMesh(bundle.mesh());
        if (end) {
            scene.camera.moveTarget(finalTarget);
        } else {
            double halfAngle = Math.toRadians(scene.camera.fov) / 2;
            double aspect = scene.camera2D.getWidth() / (double) Math.max(1, scene.camera2D.getHeight());
            double fitAngle = Math.atan(Math.tan(halfAngle) * Math.min(aspect, 1));
            scene.framedDistance = Math.max(scene.framedDistance, (float) (bundle.mesh().radius() / Math.sin(fitAngle)));
        }
        scene.camera.setOrbit(azimuth, elevation, end ? finalDistance : scene.framedDistance);
        lastRow = end ? FINAL_MESH : labels.get(index);
        lastError = "";
        scene.refreshControls();
    }

    @Override
    public HyperString info() {
        HyperString text = new HyperString();
        text.addWord(lastError.isEmpty() ? lastRow : lastError);
        return text;
    }

    @Override
    public void addControls(List<ControlHint> controls) {
        if (loft != null && loft.hasQualitySurface()) {
            controls.add(new ControlHint("cycle-construction", Keys.C, "cycle construction (" + construction + ")", () -> {
                Construction[] modes = Construction.values();
                construction = modes[(construction.ordinal() + 1) % modes.length];
                scene.refreshControls();
            }));
        }
        if (scene.graph == null) {
            return;
        }
        String current = index < labels.size() ? labels.get(index) : FINAL_MESH;
        controls.add(new ControlHint("previous-mesh-stage", Keys.LEFT, "previous DSL mesh output (" + current + ")", () -> direction = -1));
        if (index < stages.size()) {
            controls.add(new ControlHint("final-mesh-stage", Keys.BACKSPACE, "return to final mesh", () -> selectStage(stages.size())));
        }
        controls.add(new ControlHint("next-mesh-stage", Keys.RIGHT, "next DSL mesh output", () -> direction = 1));
    }

    @Override
    public boolean escapePressed() {
        scene.switchTool(scene.defaultTool);
        return true;
    }

    @Override
    public String escapeDescription() {
        return "return to the final mesh and orbit";
    }
}
