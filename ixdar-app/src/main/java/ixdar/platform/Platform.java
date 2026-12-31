package ixdar.platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import ixdar.audio.AudioBackend;
import ixdar.geometry.mesh.csg.MeshBooleanBackend;
import ixdar.geometry.mesh.quadlayout.quantization.NativeIntegerProgramBackend;
import ixdar.numeric.sparse.chol.NativeCholeskyBackend;
import ixdar.graphics.image.PixelImage;
import ixdar.graphics.render.Texture;
import ixdar.graphics.render.text.FontAtlasDto;
import ixdar.platform.concurrent.WorkerPool;
import ixdar.platform.file.PlatformFiles;
import ixdar.platform.file.TextFile;
import ixdar.platform.gl.DecodedImage;
import ixdar.platform.gl.Gl;
import ixdar.platform.gl.IxBuffer;
import ixdar.platform.json.JsonValue;

/**
 * Windowing / OS abstraction sibling of {@link Gl}. Implementations: {@code LwjglPlatform}
 * (desktop), {@code HeadlessPlatform} (CI / tests), {@code WebPlatform} (TeaVM browser).
 */
public interface Platform {

    String CACHE_FILE = "cache";
    String APP_DIRECTORY_NAME = "Ixdar";

    /**
     * Storage available to this platform.
     * @return the platform file backend
     */
    PlatformFiles files();

    /**
     * Set the OS window / browser tab title.
     *
     * @param title new title
     */
    void setTitle(String title);

    /**
     * Logical window width.
     *
     * @return logical window width in pixels
     */
    int getWindowWidth();

    /**
     * Logical window height.
     *
     * @return logical window height in pixels
     */
    int getWindowHeight();

    /**
     * Hint that the next frame should be rendered. Desktop drives rendering from the main loop
     * and treats this as a no-op; web RAF loops likewise.
     */
    void requestRepaint();

    /**
     * Monotonic time since process start.
     *
     * @return monotonic time-since-process-start in seconds
     */
    float timeSeconds();

    /**
     * Register the keyboard key callback (translated GLFW / DOM events).
     *
     * @param callback receives key events
     */
    void setKeyCallback(KeyCallback callback);

    /**
     * Register the text-input callback for typed characters.
     *
     * @param callback receives Unicode code points
     */
    void setCharCallback(CharCallback callback);

    /**
     * Register the mouse-move callback (window/canvas-local coordinates).
     *
     * @param callback receives cursor positions
     */
    void setCursorPosCallback(CursorPosCallback callback);

    /**
     * Register the mouse-button callback.
     *
     * @param callback receives mouse-button events
     */
    void setMouseButtonCallback(MouseButtonCallback callback);

    /**
     * Register the scroll-wheel callback.
     *
     * @param callback receives scroll deltas
     */
    void setScrollCallback(ScrollCallback callback);

    /**
     * Cursor visibility / capture state.
     *
     * <ul>
     *   <li>{@link CursorMode#NORMAL} — OS cursor visible, free movement (default).</li>
     *   <li>{@link CursorMode#CAPTURED} — cursor hidden and locked to the window. Cursor-pos
     *       callbacks deliver raw deltas regardless of how far the cursor would have moved.
     *       Used for FPS mouse-look — see {@code DungeonViewerScene} player mode.</li>
     * </ul>
     *
     * @param mode requested cursor mode
     */
    void setCursorMode(CursorMode mode);

    /**
     * Request a pointer shape independently of pointer capture.
     * @param shape cursor for the current window or canvas
     */
    void setCursorShape(CursorShape shape);

    /**
     * Parse an MSDF font-atlas JSON document. Desktop uses Gson; web uses native
     * {@code JSON.parse} bridged through TeaVM.
     *
     * @param json atlas JSON payload
     * @return parsed DTO
     */
    FontAtlasDto parseFontAtlas(String json);

    /**
     * Parse any JSON document into the neutral {@link JsonValue} tree. Desktop and headless build
     * it from Gson, web from the browser's {@code JSON.parse}, so callers such as the glTF reader
     * and the scan-settings sidecar reader compile for every target.
     *
     * @param json JSON document text
     * @return the parsed tree; a null node for empty or malformed input
     */
    JsonValue parseJson(String json);

