package ixdar.tools.orbit;

import java.util.List;

import ixdar.annotations.tool.ToolAnnotation;
import ixdar.platform.input.Keys;
import ixdar.scenes.model.ModelScene;
import ixdar.tools.ControlHint;
import ixdar.tools.Tool;

/**
 * The look-only tool every model scene opens with: the mouse orbits, pans and zooms the camera
 * and nothing else, so nothing a scene's other tools edit can change while it is active.
 */
@ToolAnnotation(id = OrbitTool.TOOL_NAME)
public final class OrbitTool extends Tool {

    public static final String TOOL_NAME = "orbit";

    /** Scene whose camera the mouse drives. */
    public final ModelScene scene;

    /**
     * Binds the tool to its scene.
     *
     * @param scene the scene whose camera the mouse drives
     */
    public OrbitTool(ModelScene scene) {
        this.scene = scene;
    }

    @Override
    public String toolName() {
        return TOOL_NAME;
    }

    @Override
    public String desc() {
        return "Look around the model: orbit, pan and zoom the camera without editing anything";
    }

    /** Leave every drag to the camera; the tool takes no press, so only its clicks are read. */
    @Override
    public void activate() {
    }

    /** Nothing to hand back: the tool holds no press and edits nothing. */
    @Override
    public void deactivate() {
    }

    /** Nothing runs per frame; the camera moves through the orbit mouse directly. */
    @Override
    public void perFrame() {
    }

    /**
     * Shift+drag pans while the mouse orbits the camera.
     *
     * @param controls the scene's control list, after the tool switches
     */
    @Override
    public void addControls(List<ControlHint> controls) {
        if (scene.mouse.controller == scene.camera) {
            controls.add(new ControlHint(Keys.DRAG, false, true, "pan the camera"));
        }
    }
}
