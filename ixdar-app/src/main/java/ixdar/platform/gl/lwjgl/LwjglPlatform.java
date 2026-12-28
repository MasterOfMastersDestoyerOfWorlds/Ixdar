package ixdar.platform.gl.lwjgl;

import static org.lwjgl.glfw.GLFW.glfwGetWindowSize;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR_DISABLED;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR_NORMAL;
import static org.lwjgl.glfw.GLFW.GLFW_HAND_CURSOR;
import static org.lwjgl.glfw.GLFW.GLFW_IBEAM_CURSOR;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZE_EW_CURSOR;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZE_NS_CURSOR;
import static org.lwjgl.glfw.GLFW.glfwCreateStandardCursor;
import static org.lwjgl.glfw.GLFW.glfwDestroyCursor;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSetCursor;
import static org.lwjgl.system.MemoryUtil.NULL;
import static org.lwjgl.glfw.GLFW.GLFW_RAW_MOUSE_MOTION;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.glfwRawMouseMotionSupported;
import static org.lwjgl.glfw.GLFW.glfwSetCharCallback;
import static org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback;
import static org.lwjgl.glfw.GLFW.glfwSetInputMode;
import static org.lwjgl.glfw.GLFW.glfwSetKeyCallback;
import static org.lwjgl.glfw.GLFW.glfwSetMouseButtonCallback;
import static org.lwjgl.glfw.GLFW.glfwSetScrollCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowTitle;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.IntBuffer;
import java.nio.file.Files;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Collectors;

import org.lwjgl.system.MemoryStack;

import com.google.gson.Gson;

import ixdar.platform.json.GsonJsonTree;
import ixdar.platform.json.JsonValue;

import ixdar.audio.AudioBackend;
import ixdar.audio.AudioSystem;
import ixdar.automation.AutomationRuntime;
import ixdar.canvas.IxdarWindow;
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
import ixdar.platform.Compat;
import ixdar.platform.LaunchProperties;
import ixdar.platform.Platform;
import ixdar.platform.Platforms;
import ixdar.platform.concurrent.ThreadWorkerPool;
import ixdar.platform.concurrent.WorkerPool;
import ixdar.platform.file.FileManagement;
import ixdar.platform.file.TextFile;
import ixdar.platform.gl.DecodedImage;
import ixdar.platform.gl.IxBuffer;

public class LwjglPlatform implements Platform, AutoCloseable {
    public static final String SRC = "src/";

    public static final double NANOS_PER_SECOND = 1e9;
    private static final ConcurrentLinkedQueue<Runnable> INPUT_QUEUE = new ConcurrentLinkedQueue<>();

    private final EnumMap<CursorShape, Long> cursors = new EnumMap<>(CursorShape.class);
    private volatile CursorShape requestedShape = CursorShape.DEFAULT;
    private CursorShape appliedShape = CursorShape.DEFAULT;
    private final long window;
    private final DesktopCholeskyBackend choleskyBackend = new DesktopCholeskyBackend();
    private final OrToolsIntegerProgramBackend integerProgramBackend = new OrToolsIntegerProgramBackend();
    private final ManifoldMeshBooleanBackend manifoldBooleanBackend = new ManifoldMeshBooleanBackend();
    private LwjglGL gl;
    private float frameBufferSizeX;
    private float frameBufferSizeY;
    private int platformId;

    /**
     * Construct a LwjglPlatform.
     *
     * @param window the GLFW window handle
     */
    public LwjglPlatform(long window) {
        this.window = window;
    }

    @Override
    public void setCursorShape(CursorShape shape) {
        requestedShape = shape;
    }

    /** Apply render-thread requests on the GLFW event thread, which owns native cursors. */
    public void pollEvents() {
        glfwPollEvents();
        CursorShape shape = requestedShape;
        if (shape != appliedShape) {
            long cursor = cursors.computeIfAbsent(shape, key -> switch (key) {
            case DEFAULT -> NULL;
            case RESIZE_EW -> glfwCreateStandardCursor(GLFW_RESIZE_EW_CURSOR);
            case RESIZE_NS -> glfwCreateStandardCursor(GLFW_RESIZE_NS_CURSOR);
            case TEXT -> glfwCreateStandardCursor(GLFW_IBEAM_CURSOR);
            case HAND -> glfwCreateStandardCursor(GLFW_HAND_CURSOR);
            });
            glfwSetCursor(window, cursor);
            appliedShape = shape;
        }
    }

    @Override
    public void close() {
        for (long cursor : cursors.values()) {
            if (cursor != NULL) {
                glfwDestroyCursor(cursor);
            }
        }
        cursors.clear();
    }

    @Override
    public IxBuffer allocateFloats(int capacity) {
        return new DefaultBuffer(capacity);
    }

