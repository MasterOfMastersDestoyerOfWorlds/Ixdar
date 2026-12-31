package ixdar.platform;

import java.util.HashMap;

import ixdar.platform.file.LocalFiles;
import ixdar.platform.file.PlatformFiles;
import ixdar.platform.gl.Gl;

public final class Platforms {
    public static final String PLATFORM_NOT_INITIALIZED = "Platform not initialized";

    private static Platform instance;

    private static Gl glInstance;
    private static HashMap<Integer, Platform> platformMap = new HashMap<>();
    private static HashMap<Integer, Gl> glMap = new HashMap<>();

    private Platforms() {
    }

    /**
     * Command-line tools run without a graphics context. Once initialized, use the current canvas.
     * @return the current file backend, or local storage before JVM window initialization
     */
    public static PlatformFiles files() {
        if (instance != null) {
            return instance.files();
        }
        return Compat.browserBuild() ? PlatformFiles.BUNDLED : LocalFiles.INSTANCE;
    }

    /**
     * Register {@code platform} + {@code gl} under the GL's platform ID and make
     * them current. Used at startup so subsequent {@link #get()}/{@link #gl()}
     * calls resolve to this pairing.
     *
     * @param platform windowing / OS adapter to register
     * @param gl       GL backend providing the platform ID; both sides are stamped
     *                 with that ID
     */
    public static void init(Platform platform, Gl gl) {
        instance = platform;
        glInstance = gl;
        int p = gl.getPlatformID();
        platform.setPlatformID(p);
        gl.setPlatformID(p);
        platformMap.put(p, platform);
        glMap.put(p, gl);
    }

    /**
     * Switch the current platform/GL pair to a previously registered one (web
     * supports multiple canvases; this picks which one input/render calls bind to).
     *
     * @param p platform ID previously registered via {@link #init(Platform, GL)}
     * @throws IllegalStateException if {@code p} was never registered
     */
    public static void init(Integer p) {
        if (!platformMap.containsKey(p)) {
            throw new IllegalStateException(PLATFORM_NOT_INITIALIZED);
        }
        instance = platformMap.get(p);
        glInstance = glMap.get(p);
    }

    /**
     * Currently active platform adapter.
     *
     * @throws IllegalStateException if {@link #init} has not run yet
     * @return the registered {@link Platform}
     */
    public static Platform get() {
        if (instance == null) {
            throw new IllegalStateException(PLATFORM_NOT_INITIALIZED);
        }
        return instance;
    }

    /**
     * Whether a platform adapter is registered, so callers that can degrade gracefully (mesh
     * loading outside a window, for one) can ask instead of catching {@link #get()}'s failure.
     *
     * @return true once {@link #init(Platform, GL)} has run
     */
    public static boolean isInitialized() {
        return instance != null;
    }

    /**
     * Logs one message through the active platform adapter, or standard out before
     * any platform is initialized (headless tests, early boot).
     *
     * @param str message to log
     */
    public static void log(String str) {
        if (instance == null) {
            System.out.println(str);
            return;
        }
        instance.log(str);
    }

    /**
     * Logs a {@link String#format} pattern through the active platform adapter, or
     * standard out before any platform is initialized.
     *
     * @param str  format string
     * @param objs arguments the format string consumes
     */
    public static void log(String str, Object... objs) {
        if (instance == null) {
            System.out.printf(str, objs);
            return;
        }
        instance.log(str, objs);
    }

    /**
     * Currently active GL backend.
     *
     * @throws IllegalStateException if {@link #init} has not run yet
     * @return the registered {@link Gl}
     */
    public static Gl gl() {
        if (glInstance == null) {
            throw new IllegalStateException("GL not initialized");
        }
        return glInstance;
    }

}
