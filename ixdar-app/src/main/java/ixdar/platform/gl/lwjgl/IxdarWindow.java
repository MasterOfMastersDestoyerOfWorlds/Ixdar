package ixdar.platform.gl.lwjgl;

import static org.lwjgl.glfw.Callbacks.glfwFreeCallbacks;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetPrimaryMonitor;
import static org.lwjgl.glfw.GLFW.glfwGetVideoMode;
import static org.lwjgl.glfw.GLFW.glfwGetWindowSize;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwMakeContextCurrent;
import static org.lwjgl.glfw.GLFW.glfwSetErrorCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowIcon;
import static org.lwjgl.glfw.GLFW.glfwSetWindowPos;
import static org.lwjgl.glfw.GLFW.glfwSetWindowShouldClose;
import static org.lwjgl.glfw.GLFW.glfwSetWindowSizeCallback;
import static org.lwjgl.glfw.GLFW.glfwSwapBuffers;
import static org.lwjgl.glfw.GLFW.glfwSwapInterval;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.NULL;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.function.Supplier;

import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;

import ixdar.annotations.scene.SceneDrawable;
import ixdar.canvas.LaunchProfiler;
import ixdar.numeric.sparse.chol.CholeskyBackend;
import ixdar.platform.Clock;
import ixdar.platform.LaunchProperties;
import ixdar.platform.Platforms;
import ixdar.platform.gl.headless.HeadlessPlatform;
import ixdar.scenes.CanvasSceneMap;
import ixdar.scenes.Scene;

public class IxdarWindow {
    public static final String CANVAS3D_NOT_FOUND_FOR = "Scene not found for ";
    public static final int DEFAULT_WINDOW_SIZE = 750;
    public static final int ICON_CHANNEL_COUNT = 4;
    public static final int POLL_INTERVAL_MS = 20;

    public static final int HEADLESS_DEFAULT_SIZE = 1024;

    public static final float HEADLESS_DEFAULT_DISPLAY_SCALE = 1.25f;

    public static final int HEADLESS_PLATFORM_ID = 1;

    public static float startTime;

    public static long window;

    /**
     * Id of the scene the window shows, which ui-state reports; set from {@code args[0]} at
     * startup, and by the snapshot entry point per scene it opens.
     */
    public static String canvasId;

    private static final String FATAL_PREFIX = "Exception in thread \"main\" ";
    private static volatile Scene canvas;
    private LwjglPlatform desktop;

    /**
     * Start the selected scene with a visible or offscreen GLFW window.
     *
     * @param args optional scene identifier
     */
    public static void main(String[] args) {
        canvasId = args.length == 0 ? "ixdar" : args[0];
        startTime = Clock.time();
        LaunchProfiler.startUnlessAttached();
        IxdarWindow launcher = new IxdarWindow();
        try {
            if (LaunchProperties.headless()) {
                launcher.runHeadless();
            } else {
                launcher.runGLFW();
            }
        } catch (Throwable failure) {
            System.err.print(FATAL_PREFIX);
            failure.printStackTrace();
            System.out.flush();
            System.err.flush();
            System.exit(1);
        }
    }

