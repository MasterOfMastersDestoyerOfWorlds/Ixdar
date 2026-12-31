package ixdar.automation;

import java.io.IOException;
import java.nio.file.Path;

import com.google.gson.JsonObject;

import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.platform.LaunchProperties;
import ixdar.platform.Platforms;

public class AutomationPortFile {
    public static final String TMP_DIRECTORY = "tmp";
    public static final String RECORD_DIRECTORY = "automation";
    public static final String RECORD_SUFFIX = ".json";

    /**
     * The checkout the JVM was launched from, as every path the program reads or writes resolves.
     *
     * @return absolute path to the checkout root, {@link MeshLoader#checkoutRoot()}
     */
    public static Path checkoutRoot() {
        return MeshLoader.checkoutRoot();
    }

    /**
     * This process's own record under {@code tmp/automation/}, one file per scene, so two
     * scenes in one checkout never overwrite each other's port.
     *
     * @return path to {@code tmp/automation/<pid>.json} under {@link #checkoutRoot()}
     */
    public static Path location() {
        return checkoutRoot().resolve(TMP_DIRECTORY).resolve(RECORD_DIRECTORY)
                .resolve(ProcessHandle.current().pid() + RECORD_SUFFIX);
    }

    /**
     * Publish the bound port with pid, scene, headless flag and launcher, rewriting the
     * port-less record ixdar-cli wrote at launch. Failures are ignored.
     *
     * @param port     the port the automation server actually bound
     * @param scene    the scene id the JVM was started with
     * @param headless whether the scene runs off-screen rather than in a desktop window
     */
    public static void write(int port, String scene, boolean headless) {
        Path file = location();
        JsonObject record = new JsonObject();
        record.addProperty("port", port);
        record.addProperty("pid", ProcessHandle.current().pid());
        record.addProperty("scene", scene == null ? "" : scene);
        record.addProperty("headless", headless);
        record.addProperty("launcher", LaunchProperties.cliLauncher());
        try {
            Platforms.files().local().createDirectories(file.getParent());
            Platforms.files().local().writeString(file, record + "\n");
            Platforms.files().local().deleteOnExit(file);
        } catch (IOException unwritable) {
        }
    }

    /**
     * Remove this process's record so a later CLI call does not chase a dead scene.
     * Failures are ignored.
     */
    public static void delete() {
        try {
            Platforms.files().local().deleteIfExists(location());
        } catch (IOException undeletable) {
        }
    }
}
