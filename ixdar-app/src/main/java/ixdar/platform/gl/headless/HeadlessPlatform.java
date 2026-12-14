package ixdar.platform.gl.headless;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.google.gson.Gson;

import ixdar.audio.AudioBackend;
import ixdar.audio.AudioSystem;
import ixdar.automation.AutomationRuntime;
import ixdar.geometry.mesh.csg.ManifoldMeshBooleanBackend;
import ixdar.geometry.mesh.csg.MeshBooleanBackend;
import ixdar.geometry.mesh.quadlayout.quantization.NativeIntegerProgramBackend;
import ixdar.geometry.mesh.quadlayout.quantization.ortools.OrToolsIntegerProgramBackend;
import ixdar.numeric.sparse.chol.DesktopCholeskyBackend;
import ixdar.numeric.sparse.chol.NativeCholeskyBackend;
import ixdar.graphics.image.PixelImage;
import ixdar.graphics.render.Texture;
import ixdar.graphics.render.model.AssimpModelRuntime;
import ixdar.graphics.render.model.ModelRuntime;
import ixdar.graphics.render.text.FontAtlasDTO;
import ixdar.platform.AutomationBackend;
import ixdar.platform.Platform;
import ixdar.platform.Platforms;
import ixdar.platform.concurrent.ThreadWorkerPool;
import ixdar.platform.concurrent.WorkerPool;
import ixdar.platform.file.FileManagement;
import ixdar.platform.file.TextFile;
import ixdar.platform.gl.DecodedImage;
import ixdar.platform.gl.IxBuffer;
import ixdar.platform.gl.lwjgl.DefaultBuffer;
import ixdar.platform.gl.lwjgl.LwjglGL;
import ixdar.platform.gl.lwjgl.StbImageDecoder;
import ixdar.platform.gl.lwjgl.DesktopClipboard;
import ixdar.platform.json.GsonJsonTree;
import ixdar.platform.json.JsonValue;

/**
 * Headless platform for offscreen rendering using LWJGL GLFW. Creates an
 * invisible window for OpenGL rendering. Works on macOS and Linux (with display
 * server like Xvfb in CI).
 */
public class HeadlessPlatform implements Platform {
    public static final String SRC = "src/";
    public static final int DEFAULT_SIZE = 512;
    public static final double NANOS_PER_SECOND = 1e9;

    private final DesktopCholeskyBackend choleskyBackend = new DesktopCholeskyBackend();
    private final OrToolsIntegerProgramBackend integerProgramBackend = new OrToolsIntegerProgramBackend();
    private final ManifoldMeshBooleanBackend manifoldBooleanBackend = new ManifoldMeshBooleanBackend();
    private int platformId;
    private float startTime;
    private int windowWidth = 800;
    private int windowHeight = 600;
    private int frameBufferWidth = 800;
    private int frameBufferHeight = 600;
    private LwjglGL gl;

    /**
     * 512x512 default headless platform.
     */
    public HeadlessPlatform() {
        this(DEFAULT_SIZE, DEFAULT_SIZE, 1f);
    }

    /**
     * Build a headless platform with a {@code width x height} window whose framebuffer is
     * {@code scale} times larger, as a desktop at that display scale gives one.
     *
     * @param width  window width in pixels
     * @param height window height in pixels
     * @param scale  framebuffer pixels per window pixel
     */
    public HeadlessPlatform(int width, int height, float scale) {
        this.startTime = (float) (System.nanoTime() / NANOS_PER_SECOND);
        this.windowWidth = width;
        this.windowHeight = height;
        this.frameBufferWidth = Math.round(width * scale);
        this.frameBufferHeight = Math.round(height * scale);
        this.gl = new LwjglGL(frameBufferWidth, frameBufferHeight);
    }

    /** {@inheritDoc}. */
    @Override
    public IxBuffer allocateFloats(int capacity) {
        return new DefaultBuffer(capacity);
    }

    /** No-op: headless has no window decoration. */
    @Override
    public void setTitle(String title) {
    }

    /** {@inheritDoc}. */
    @Override
    public int getWindowWidth() {
        return windowWidth;
    }

    /** {@inheritDoc}. */
    @Override
    public int getWindowHeight() {
        return windowHeight;
    }

    /** No-op: headless renders on demand from test code. */
    @Override
    public void requestRepaint() {
    }

    /** {@inheritDoc}. */
    @Override
    public float timeSeconds() {
        return (float) (System.nanoTime() / NANOS_PER_SECOND);
    }

    /** No-op: headless does not deliver keyboard events. */
    @Override
    public void setKeyCallback(KeyCallback callback) {
    }

    /** No-op: headless does not deliver text input. */
    @Override
    public void setCharCallback(CharCallback callback) {
    }

    /** No-op: headless does not deliver cursor positions. */
    @Override
    public void setCursorPosCallback(CursorPosCallback callback) {
    }

    /** No-op: headless does not deliver mouse-button events. */
    @Override
    public void setMouseButtonCallback(MouseButtonCallback callback) {
    }

