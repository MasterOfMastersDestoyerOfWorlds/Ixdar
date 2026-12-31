package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;


import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ixdar.gui.ui.menu.MenuBox;
import ixdar.platform.Platforms;
import ixdar.platform.gl.GL;
import ixdar.platform.Platform;
import ixdar.platform.input.Keys;
import ixdar.scenes.Scene;
import ixdar.scenes.mesh.MeshNodeViewerScene;
import ixdar.scenes.model.ModelScene;
import ixdar.scenes.ring.RingScene;
import unit.GlStandIn;
import ixdar.platform.gl.headless.HeadlessPlatform;

/**
 * Orbit leaves framing to F and exposes the scene shortcuts in both model viewers.
 */
class ModelSceneDefaultToolTest {

    private static final float ZOOMED_OUT = 12f;

    private static final float EXACT = 0f;

    private Platform suitePlatform;

    private GL suiteGl;

    private boolean suiteMenuVisible;

    /**
     * The headless desktop platform, paired with a GL that does nothing.
     */
    @BeforeEach
    void installStandIns() {
        suitePlatform = Platforms.get();
        suiteGl = Platforms.gl();
        suiteMenuVisible = MenuBox.menuVisible;
        Platforms.init(new HeadlessPlatform(), GlStandIn.create());
    }

    /**
     * Put the suite's platform back.
     */
    @AfterEach
    void restoreSuitePlatform() {
        Platforms.init(suitePlatform, suiteGl);
        MenuBox.menuVisible = suiteMenuVisible;
    }

    @Test
    void orbitKeepsZoomOnDoubleClickAndListsFrameAndWireframe() {
        for (ModelScene scene : new ModelScene[] { new MeshNodeViewerScene(), new RingScene() }) {
            String sceneId = scene.getClass().getSimpleName();
            scene.initPoints();
            scene.setTools();
            scene.switchTool(scene.defaultTool);
            scene.initInput();
            assertSame(scene.orbitTool, scene.activeTool, sceneId + ": the orbit tool is active");
            scene.refreshControls();
            scene.camera.setOrbit(scene.camera.azimuth, scene.camera.elevation, ZOOMED_OUT);
            assertNotEquals(scene.framedDistance, scene.camera.distance, EXACT,
                    sceneId + ": zoomed away from the framed distance");
            for (int click = 0; click < 2; click++) {
                assertFalse(scene.activeTool.onPress(0f, 0f, 0), sceneId + ": the drag is the camera's");
                assertFalse(scene.activeTool.onRelease(0f, 0f, true), sceneId + ": the overlay links get it too");
            }
            assertEquals(ZOOMED_OUT, scene.camera.distance, EXACT, sceneId);
            String bar = String.join(" ", scene.toolbarPane.rows().plainLines());
            assertFalse(bar.contains(Keys.DOUBLE_CLICK.label), bar);
            for (Keys key : new Keys[] { Keys.F, Keys.W }) {
                var hint = scene.controls.get(Scene.SCENE_SECTION).stream()
                        .filter(row -> row.matches(key.keyCode, 0)).findFirst().orElseThrow();
                assertTrue(bar.contains(hint.glyphLabel() + (key.glyph == 0 ? ": " : " ") + hint.description), bar);
                hint.action.perform();
            }
            assertEquals(scene.framedDistance, scene.camera.distance, EXACT, sceneId);
            assertTrue(scene.wireframe, sceneId);
        }
    }
}
