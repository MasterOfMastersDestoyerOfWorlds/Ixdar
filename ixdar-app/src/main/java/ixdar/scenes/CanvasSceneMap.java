package ixdar.scenes;

import java.io.IOException;
import java.util.Map;
import java.util.function.Supplier;

import ixdar.annotations.scene.SceneRegistry_Scenes;
import ixdar.annotations.scene.SceneDrawable;
import ixdar.gui.terminal.TerminalParseException;
import ixdar.scenes.main.MainScene;
import ixdar.scenes.menu.MenuScene;
import ixdar.scenes.mesh.MeshNodeViewerScene;

public class CanvasSceneMap {

    public static final Map<String, Supplier<? extends SceneDrawable>> MAP;

    static {

        MAP = SceneRegistry_Scenes.MAP;
        MAP.put("ixdar-canvas", () -> {
            try {
                return new MainScene("djbouti", new MenuScene());
            } catch (TerminalParseException | IOException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * Resolve canvas attributes before falling back to the registered scene.
     * @param id canvas id
     * @param obj optional OBJ resource
     * @param dsl optional graph resource
     * @param node graph output node
     * @param port graph output port
     * @return configured scene
     * @throws IllegalArgumentException for an unknown canvas id
     */
    public static Scene create(String id, String obj, String dsl, String node, String port) {
        if (obj != null && !obj.isEmpty()) {
            return MeshNodeViewerScene.forObj(obj);
        }
        if (dsl != null && !dsl.isEmpty()) {
            return new MeshNodeViewerScene(dsl, node == null || node.isEmpty() ? "output" : node,
                    port == null || port.isEmpty() ? "geometry" : port);
        }
        Supplier<? extends SceneDrawable> factory = MAP.get(id);
        if (factory == null) {
            throw new IllegalArgumentException("Scene not found for " + id);
        }
        return (Scene) factory.get();
    }
}
