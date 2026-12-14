package ixdar.platform.gl.headless;

import ixdar.platform.AutomationBackend;
import ixdar.platform.gl.lwjgl.LwjglGL;
import ixdar.platform.gl.lwjgl.LwjglPlatform;

/**
 * The desktop platform with no window: every capability is {@link LwjglPlatform}'s own; only the
 * window's sizes, the input callbacks, the cursor and the automation server differ. It opens nothing
 * until a headless run asks for its offscreen {@link #getGL}; unit tests pair it with a stand-in GL.
 */
public class HeadlessPlatform extends LwjglPlatform {
    public static final int DEFAULT_WIDTH = 800;
    public static final int DEFAULT_HEIGHT = 600;

    /**
     * Whether scenes are driven through the automation server: on once the headless run opens its
     * GL, off in a unit test so it never opens a port.
     */
    public boolean servesAutomation;

    private final int windowWidth;
    private final int windowHeight;
    private LwjglGL offscreenGl;

    /** An 800 by 600 headless platform whose framebuffer is the size of its window. */
    public HeadlessPlatform() {
        this(DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }

    /**
     * A headless platform whose framebuffer is the size of its window.
     *
     * @param width  window and framebuffer width in pixels
     * @param height window and framebuffer height in pixels
     */
    public HeadlessPlatform(int width, int height) {
        this(width, height, 1f);
    }

    /**
     * A {@code width x height} window whose framebuffer is {@code scale} times larger, as a desktop
     * at that display scale gives one.
     *
     * @param width  window width in pixels
     * @param height window height in pixels
     * @param scale  framebuffer pixels per window pixel
     */
    public HeadlessPlatform(int width, int height, float scale) {
        super(0L);
        this.windowWidth = width;
        this.windowHeight = height;
        setFrameBufferSize(Math.round(width * scale), Math.round(height * scale));
    }

    /**
     * The window width given at construction.
     *
     * @return logical window width in pixels
     */
    @Override
    public int getWindowWidth() {
        return windowWidth;
    }

    /**
     * The window height given at construction.
     *
     * @return logical window height in pixels
     */
    @Override
    public int getWindowHeight() {
        return windowHeight;
    }

    /**
     * Nothing: there is no window to deliver keys; automation calls the handlers directly.
     *
     * @param callback ignored
     */
    @Override
    public void setKeyCallback(KeyCallback callback) {
    }

    /**
     * Nothing: there is no window to deliver typed text.
     *
     * @param callback ignored
     */
    @Override
    public void setCharCallback(CharCallback callback) {
    }

    /**
     * Nothing: there is no window to deliver cursor moves.
     *
     * @param callback ignored
     */
    @Override
    public void setCursorPosCallback(CursorPosCallback callback) {
    }

    /**
     * Nothing: there is no window to deliver mouse buttons.
     *
     * @param callback ignored
     */
    @Override
    public void setMouseButtonCallback(MouseButtonCallback callback) {
    }

    /**
     * Nothing: there is no window to deliver scrolls.
     *
     * @param callback ignored
     */
    @Override
    public void setScrollCallback(ScrollCallback callback) {
    }

    /**
     * Nothing: there is no window cursor to hide or capture.
     *
     * @param mode ignored
     */
    @Override
    public void setCursorMode(CursorMode mode) {
    }

    /**
     * A hidden window's offscreen context the size of the framebuffer, made on the first call, which
     * also turns {@link #servesAutomation} on: only a headless run asks; tests pass a stand-in GL.
     *
     * @return the offscreen GL
     */
    @Override
    public LwjglGL getGL() {
        if (offscreenGl == null) {
            offscreenGl = new LwjglGL(getFrameBufferWidth(), getFrameBufferHeight());
            servesAutomation = true;
        }
        return offscreenGl;
    }

    /**
     * The desktop's automation runtime while {@link #servesAutomation}, else none.
     *
     * @return the automation runtime, or {@code null} when this platform serves none
     */
    @Override
    public AutomationBackend automation() {
        return servesAutomation ? super.automation() : null;
    }
}
