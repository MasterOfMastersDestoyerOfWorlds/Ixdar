package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;


import java.util.List;
import java.util.function.Function;

import ixdar.graphics.render.model.SurfaceLook;
import ixdar.tools.ControlHint;
import ixdar.tools.Tool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ixdar.gui.ui.menu.MenuBox;
import ixdar.platform.Platforms;
import ixdar.platform.gl.Gl;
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

    private Gl suiteGl;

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
    void activeToolsContributeLooksInOrderAndReleaseThemOnExit() {
        var scene = new MeshNodeViewerScene();
        scene.initPoints();
        scene.setTools();
        scene.switchTool(scene.defaultTool);
        var clay = scene.looks.named("clay");
        scene.looks.picked = clay;
        int count = scene.looks.registered.size();
        Function<SurfaceLook, Tool> preview = look -> new Tool() {
            @Override
            public String toolName() {
                return look.id;
            }

            @Override
            public void activate() {
            }

            @Override
            public void deactivate() {
            }

            @Override
            public void addControls(List<ControlHint> controls) {
            }

            @Override
            public void addLooks(List<SurfaceLook> looks) {
                looks.add(look);
            }
        };
        var parentLook = new SurfaceLook("parent", "tool look", SurfaceLook.Colour.CLAY, SurfaceLook.Light.CLAY, null);
        var childLook = new SurfaceLook("child", "subtool look", SurfaceLook.Colour.CLAY, SurfaceLook.Light.CLAY, null);
        var parent = preview.apply(parentLook);
        var child = preview.apply(childLook);
        parent.subTools.add(child);
        scene.switchTool(parent);
        assertEquals(count + 1, scene.looks.registered.size());
        parent.switchSubTool(child);
        scene.refreshControls();
        scene.refreshControls();
        assertEquals(List.of(parentLook, childLook), scene.looks.registered.subList(count, count + 2));
        assertEquals(count + 2, scene.looks.registered.size());
        scene.looks.picked = childLook;
        parent.switchSubTool(null);
        scene.refreshControls();
        assertSame(clay, scene.looks.picked);
        assertSame(parentLook, scene.looks.registered.getLast());
        scene.switchTool(scene.defaultTool);
        assertEquals(count, scene.looks.registered.size());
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