    /** No-op: headless does not deliver scroll events. */
    @Override
    public void setScrollCallback(ScrollCallback callback) {
    }

    /** No-op: headless has no window or cursor. */
    @Override
    public void setCursorMode(CursorMode mode) {
    }

    /** Parse atlas JSON via Gson (same as desktop). */
    @Override
    public FontAtlasDTO parseFontAtlas(String json) {
        return new Gson().fromJson(json, FontAtlasDTO.class);
    }

    /** {@inheritDoc}. */
    @Override
    public JsonValue parseJson(String json) {
        return GsonJsonTree.parse(json);
    }

    /**
     * {@inheritDoc}.
     *
     * <p>The offscreen JVM shares the desktop's clipboard backends, owned by its hidden window, so
     * an automated save lands where a pressed key's would and can be read back.
     *
     * @return why the picture is not on the clipboard, or empty when it is
     */
    @Override
    public String copyImageToClipboard(PixelImage image, byte[] png) {
        return DesktopClipboard.copy(image, png);
    }

    /**
     * Load {@code res/<resourceName>} from the classpath and decode it via STB into
     * a {@link Texture}, so headless screenshots render fonts and sprites. Reading
     * from the classpath (not a CWD-relative file) keeps it working regardless of
     * the launch directory. GL upload is deferred to {@link Texture#initGL()}.
     *
     * @param resourceName texture file under {@code res/}
     * @param platformId   platform id the created texture binds to
     * @param callback     receiver of the loaded texture
     */
    @Override
    public void loadTexture(String resourceName, int platformId, Consumer<Texture> callback) {
        byte[] encoded;
        try (InputStream in = HeadlessPlatform.class.getClassLoader()
                .getResourceAsStream("res/" + resourceName)) {
            if (in == null) {
                System.out.println("Can't load file " + resourceName + " (not on classpath)");
                return;
            }
            encoded = in.readAllBytes();
        } catch (IOException ex) {
            System.out.println("Can't load file " + resourceName + " " + ex.getMessage());
            return;
        }
        DecodedImage image = decodeImage(encoded);
        if (image == null) {
            System.out.println("Can't load file " + resourceName);
            return;
        }
        Platforms.init(platformId);
        callback.accept(new Texture(resourceName, image));
    }

    /** {@inheritDoc}. */
    @Override
    public DecodedImage decodeImage(byte[] encoded) {
        return StbImageDecoder.decode(encoded);
    }

    /** {@inheritDoc}. */
    @Override
    public float startTime() {
        return startTime;
    }

    /** No-op: tests must not terminate the JVM. */
    @Override
    public void exit(int code) {
    }

