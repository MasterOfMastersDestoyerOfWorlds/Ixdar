package ixdar.platform.file;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;

/** Bundled resources and optional disk access. A browser has no local filesystem. */
public interface PlatformFiles {
    PlatformFiles BUNDLED = new PlatformFiles() { };

    /**
     * Resolve a logical resource name for browsing or editing.
     * @param name relative resource name
     * @return a path in this backend
     */
    default Path resourcePath(String name) {
        return Path.of(name);
    }

    /**
     * Create an empty file and missing parent folders without truncating existing data.
     * @param path destination
     * @return whether the file was created
     * @throws IOException when creation fails or storage is read-only
     */
    default boolean createIfAbsent(Path path) throws IOException {
        throw new IOException("Cannot create a local file on this platform: " + path);
    }

    /**
     * Require local storage for an explicit disk operation.
     * @return the active disk backend
     * @throws IOException when the platform has no local filesystem
     */
    default LocalFiles local() throws IOException {
        throw new IOException("Local files are unavailable on this platform");
    }

    /**
     * Check for a filesystem entry.
     * @param path filesystem location
     * @return whether an entry exists
     */
    default boolean exists(Path path) {
        return false;
    }

    /**
     * Check for a directory.
     * @param path filesystem location
     * @return whether the entry is a directory
     */
    default boolean isDirectory(Path path) {
        return false;
    }

    /**
     * Check for a regular file.
     * @param path filesystem location
     * @return whether the entry is a regular file
     */
    default boolean isRegularFile(Path path) {
        return false;
    }

    /**
     * Check for read access.
     * @param path filesystem location
     * @return whether reading is allowed
     */
    default boolean isReadable(Path path) {
        return false;
    }

    /**
     * Check for write access.
     * @param path filesystem location
     * @return whether writing is allowed
     */
    default boolean isWritable(Path path) {
        return false;
    }

    /**
     * Read a timestamp for reload polling, using zero for unavailable files.
     * @param path filesystem location
     * @return milliseconds since the epoch, or zero
     */
    default long lastModified(Path path) {
        return 0;
    }

    /**
     * List menu entries, treating unavailable directories as empty.
     * @param directory folder to inspect
     * @return children in filesystem order
     */
    default Path[] entries(Path directory) {
        return new Path[0];
    }

    /**
     * Read binary data.
     * @param path filesystem location
     * @return file contents
     * @throws IOException when filesystem access fails
     */
    default byte[] readAllBytes(Path path) throws IOException {
        throw new IOException("Cannot read a local file on this platform: " + path);
    }

    /**
     * Open a bundled resource.
     * @param name classpath name
     * @return stream owned by the caller, or null when missing
     */
    default InputStream resource(String name) {
        return PlatformFiles.class.getClassLoader().getResourceAsStream(name);
    }

    /**
     * Find a bundled resource using the build or application class loader.
     * @param loader class loader that owns the resource
     * @param name resource path
     * @return resource location or null when missing
     */
    default URL resourceUrl(ClassLoader loader, String name) {
        return loader.getResource(name);
    }
}
