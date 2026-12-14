package ixdar.platform;

/**
 * The one class that reads JVM system properties: facts the JVM reports and the inputs a launch
 * passes with {@code -D}. Every other setting belongs in the DSL; checkstyle refuses a property read
 * anywhere else, so a new launch input is added here, with who sets it.
 */
public final class LaunchProperties {

    public static final String USER_HOME = "user.home";

    public static final String WORKING_DIRECTORY = "user.dir";

    public static final String OS_NAME = "os.name";

    public static final String MODEL = "ixdar.model";

    public static final String DATA_ROOT = "ixdar.data.root";

    public static final String ASSET_REPO_ROOT = "ixdar.asset.repo.root";

    public static final String HEADLESS = "ixdar.headless";

    public static final String HEADLESS_SIZE = "ixdar.headless.size";

    public static final String HEADLESS_SCALE = "ixdar.headless.scale";

    public static final String AUTOMATION_PORT = "ixdar.automation.port";

    public static final String CLI_LAUNCHER = "ixdar.automation.launcher";

    public static final String CROSS_FIELD = "parametrization.scene.cf";

    public static final String SKILL_DIRECTORY = "skill.dir";

    public static final String DSL_EXPORT = "dsl.export";

    public static final String DSL_REQUIRE_WATERTIGHT = "dsl.requireWatertight";

    private LaunchProperties() {
    }

    /**
     * The user's home directory, set by the JVM.
     *
     * @return {@value #USER_HOME}
     */
    public static String userHome() {
        return System.getProperty(USER_HOME);
    }

    /**
     * The directory the JVM was started in, set by the JVM from the launcher's working directory
     * (tests overwrite it to stand in another checkout).
     *
     * @return {@value #WORKING_DIRECTORY}, or {@code "."} when unset
     */
    public static String workingDirectory() {
        return System.getProperty(WORKING_DIRECTORY, ".");
    }

    /**
     * The operating system's name, set by the JVM.
     *
     * @return {@value #OS_NAME}, or empty when unset
     */
    public static String osName() {
        return System.getProperty(OS_NAME, "");
    }

    /**
     * The model a model scene opens first (a catalogue token, a {@code .dsl} or a mesh path), set by
     * an F5 launch entry's {@code vmArgs}, {@code ixdar-cli} and the snapshot route.
     *
     * @return {@value #MODEL}, or {@code null} when the scene's default applies
     */
    public static String model() {
        return System.getProperty(MODEL);
    }

    /**
     * This machine's data root, where data kept out of the repositories lives, set on the launch
     * command line; the {@code IXDAR_DATA_ROOT} variable is the usual way.
     *
     * @return {@value #DATA_ROOT}, or {@code null} when unset
     */
    public static String dataRoot() {
        return System.getProperty(DATA_ROOT);
    }

    /**
     * The IxdarAssets checkout root, set on the launch command line ahead of the
     * {@code IXDAR_ASSET_REPO_ROOT} variable.
     *
     * @return {@value #ASSET_REPO_ROOT}, or {@code null} when unset
     */
    public static String assetRepoRoot() {
        return System.getProperty(ASSET_REPO_ROOT);
    }

    /**
     * Whether the scene runs off screen, set by {@code ixdar-cli} (run-scene, launch, mesh-viewer).
     *
     * @return true when {@value #HEADLESS} is {@code true}
     */
    public static boolean headless() {
        return Boolean.getBoolean(HEADLESS);
    }

    /**
     * The headless window's side in window pixels, set by {@code ixdar-cli} when a capture needs
     * another size.
     *
     * @param fallback the size when unset
     * @return {@value #HEADLESS_SIZE}, or {@code fallback}
     */
    public static int headlessSize(int fallback) {
        return Integer.getInteger(HEADLESS_SIZE, fallback);
    }

    /**
     * The headless framebuffer's scale over the window, set by {@code ixdar-cli} when a capture needs
     * another display scale.
     *
     * @param fallback the scale when unset
     * @return {@value #HEADLESS_SCALE}, or {@code fallback}
     */
    public static float headlessScale(float fallback) {
        String scale = System.getProperty(HEADLESS_SCALE);
        return scale == null ? fallback : Float.parseFloat(scale);
    }

    /**
     * The port the automation server listens on, set by {@code ixdar-cli run-scene} so concurrent
     * scenes do not collide.
     *
     * @param fallback the port when unset
     * @return {@value #AUTOMATION_PORT}, or {@code fallback}
     */
    public static int automationPort(int fallback) {
        return Integer.getInteger(AUTOMATION_PORT, fallback);
    }

    /**
     * Which launcher started the JVM, set by {@code ixdar-cli} so its port record says who owns the
     * process.
     *
     * @return {@value #CLI_LAUNCHER}, or empty when F5 or another launcher started it
     */
    public static String cliLauncher() {
        return System.getProperty(CLI_LAUNCHER, "");
    }

    /**
     * A reference cross-field file the parametrization examination scene loads over its own, set by
     * that scene's launch entry.
     *
     * @return {@value #CROSS_FIELD}, or {@code null} when the scene uses its own cross field
     */
    public static String crossFieldPath() {
        return System.getProperty(CROSS_FIELD);
    }

    /**
     * The skill directory {@code ValidateDsl} checks a graph against, set on its command line.
     *
     * @return {@value #SKILL_DIRECTORY}, or empty when unset
     */
    public static String skillDirectory() {
        return System.getProperty(SKILL_DIRECTORY, "");
    }

    /**
     * Where {@code ValidateDsl} writes the validated graph's mesh, set on its command line.
     *
     * @return {@value #DSL_EXPORT}, or {@code null} when nothing is exported
     */
    public static String dslExport() {
        return System.getProperty(DSL_EXPORT);
    }

    /**
     * Whether {@code ValidateDsl} fails a graph whose mesh has boundary edges, set on its command
     * line.
     *
     * @return true when {@value #DSL_REQUIRE_WATERTIGHT} is {@code true}
     */
    public static boolean dslRequireWatertight() {
        return Boolean.getBoolean(DSL_REQUIRE_WATERTIGHT);
    }
}