    /**
     * Run the selected scene off screen, its framebuffer {@link LaunchProperties#headlessScale} times
     * its window as on a scaled desktop, until the automation {@code /shutdown} endpoint exits.
     *
     * <p>the headless backend still opens a hidden GLFW window, so a graphical session must exist.
     *
     * @throws RuntimeException when no scene is registered for the requested canvas id
     */
    public void runHeadless() {
        int size = installHeadlessPlatform();
        Supplier<? extends SceneDrawable> sceneSupplier = CanvasSceneMap.MAP.get(canvasId);
        if (sceneSupplier == null) {
            throw new RuntimeException(CANVAS3D_NOT_FOUND_FOR + canvasId);
        }
        canvas = (Scene) sceneSupplier.get();
        canvas.sceneId = canvasId;
        canvas.show();
        System.out.println("[headless] scene '" + canvasId + "' ready at " + size + "x" + size
                + "; automation server up, screenshot with `ixdar-cli screenshot`");

        try {
            while (true) {
                canvas = canvas.paintFrame();
                if (Clock.framesRendered() == 1) {
                    System.out.println("Time to First Paint: " + (Clock.time() - startTime));
                }
                Thread.sleep(POLL_INTERVAL_MS);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Install the off-screen platform every headless run draws through: a hidden window
     * {@link LaunchProperties#headlessSize} pixels square, its framebuffer
     * {@link LaunchProperties#headlessScale} times that, with depth testing on and the native Cholesky
     * backend loading.
     *
     * @return the window size, in window pixels
     */
    public static int installHeadlessPlatform() {
        int size = LaunchProperties.headlessSize(HEADLESS_DEFAULT_SIZE);
        float scale = LaunchProperties.headlessScale(HEADLESS_DEFAULT_DISPLAY_SCALE);
        HeadlessPlatform platform = new HeadlessPlatform(size, size, scale);
        platform.setPlatformID(HEADLESS_PLATFORM_ID);
        LwjglGl gl = platform.getGL();
        gl.setPlatformID(HEADLESS_PLATFORM_ID);
        Platforms.init(platform, gl);
        CholeskyBackend.preloadAsync();
        gl.enable(gl.DEPTH_TEST());
        return size;
    }

    /**
     * Run the full GLFW lifecycle: initialize, drive the render/poll loop, then
     * tear down callbacks, the window, GLFW itself, and the error callback.
     *
     * @throws UnsupportedEncodingException when initializing the scene
     * @throws IOException when initializing the scene
     * @throws IllegalStateException when GLFW cannot initialize
     * @throws RuntimeException if the window or scene cannot be created
     * @throws InterruptedException if the polling thread is interrupted
     */
    public void runGLFW() throws UnsupportedEncodingException, IOException, InterruptedException {

        GLFWErrorCallback.createPrint(System.err).set();

        if (!glfwInit())
            throw new IllegalStateException("Unable to initialize GLFW");
        LwjglGl.configureWindow(true);
        System.out.println("glfw init Time: " + (Clock.time() - startTime));
        window = glfwCreateWindow(DEFAULT_WINDOW_SIZE, DEFAULT_WINDOW_SIZE, "Ixdar", 0, 0);
        if (window == 0)
            throw new RuntimeException("Failed to create the GLFW window");

        System.out.println("Window Create Time: " + (Clock.time() - startTime));
        desktop = new LwjglPlatform(window);
        Platforms.init(desktop, new LwjglGl());
        CholeskyBackend.preloadAsync();

        glfwSetWindowSizeCallback(window, (long windowID, int width, int height) -> {
            desktop.resizeFramebuffer(width, height);
            canvas.changedSize = true;
        });
        IntBuffer w = BufferUtils.createIntBuffer(1);
        IntBuffer h = BufferUtils.createIntBuffer(1);
        IntBuffer channels = BufferUtils.createIntBuffer(1);
        String filePath = "res/decalSmall.png";
        ByteBuffer icon = null;
        try (var resource = Platforms.files().resource(filePath)) {
            if (resource != null) {
                byte[] bytes = resource.readAllBytes();
                if (bytes.length > 0) {
                    ByteBuffer encoded = BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();
                    icon = STBImage.stbi_load_from_memory(encoded, w, h, channels, ICON_CHANNEL_COUNT);
                }
            }
        } catch (IOException unreadable) {
            filePath += " (" + unreadable.getMessage() + ")";
        }
        if (icon != null && w.get(0) > 0 && h.get(0) > 0) {
            GLFWImage.Buffer gb = GLFWImage.create(1);
            int width = w.get(0);
            int height = h.get(0);
            GLFWImage iconGI = GLFWImage.create().set(width, height, icon);
            gb.put(0, iconGI);
            glfwSetWindowIcon(window, gb);
        } else {
            System.out.println("[IxdarWindow] Icon load failed, continuing without window icon: " + filePath);
        }

        if (icon != null) {
            STBImage.stbi_image_free(icon);
        }
        try (MemoryStack stack = stackPush()) {
            IntBuffer pWidth = stack.mallocInt(1);
            IntBuffer pHeight = stack.mallocInt(1);
            glfwGetWindowSize(window, pWidth, pHeight);
            desktop.resizeFramebuffer(pWidth.get(0), pHeight.get(0));
            long monitor = glfwGetPrimaryMonitor();
            if (monitor != 0) {
                GLFWVidMode vidmode = glfwGetVideoMode(monitor);
                if (vidmode != null) {
                    glfwSetWindowPos(
                            window,
                            (vidmode.width() / 2 - pWidth.get(0)) / 2,
                            (vidmode.height() - pHeight.get(0)) / 2);
                }
            }
        }
        glfwMakeContextCurrent(window);
        Platforms.gl().createCapabilities();
        glfwSwapInterval(1);

        System.out.println("Window Time: " + (Clock.time() - startTime));

        Supplier<? extends SceneDrawable> cs = CanvasSceneMap.MAP.get(canvasId);
        if (cs == null) {
            Platforms.get().log(CANVAS3D_NOT_FOUND_FOR + canvasId);
            throw new RuntimeException(CANVAS3D_NOT_FOUND_FOR + canvasId);
        }
        canvas = (Scene) cs.get();
        canvas.sceneId = canvasId;
        canvas.show();
        try {
            glfwMakeContextCurrent(NULL);
            Thread renderThread = new Thread(() -> {
                glfwMakeContextCurrent(window);
                GL.createCapabilities();
                while (!glfwWindowShouldClose(window)) {
                    Platforms.get().processInputQueue();
                    canvas = canvas.paintFrame();
                    glfwSwapBuffers(window);
                    if (Clock.framesRendered() == 1) {
                        System.out.println("Time to First Paint: " + (Clock.time() - startTime));
                    }
                }
            });
            renderThread.start();
            while (!glfwWindowShouldClose(window)) {
                desktop.pollEvents();
                Thread.sleep(POLL_INTERVAL_MS);
            }
            renderThread.join();
            if (canvas != null) {
                canvas.shutdown();
            }
        } finally {
            desktop.close();
        }

        glfwFreeCallbacks(window);
        glfwDestroyWindow(window);

        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }

    /**
     * Canvas id selected at startup (drives {@link CanvasSceneMap} lookup).
     *
     * @return the active canvas id
     */
    public static String getCanvasId() {
        return canvasId;
    }

    /**
     * Ask GLFW to close the window on the next poll; no-op if no window exists.
     */
    public static void requestClose() {
        if (window != 0) {
            glfwSetWindowShouldClose(window, true);
        }
    }

}