    /**
     * Replace the system clipboard's contents with a picture, ready to paste into another program.
     * Every platform declares what it does; one that cannot says why.
     *
     * @param image the picture, rows from the top
     * @param png   the same picture encoded as a PNG file
     * @return why the picture is not on the clipboard, or empty when it is
     */
    String copyImageToClipboard(PixelImage image, byte[] png);

    /**
     * Directory for data the application may regenerate, such as the last-opened-file cache, so
     * nothing is written under the source tree. Linux {@code $XDG_CACHE_HOME/ixdar} (default
     * {@code ~/.cache/ixdar}), Windows {@code %LOCALAPPDATA%\Ixdar}, macOS
     * {@code ~/Library/Caches/Ixdar}. The browser has none and answers {@code null}.
     *
     * @return absolute directory path, which may not exist yet, or {@code null} when the platform
     *         has no cache directory
     */
    String appCacheDirectory();

    /**
     * Read the most recently used file name from the platform's cache directory.
     *
     * @throws UncheckedIOException if the cache file exists but cannot be read
     * @return cached file name, or {@code ""} when there is no cache directory, no cache file or
     *         it is empty
     */
    default String lastOpenedFile() {
        String cacheDirectory = appCacheDirectory();
        if (cacheDirectory == null) {
            return "";
        }
        Path cache = Path.of(cacheDirectory, CACHE_FILE);
        if (!files().isRegularFile(cache)) {
            return "";
        }
        try (BufferedReader br = files().local().newBufferedReader(cache)) {
            String line = br.readLine();
            return line == null ? "" : line;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Persist {@code cachedLocation} as the last-used file name in the platform's cache directory,
     * creating the directory when missing. Blank names and a platform without one are ignored.
     *
     * @param cachedLocation file name to remember; ignored if blank
     * @throws UncheckedIOException if the directory or file cannot be written
     */
    default void rememberOpenedFile(String cachedLocation) {
        String cacheDirectory = appCacheDirectory();
        if (cacheDirectory == null || Compat.isBlank(cachedLocation)) {
            return;
        }
        Path directory = Path.of(cacheDirectory);
        try {
            var disk = files().local();
            disk.createDirectories(directory);
            disk.writeString(directory.resolve(CACHE_FILE), cachedLocation);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Terminate the process (or no-op on web / tests).
     *
     * @param code process exit code
     */
    void exit(int code);

    /**
     * Asynchronously load an image resource and hand back a {@link Texture} ready for GL upload.
     *
     * @param resourceName classpath-relative file name under {@code res/}
     * @param platformId the platform to bind into before invoking {@code callback}
     * @param callback called once the image bytes are decoded
     */
    void loadTexture(String resourceName, int platformId, Consumer<Texture> callback);

    /**
     * Decode already-in-memory image bytes (PNG, JPEG) to RGBA8, flipped to the OpenGL bottom-left
     * origin. Desktop decodes with stb; the browser has no synchronous decoder and returns null.
     *
     * @param encoded compressed image bytes, e.g. a glTF embedded texture
     * @return decoded pixels, or {@code null} when the platform cannot decode them
     */
    DecodedImage decodeImage(byte[] encoded);

    /**
     * Asynchronously load a text resource (e.g. shader, JSON).
     *
     * @param resourceFolder folder under {@code res/} (or web root)
     * @param filename file within {@code resourceFolder}
     * @param platformId the platform to bind into before invoking {@code callback}
     * @param callback receives the loaded text (empty string on failure)
     */
    void loadSourceAsync(String resourceFolder, String filename, int platformId, Consumer<String> callback);

    /**
     * Read text embedded in the application or TeaVM bundle.
     * @param folder classpath directory
     * @param filename path relative to the directory
     * @return UTF-8 source
     * @throws IOException when the resource is absent or unreadable
     */
    default String loadSource(String folder, String filename) throws IOException {
        String path = folder + "/" + filename;
        try (InputStream in = files().resource(path)) {
            if (in == null) {
                throw new IOException("no resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Read packaged text without a network request. Web assets outside the compiled bundle
     * require {@link #loadSourceAsync}.
     *
     * @param resourceFolder folder under {@code res/}
     * @param filename file within {@code resourceFolder}
     * @return file contents, or {@code null} when not available synchronously
     */
    default String trySyncLoadSource(String resourceFolder, String filename) {
        try {
            return loadSource(resourceFolder, filename);
        } catch (IOException unavailable) {
            return null;
        }
    }

    /**
     * Desktop/headless: whether {@code path} names an existing file on disk. Web: always false, since the
     * browser has no filesystem to probe.
     *
     * @param path filesystem path, absolute or relative to the working directory
     * @return {@code true} when the file exists and is readable
     */
    boolean fileExists(String path);

    /** Work requiring a local file rather than a packaged resource. */
    @FunctionalInterface
    interface LocalFileAction {
        /**
         * Use the readable local file.
         * @param path local path
         * @throws IOException on an I/O failure
         */
        void run(String path) throws IOException;
    }

    /**
     * Invoke an action synchronously on platforms with access to the named local file.
     * @param path candidate file
     * @param action work requiring filesystem access
     * @throws IOException if the action fails
     */
    default void withLocalFile(String path, LocalFileAction action) throws IOException {
    }

    /**
     * Asynchronously load a shader source from the {@code glsl/} resource folder.
     *
     * @param resourceFolder ignored on most backends (always reads from {@code glsl/})
     * @param filename shader file name
     * @param platformId the platform to bind into before invoking {@code callback}
     * @param callback receives the shader source
     */
    void loadShaderSourceAsync(String resourceFolder, String filename, int platformId, Consumer<String> callback);

    /**
     * Synchronously load a classpath / filesystem text file. Web throws — callers must use
     * {@link #loadSourceAsync} there.
     *
     * @param path resource or filesystem path
     * @throws IOException if the file cannot be read
     * @return loaded {@link TextFile}
     */
    TextFile loadFile(String path) throws IOException;

    /**
     * Load a file by absolute filesystem path (used for {@link FontAtlasDto}/asset repo files
     * that live outside the classpath).
     *
     * @param absolutePath absolute filesystem path
     * @throws IOException if the file is missing or unreadable
     * @return loaded {@link TextFile}
     */
    TextFile loadExternalFile(String absolutePath) throws IOException;

    /**
     * Write the line buffer of {@code path} back to disk. No-op on web.
     *
     * @param path target file
     * @param append true to append, false to truncate
     * @throws IOException on filesystem failure
     */
    void writeTextFile(TextFile path, boolean append) throws IOException;

    /**
     * Native acceleration for the quad-layout Cholesky solves, or {@code null} when the platform has
     * none and the pure-Java path should be used. Naming the implementation here rather than in the
     * solver is what keeps MKL and JavaCPP out of the browser build.
     *
     * @return the platform's native backend, or {@code null}
     */
    NativeCholeskyBackend nativeCholeskyBackend();

    /**
     * Native integer programming for quad-layout quantization, or {@code null} when the platform has
     * none and the built-in solver runs. Naming it here keeps OR-Tools out of the browser build.
     *
     * @return the platform's integer program backend, or {@code null}
     */
    NativeIntegerProgramBackend nativeIntegerProgramBackend();

    /**
     * A pool for fanning identical work out across {@code workerCount} slices. Backends without
     * threads return one that runs every task inline.
     *
     * @param workerCount number of workers the caller will submit per round, at least one
     * @param threadName name for the pool's threads, for profiler and stack-trace readability
     * @return a new pool the caller must shut down
     */
    WorkerPool newWorkerPool(int workerCount, String threadName);

    /**
     * Whether code may start and join its own threads. The browser build has none to join from a
     * JavaScript callback.
     *
     * @return {@code true} on the JVM backends, {@code false} in the browser
     */
    boolean supportsThreads();

    /**
     * An index stream split across the available cores. Backends without threads return the
     * stream as it is, so {@code IntStream.parallel} stays out of the browser build.
     *
     * @param indices the sequential stream to spread
     * @return the same indices, parallel where the platform has threads
     */
    IntStream parallel(IntStream indices);

    /**
     * Start work that the caller collects later, on another thread where the platform has
     * threads. Backends without threads run it at once and hand back its result.
     *
     * @param <T> the result type
     * @param work the work to run
     * @return a handle whose {@code get} waits for the work and returns its result
     */
    <T> Supplier<T> async(Supplier<T> work);

    /**
     * {@link #async} for work with no result.
     *
     * @param work the work to run
     * @return a handle whose {@code get} waits for the work to finish
     */
    Supplier<Void> asyncRun(Runnable work);

    /**
     * Exact triangle-mesh boolean backend. Naming the CSG kernel here rather than in the geometry
     * code is what keeps its natives out of the browser build.
     *
     * @return the platform's boolean backend
     */
    MeshBooleanBackend meshBooleanBackend();

    /**
     * Sound playback, or {@code null} when the platform has none. Naming the OpenAL implementation
     * here rather than in the scenes is what keeps it out of the browser build.
     *
     * @return the platform's audio backend, or {@code null}
     */
    AudioBackend audio();

    /**
     * The automation HTTP server and input recorder, or {@code null} when the platform has none.
     * Naming the implementation here rather than in the scenes and input handlers is what keeps the
     * server out of the browser build.
     *
     * @return the platform's automation backend, or {@code null}
     */
    AutomationBackend automation();

    /**
     * The GL this platform draws through, made on the first call and kept: the desktop and the
     * browser wrap their window's or canvas's context; the headless platform opens an offscreen
     * context and, being a real run rather than a test, its automation server.
     *
     * @return this platform's GL
     */
    Gl getGL();

    /**
     * Wall-clock time the application started.
     *
     * @return seconds-since-epoch (or platform clock origin) when the application started
     */
    float startTime();

    /**
     * Diagnostic logger; routes to {@code stdout} on desktop / headless, {@code console.log} on web.
     *
     * @param msg message to log
     */
    void log(String msg);

    /**
     * Diagnostic logger taking a {@link String#format} pattern and its arguments.
     *
     * @param format format string
     * @param args   arguments the format string consumes
     */
    void log(String format, Object... args);

    /**
     * Whether this platform supports hot reload of resources.
     *
     * @return true when this platform supports live reload of resources (desktop only)
     */
    boolean canHotReload();

    /**
     * Allocate a backend-appropriate {@link IxBuffer} of {@code i} floats.
     *
     * @param i capacity in floats
     * @return new buffer
     */
    IxBuffer allocateFloats(int i);

    /**
     * Cache the framebuffer size reported by GLFW / canvas resize callbacks.
     *
     * @param f width in pixels
     * @param g height in pixels
     */
    void setFrameBufferSize(float f, float g);

    /**
     * Drawable framebuffer width in pixels.
     *
     * @return cached framebuffer width (drawable pixels, may differ from window width on HiDPI)
     */
    int getFrameBufferWidth();

    /**
     * Drawable framebuffer height in pixels.
     *
     * @return cached framebuffer height
     */
    int getFrameBufferHeight();

    /**
     * Read this platform's assigned ID.
     *
     * @return platform ID assigned by {@link ixdar.platform.Platforms#init(Platform, GL)}
     */
    int getPlatformID();

    /**
     * Stamp this platform with its ID (called from {@link ixdar.platform.Platforms}).
     *
     * @param p platform ID
     */
    void setPlatformID(Integer p);

    /**
     * Drain queued input events on the GL thread (LWJGL marshals callbacks into a queue so they
     * fire in step with the render loop; web is a no-op since events are already on the main
     * thread).
     */
    void processInputQueue();

    enum CursorMode { NORMAL, CAPTURED }

    enum CursorShape { DEFAULT, RESIZE_EW, RESIZE_NS, TEXT, HAND }

    interface KeyCallback {
        /**
         * Called for every key event.
         *
         * @param key platform-mapped key code (see {@code Keys})
         * @param scancode raw scancode (GLFW; 0 on web)
         * @param action {@code ACTION_PRESS} / {@code ACTION_RELEASE} / {@code ACTION_REPEAT}
         * @param mods modifier-key bitmask
         */
        void onKey(int key, int scancode, int action, int mods);
    }

    interface CharCallback {
        /**
         * Called for typed text after IME composition.
         *
         * @param codepoint Unicode code point
         */
        void onChar(int codepoint);
    }

    interface CursorPosCallback {
        /**
         * Called for every mouse-move event.
         *
         * @param window GLFW window handle (always 0 on web)
         * @param x cursor x in window coordinates
         * @param y cursor y in window coordinates
         */
        void onMousePos(long window, double x, double y);
    }

    interface MouseButtonCallback {
        /**
         * Called for mouse-button presses and releases.
         *
         * @param button button index (0 = left, 1 = right, ...)
         * @param action {@code ACTION_PRESS} or {@code ACTION_RELEASE}
         * @param mods modifier-key bitmask
         */
        void onMouseButton(int button, int action, int mods);
    }

    interface ScrollCallback {
        /**
         * Called for scroll-wheel / trackpad scroll events.
         *
         * @param xoffset horizontal scroll delta
         * @param yoffset vertical scroll delta
         */
        void onScroll(double xoffset, double yoffset);
    }
}