    /** {@inheritDoc}. */
    @Override
    public void setTitle(String title) {
        if (window != 0) {
            glfwSetWindowTitle(window, title);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public int getWindowWidth() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer pWidth = stack.mallocInt(1);
            IntBuffer pHeight = stack.mallocInt(1);
            glfwGetWindowSize(window, pWidth, pHeight);
            return pWidth.get(0);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public int getWindowHeight() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer pWidth = stack.mallocInt(1);
            IntBuffer pHeight = stack.mallocInt(1);
            glfwGetWindowSize(window, pWidth, pHeight);
            return pHeight.get(0);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public void requestRepaint() {
    }

    /** {@inheritDoc}. */
    @Override
    public float timeSeconds() {
        return (float) (System.nanoTime() / NANOS_PER_SECOND);
    }

    /** {@inheritDoc}. */
    @Override
    public void setKeyCallback(KeyCallback callback) {
        glfwSetKeyCallback(window,
                (w, key, scancode, action, mods) -> INPUT_QUEUE.add(() -> callback.onKey(key, scancode, action, mods)));
    }

    /** {@inheritDoc}. */
    @Override
    public void setCharCallback(CharCallback callback) {
        glfwSetCharCallback(window, (w, codepoint) -> INPUT_QUEUE.add(() -> callback.onChar(codepoint)));
    }

    /** {@inheritDoc}. */
    @Override
    public void setCursorPosCallback(CursorPosCallback callback) {
        glfwSetCursorPosCallback(window, (w, x, y) -> INPUT_QUEUE.add(() -> callback.onMousePos(window, x, y)));
    }

    /** {@inheritDoc}. */
    @Override
    public void setMouseButtonCallback(MouseButtonCallback callback) {
        glfwSetMouseButtonCallback(window,
                (w, button, action, mods) -> INPUT_QUEUE.add(() -> callback.onMouseButton(button, action, mods)));
    }

    /** {@inheritDoc}. */
    @Override
    public void setScrollCallback(ScrollCallback callback) {
        glfwSetScrollCallback(window, (w, x, y) -> INPUT_QUEUE.add(() -> callback.onScroll(x, y)));
    }

    /** {@inheritDoc}. */
    @Override
    public void setCursorMode(CursorMode mode) {
        switch (mode) {
        case CAPTURED -> {
            glfwSetInputMode(window, GLFW_CURSOR, GLFW_CURSOR_DISABLED);
            if (glfwRawMouseMotionSupported()) {
                glfwSetInputMode(window, GLFW_RAW_MOUSE_MOTION, GLFW_TRUE);
            }
        }
        case NORMAL -> glfwSetInputMode(window, GLFW_CURSOR, GLFW_CURSOR_NORMAL);
        }
    }

    /** {@inheritDoc}. */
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
     * <p>Through this operating system's backend, picked as the solvers are: Windows, macOS, Linux.
     *
     * @return why the picture is not on the clipboard, or empty when it is
     */
    @Override
    public String copyImageToClipboard(PixelImage image, byte[] png) {
        return DesktopClipboard.copy(image, png);
    }

    /**
     * Read {@code res/<resourceName>} from the classpath, so it loads whatever the launch directory,
     * and decode it through {@link #decodeImage}. GL upload is deferred to {@link Texture#initGL()}.
     *
     * @param resourceName texture file under {@code res/}
     * @param platformId   platform id the created texture binds to
     * @param callback     receiver of the loaded texture
     */
    @Override
    public void loadTexture(String resourceName, int platformId, Consumer<Texture> callback) {
        byte[] encoded;
        try (InputStream in = LwjglPlatform.class.getClassLoader().getResourceAsStream("res/" + resourceName)) {
            if (in == null) {
                throw new IOException("not on the classpath");
            }
            encoded = in.readAllBytes();
        } catch (IOException unreadable) {
            System.out.println("Can't load file " + resourceName + " " + unreadable.getMessage());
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
        return IxdarWindow.startTime;
    }

    /** {@inheritDoc}. */
    @Override
    public void exit(int code) {
        System.exit(code);
    }

    /** {@inheritDoc}. */
    public String loadSource(String folder, String filename) throws IOException {
        String path = folder + "/" + filename;
        try (InputStream in = LwjglPlatform.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("no resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public String trySyncLoadSource(String resourceFolder, String filename) {
        try {
            return loadSource(resourceFolder, filename);
        } catch (IOException e) {
            return null;
        }
    }

    /** {@inheritDoc}. */
    @Override
    public boolean fileExists(String path) {
        return path != null && !path.isEmpty() && Files.isReadable(Paths.get(path));
    }

    @Override
    public void withLocalFile(String path, LocalFileAction action) throws IOException {
        if (fileExists(path)) {
            action.run(path);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public ModelRuntime newModelRuntime() throws Exception {
        return new AssimpModelRuntime();
    }

    /** {@inheritDoc}. */
    @Override
    public NativeCholeskyBackend nativeCholeskyBackend() {
        return choleskyBackend;
    }

    /** {@inheritDoc}. */
    @Override
    public NativeIntegerProgramBackend nativeIntegerProgramBackend() {
        return integerProgramBackend;
    }

    /** {@inheritDoc}. */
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

    /** {@inheritDoc}. */
    @Override
    public Supplier<Void> asyncRun(Runnable work) {
        return CompletableFuture.runAsync(work)::join;
    }

    /**
     * The per-user cache directory of this desktop OS: Linux {@code $XDG_CACHE_HOME/ixdar} (default
     * {@code ~/.cache/ixdar}), Windows {@code %LOCALAPPDATA%\Ixdar}, macOS {@code ~/Library/Caches/Ixdar}.
     *
     * @return absolute directory path, which may not exist yet
     */
    @Override
    public String appCacheDirectory() {
        String os = LaunchProperties.osName().toLowerCase();
        String home = LaunchProperties.userHome();
        if (os.contains("win")) {
            String localAppData = System.getenv("LOCALAPPDATA");
            File base = Compat.isBlank(localAppData) ? new File(home, "AppData" + File.separator + "Local")
                    : new File(localAppData);
            return new File(base, APP_DIRECTORY_NAME).getPath();
        }
        if (os.contains("mac")) {
            return new File(home, "Library" + File.separator + "Caches" + File.separator + APP_DIRECTORY_NAME)
                    .getPath();
        }
        String xdgCache = System.getenv("XDG_CACHE_HOME");
        File base = Compat.isBlank(xdgCache) || !new File(xdgCache).isAbsolute() ? new File(home, ".cache")
                : new File(xdgCache);
        return new File(base, APP_DIRECTORY_NAME.toLowerCase()).getPath();
    }

    /** {@inheritDoc}. */
    @Override
    public MeshBooleanBackend meshBooleanBackend() {
        return manifoldBooleanBackend;
    }

    /** {@inheritDoc}. */
    @Override
    public AudioBackend audio() {
        return AudioSystem.get();
    }

    /** {@inheritDoc}. */
    @Override
    public AutomationBackend automation() {
        return AutomationRuntime.get();
    }

    /**
     * The GL over the window's current context, made on the first call.
     *
     * @return this platform's GL
     */
    @Override
    public LwjglGL getGL() {
        if (gl == null) {
            gl = new LwjglGL();
        }
        return gl;
    }

    /** {@inheritDoc}. */
    @Override
    public void loadSourceAsync(String resourceFolder, String filename, int platformId, Consumer<String> callback) {
        try {
            String source = loadSource(resourceFolder, filename);
            callback.accept(source);
        } catch (IOException e) {
            System.err.println("Failed to load source: " + resourceFolder + "/" + filename);
            e.printStackTrace();
            callback.accept("");
        }
    }

    /** {@inheritDoc}. */
    @Override
    public void loadShaderSourceAsync(String resourceFolder, String filename, int platformId,
            Consumer<String> callback) {
        try {
            String source = loadSource("glsl", filename);
            callback.accept(source);
        } catch (IOException e) {
            System.err.println("Failed to load shader: " + filename);
            e.printStackTrace();
            callback.accept("");
        }
    }

    /**
     * Load a classpath resource as a {@link TextFile}; the path may begin with
     * {@code ./src/main/resources/} or be relative to {@code src/}.
     *
     * @param path resource path
     * @throws IOException if the resource is on neither path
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

    /** {@inheritDoc}. */
    @Override
    public TextFile loadExternalFile(String absolutePath) throws IOException {
        Path path = Path.of(absolutePath);
        if (!Files.exists(path)) {
            throw new IOException("External asset file not found: " + absolutePath);
        }
        ArrayList<String> lines = new ArrayList<>(Files.readAllLines(path));
        return new TextFile(path.toString(), lines);
    }

    /** {@inheritDoc}. */
    @Override
    public void writeTextFile(TextFile file, boolean append) throws IOException {
        File newFile = new File(file.getPath());
        File parent = newFile.getParentFile();
        if (parent != null)
            parent.mkdirs();
        try (FileWriter fw = new FileWriter(newFile, append);
                BufferedWriter out = new BufferedWriter(fw)) {
            for (String s : file.getLines()) {
                out.write(s);
                out.newLine();
            }
            out.flush();
        }
    }

    /** {@inheritDoc}. */
    @Override
    public void log(String msg) {
        System.out.println(msg);
    }

    /** {@inheritDoc}. */
    @Override
    public void log(String fmt, Object... obj) {
        System.out.println(String.format(fmt, obj));
    }

    /** {@inheritDoc}. */
    @Override
    public boolean canHotReload() {
        return true;
    }

    /** {@inheritDoc}. */
    @Override
    public void setFrameBufferSize(float f, float g) {
        frameBufferSizeX = f;
        frameBufferSizeY = g;
    }

    /** {@inheritDoc}. */
    @Override
    public int getFrameBufferWidth() {
        return (int) frameBufferSizeX;
    }

    /** {@inheritDoc}. */
    @Override
    public int getFrameBufferHeight() {
        return (int) frameBufferSizeY;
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

    /** {@inheritDoc}. */
    public void processInputQueue() {
        Runnable runnable;
        while ((runnable = INPUT_QUEUE.poll()) != null) {
            runnable.run();
        }
    }
}