    /**
     * Read {@code resourceFolder/filename} from the classpath synchronously.
     *
     * @param resourceFolder folder under the classpath (e.g. {@code "glsl"})
     * @param filename       file within {@code resourceFolder}
     * @return file contents, or {@code null} if missing
     */
    @Override
    public String trySyncLoadSource(String resourceFolder, String filename) {
        try {
            String path = resourceFolder + "/" + filename;
            try (InputStream in = HeadlessPlatform.class.getClassLoader().getResourceAsStream(path)) {
                if (in == null) {
                    return null;
                }
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Probe the real filesystem, the same as the desktop backend.
     *
     * @param path filesystem path, absolute or relative to the working directory
     * @return {@code true} when the file exists and is readable
     */
    @Override
    public boolean fileExists(String path) {
        return path != null && !path.isEmpty() && Files.isReadable(Paths.get(path));
    }

    /**
     * Load models through Assimp, the same as the desktop backend.
     *
     * @throws Exception if Assimp cannot be initialized
     * @return a new Assimp-backed model runtime
     */
    @Override
    public ModelRuntime newModelRuntime() throws Exception {
        return new AssimpModelRuntime();
    }

    /**
     * Accelerate solves with PARDISO, the same as the desktop backend.
     *
     * @return the MKL-backed native Cholesky backend
     */
    @Override
    public NativeCholeskyBackend nativeCholeskyBackend() {
        return choleskyBackend;
    }

    /**
     * Solve quantization programs with SCIP through OR-Tools, the same as the desktop backend.
     *
     * @return the OR-Tools integer program backend
     */
    @Override
    public NativeIntegerProgramBackend nativeIntegerProgramBackend() {
        return integerProgramBackend;
    }

    /**
     * Fan work out across real threads, the same as the desktop backend.
     *
     * @param workerCount number of threads
     * @param threadName name given to each thread
     * @return a new thread-backed pool
     */
    @Override
    public WorkerPool newWorkerPool(int workerCount, String threadName) {
        return new ThreadWorkerPool(workerCount, threadName);
    }

    /** {@inheritDoc}. */
    @Override
    public boolean supportsThreads() {
        return true;
    }

    /** {@inheritDoc}. */
    @Override
    public IntStream parallel(IntStream indices) {
        return indices.parallel();
    }

    /** {@inheritDoc}. */
    @Override
    public <T> Supplier<T> async(Supplier<T> work) {
        return CompletableFuture.supplyAsync(work)::join;
    }

    /**
     * Boolean meshes with the Manifold kernel, the same as the desktop backend.
     *
     * @return the Manifold-backed boolean backend
     */
    @Override
    public MeshBooleanBackend meshBooleanBackend() {
        return manifoldBooleanBackend;
    }

    /**
     * Play sound through OpenAL, the same as the desktop backend; it disables itself without a device.
     *
     * @return the shared audio system
     */
    @Override
    public AudioBackend audio() {
        return AudioSystem.get();
    }

    /**
     * Serve the shared automation runtime: headless scenes are driven through it.
     *
     * @return the shared automation runtime
     */
    @Override
    public AutomationBackend automation() {
        return AutomationRuntime.get();
    }

    /**
     * Resolves synchronously via the classpath; falls back to {@code ""} on miss.
     */
    @Override
    public void loadSourceAsync(String resourceFolder, String filename, int platformId, Consumer<String> callback) {
        String sync = trySyncLoadSource(resourceFolder, filename);
        if (sync != null) {
            callback.accept(sync);
            return;
        }
        callback.accept("");
    }

    /**
     * Force shader sources to be loaded from the {@code glsl/} classpath folder.
     */
    @Override
    public void loadShaderSourceAsync(String resourceFolder, String filename, int platformId,
            Consumer<String> callback) {
        loadSourceAsync("glsl", filename, platformId, callback);
    }

    /**
     * Load a classpath resource as a {@link TextFile}, accommodating the test
     * layout where paths may begin with {@code ./src/main/resources/} or be
     * relative to {@code src/}.
     *
     * @param path resource path
     * @throws IOException if the resource cannot be located
     * @return loaded text
     */
    @Override
    public TextFile loadFile(String path) throws IOException {
        path = path.replaceAll("./src/main/resources/", "");
        InputStream in = FileManagement.class.getClassLoader().getResourceAsStream(path);
        if (in == null) {
            String alt = path;
            if (!alt.startsWith(SRC)) {
                alt = SRC + path;
            }
            in = FileManagement.class.getClassLoader().getResourceAsStream(alt);
        }
        if (in == null) {
            throw new IOException("File not found: " + path);
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(in));
        ArrayList<String> lines = new ArrayList<>(reader.lines().collect(Collectors.toList()));
        return new TextFile(path, lines);
    }

    /**
     * Load an external (filesystem) text file by absolute path.
     *
     * @param absolutePath absolute filesystem path
     * @throws IOException if the file is missing
     * @return loaded text
     */
    @Override
    public TextFile loadExternalFile(String absolutePath) throws IOException {
        Path path = Path.of(absolutePath);
        if (!Files.exists(path)) {
            throw new IOException("External asset file not found: " + absolutePath);
        }
        ArrayList<String> lines = new ArrayList<>(Files.readAllLines(path));
        return new TextFile(path.toString(), lines);
    }

    /**
     * Write {@code file} to disk, creating parent directories as needed.
     *
     * @param file   file (path + lines) to persist
     * @param append true to append, false to truncate
     * @throws IOException on filesystem failure
     */
    @Override
    public void writeTextFile(TextFile file, boolean append) throws IOException {
        File newFile = new File(file.getPath());
        File parent = newFile.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        try (FileWriter fw = new FileWriter(newFile, append);
                BufferedWriter out = new BufferedWriter(fw)) {
            for (String s : file.getLines()) {
                out.write(s);
                out.newLine();
            }
            out.flush();
        }
    }

    /** Route logs to {@code System.out}. */
    @Override
    public void log(String msg) {
        System.out.println(msg);
    }

    /** {@inheritDoc}. */
    @Override
    public void log(String fmt, Object... obj) {
        System.out.println(String.format(fmt, obj));
    }

    /** {@code false}: no live resource reloading in headless tests. */
    @Override
    public boolean canHotReload() {
        return false;
    }

    /** {@inheritDoc}. */
    @Override
    public void setFrameBufferSize(float width, float height) {
        this.frameBufferWidth = (int) width;
        this.frameBufferHeight = (int) height;
    }

    /** {@inheritDoc}. */
    @Override
    public int getFrameBufferWidth() {
        return frameBufferWidth;
    }

    /** {@inheritDoc}. */
    @Override
    public int getFrameBufferHeight() {
        return frameBufferHeight;
    }

    /** {@inheritDoc}. */
    @Override
    public int getPlatformID() {
        return platformId;
    }

    /** {@inheritDoc}. */
    @Override
    public void setPlatformID(Integer p) {
        this.platformId = p == null ? -1 : p.intValue();
    }

    /** No-op: headless has no input queue to drain. */
    @Override
    public void processInputQueue() {
    }

    /**
     * Access this platform's headless GL implementation.
     *
     * @return the offscreen {@link LwjglGL} created at construction
     */
    public LwjglGL getGL() {
        return gl;
    }

    /**
     * Tear down the GL context and destroy the offscreen window.
     */
    public void shutdown() {
        if (gl != null) {
            gl.shutdown();
            gl = null;
        }
    }
}
