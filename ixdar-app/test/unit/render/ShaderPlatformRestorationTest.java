package unit.render;

import static org.junit.jupiter.api.Assertions.assertSame;

import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import ixdar.graphics.cameras.Camera2D;
import ixdar.graphics.render.sdf.SdfCircle;
import ixdar.platform.Platform;
import ixdar.platform.Platforms;
import ixdar.platform.gl.Gl;
import ixdar.platform.gl.IxBuffer;
import ixdar.platform.gl.headless.HeadlessPlatform;
import ixdar.scenes.Scene;
import unit.GlStandIn;

/** Cached shaders must allocate lazy buffers on the active platform. */
class ShaderPlatformRestorationTest {

    private static final Vector2f CENTER = new Vector2f(100f, 50f);

    private static final float RADIUS = 10f;

    @Test
    void drawCachedCircleAfterRestoringPlatform() {
        Platform suitePlatform = Platforms.get();
        Gl suiteGl = Platforms.gl();
        Gl gl = GlStandIn.create();
        try {
            Platforms.init(new HeadlessPlatform() {
                @Override
                public IxBuffer allocateFloats(int capacity) {
                    assertSame(this, Platforms.get());
                    return super.allocateFloats(capacity);
                }
            }, gl);
            SdfCircle circle = new SdfCircle();
            Platforms.init(suitePlatform, gl);
            assertSame(circle.shader, new SdfCircle().shader);
            Camera2D camera = new Camera2D(1, 1, 1f, 0, 0, null);
            camera.resetZIndex();
            circle.draw(CENTER, RADIUS, Scene.activePalette().text, camera);
        } finally {
            Platforms.init(suitePlatform, suiteGl);
        }
    }
}
