package ixdar.platform.file;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/** Disk access for desktop windows, headless scenes and JVM tools. */
public final class LocalFiles implements PlatformFiles {
    public static final LocalFiles INSTANCE = new LocalFiles();

    private static final String LOCK_SUFFIX = ".lock";
    private static final String TEMP_SUFFIX = ".tmp";

    private LocalFiles() {
    }

    /** {@inheritDoc}. */
    @Override
    public LocalFiles local() {
        return this;
    }

    /** {@inheritDoc}. */
    @Override
    public byte[] readAllBytes(Path path) throws IOException {
        return Files.readAllBytes(path);
    }

    /**
     * Read UTF-8 text.
     * @param path filesystem location
     * @return file contents
     * @throws IOException when filesystem access fails
     */
    public String readString(Path path) throws IOException {
        return Files.readString(path);
    }

    /**
     * Read UTF-8 lines.
     * @param path filesystem location
     * @return file contents
     * @throws IOException when filesystem access fails
     */
    public List<String> readAllLines(Path path) throws IOException {
        return Files.readAllLines(path);
    }

    /**
     * Open a UTF-8 writer owned by the caller.
     * @param path filesystem location
     * @return open writer
     * @throws IOException when filesystem access fails
     */
    public BufferedWriter newBufferedWriter(Path path) throws IOException {
        return Files.newBufferedWriter(path);
    }

    /**
     * Open a UTF-8 reader owned by the caller.
     * @param path filesystem location
     * @return open reader
     * @throws IOException when filesystem access fails
     */
    public BufferedReader newBufferedReader(Path path) throws IOException {
        return Files.newBufferedReader(path);
    }

    /**
     * Open a directory stream owned by the caller.
     * @param path filesystem location
     * @return direct children
     * @throws IOException when filesystem access fails
     */
    public Stream<Path> list(Path path) throws IOException {
        return Files.list(path);
    }

    /**
     * Open a recursive stream owned by the caller.
     * @param path filesystem location
     * @return entries including the root
     * @throws IOException when filesystem access fails
     */
    public Stream<Path> walk(Path path) throws IOException {
        return Files.walk(path);
    }

    /**
     * Resolve symbolic links.
     * @param path filesystem location
     * @return canonical path
     * @throws IOException when filesystem access fails
     */
    public Path realPath(Path path) throws IOException {
        return path.toRealPath();
    }

    /**
     * Read the modification timestamp in milliseconds.
     * @param path filesystem location
     * @return milliseconds since the epoch
     * @throws IOException when filesystem access fails
     */
    public long modifiedMillis(Path path) throws IOException {
        return Files.getLastModifiedTime(path).toMillis();
    }

    /**
     * Read the size in bytes.
     * @param path filesystem location
     * @return byte count
     * @throws IOException when filesystem access fails
     */
    public long size(Path path) throws IOException {
        return Files.size(path);
    }

    /**
     * Create missing directories.
     * @param path filesystem location
     * @throws IOException when filesystem access fails
     */
    public void createDirectories(Path path) throws IOException {
        Files.createDirectories(path);
    }

    /**
     * Delete a required file.
     * @param path filesystem location
     * @throws IOException when filesystem access fails
     */
    public void delete(Path path) throws IOException {
        Files.delete(path);
    }

    /**
     * Delete a file if present.
     * @param path filesystem location
     * @return whether a file was deleted
     * @throws IOException when filesystem access fails
     */
    public boolean deleteIfExists(Path path) throws IOException {
        return Files.deleteIfExists(path);
    }

    /**
     * Replace binary contents.
     * @param path filesystem location
     * @param data content to write
     * @throws IOException when filesystem access fails
     */
    public void write(Path path, byte[] data) throws IOException {
        Files.write(path, data);
    }

    /**
     * Replace UTF-8 contents.
     * @param path filesystem location
     * @param data content to write
     * @throws IOException when filesystem access fails
     */
    public void writeString(Path path, String data) throws IOException {
        Files.writeString(path, data);
    }

    /**
     * Append to an existing file.
     * @param path filesystem location
     * @param data content to write
     * @throws IOException when filesystem access fails
     */
    public void append(Path path, byte[] data) throws IOException {
        Files.write(path, data, StandardOpenOption.APPEND);
    }

    /**
     * Copy a file over the destination.
     * @param path filesystem location
     * @param destination target file
     * @return destination path
     * @throws IOException when filesystem access fails
     */
    public Path copyReplacing(Path path, Path destination) throws IOException {
        return Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
    }

    /** {@inheritDoc}. */
    @Override
    public boolean exists(Path path) {
        return Files.exists(path);
    }

    /** {@inheritDoc}. */
    @Override
    public boolean isRegularFile(Path path) {
        return Files.isRegularFile(path);
    }

    /** {@inheritDoc}. */
    @Override
    public boolean isDirectory(Path path) {
        return Files.isDirectory(path);
    }

    /** {@inheritDoc}. */
    @Override
    public boolean isWritable(Path path) {
        return Files.isWritable(path);
    }

    /** {@inheritDoc}. */
    @Override
    public long lastModified(Path path) {
        return path.toFile().lastModified();
    }

    /**
     * Schedule cleanup on JVM exit.
     * @param path filesystem location
     */
    public void deleteOnExit(Path path) {
        path.toFile().deleteOnExit();
    }

    /** {@inheritDoc}. */
    @Override
    public Path resourcePath(String name) {
        return Path.of("./src/main/resources", name);
    }

    /** {@inheritDoc}. */
    @Override
    public boolean createIfAbsent(Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            createDirectories(parent);
        }
        return path.toFile().createNewFile();
    }

    /** {@inheritDoc}. */
    @Override
    public Path[] entries(Path directory) {
        try (Stream<Path> paths = list(directory)) {
            return paths.toArray(Path[]::new);
        } catch (IOException unavailable) {
            return new Path[0];
        }
    }

    /**
     * Replace under a stable lock shared with external writers.
     * @param path destination
     * @param expected bytes last read, or null for an absent file
     * @param next replacement data
     * @throws IOException on conflicts or write failure
     */
    public void replaceIfUnchanged(Path path, byte[] expected, byte[] next) throws IOException {
        try (FileChannel channel = FileChannel.open(Path.of(path + LOCK_SUFFIX),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE); var lock = channel.lock()) {
            if (!Arrays.equals(Files.exists(path) ? Files.readAllBytes(path) : null, expected)) {
                throw new IOException("External change. Reload before editing.");
            }
            writeAtomically(path, next, true);
        }
    }

    /**
     * Publish a new file via a neighbouring temporary file.
     * @param path destination
     * @param data replacement contents
     * @param strict refuse a non-atomic move when the filesystem lacks support
     * @throws IOException on failure to write or move
     */
    public void writeAtomically(Path path, byte[] data, boolean strict) throws IOException {
        Path temporary = Files.createTempFile(path.toAbsolutePath().getParent(), ".ixdar", TEMP_SUFFIX);
        try {
            Files.write(temporary, data);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                if (strict) {
                    throw unsupported;
                }
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean isReadable(Path path) {
        return Files.isReadable(path);
    }

    /**
     * Open a local binary stream.
     * @param path source file
     * @return stream owned by the caller
     * @throws IOException when the file cannot be opened
     */
    public InputStream newInputStream(Path path) throws IOException {
        return Files.newInputStream(path);
    }

    /**
     * Create an empty file in the system temporary directory.
     * @param prefix filename prefix
     * @param suffix filename suffix
     * @return file to be removed by the caller
     * @throws IOException when creation fails
     */
    public Path createTempFile(String prefix, String suffix) throws IOException {
        return Files.createTempFile(prefix, suffix);
    }

    /**
     * Write lines with the host line separator, creating missing parent directories.
     * @param path destination file
     * @param lines text without line endings
     * @param append retain existing content when true
     * @throws IOException when the destination cannot be written
     */
    public void writeLines(Path path, List<String> lines, boolean append) throws IOException {
        if (path.getParent() != null) {
            createDirectories(path.getParent());
        }
        Files.write(path, lines, StandardOpenOption.CREATE,
                append ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING);
    }

    /**
     * Verify and atomically publish the sibling dylibs of a Maven native bundle under a private lock.
     * @param loader class loader that owns the native resource
     * @param group Maven group of the bundle
     * @param bundle artifact id and resource directory
     * @param library mapped JNI library filename
     * @param root cache directory for this library family
     * @return absolute path to the verified library
     * @throws IOException if the bundle or cache cannot be used
     * @throws URISyntaxException if the JAR location is invalid
     */
    public Path cacheMacLibraries(ClassLoader loader, String group, String bundle, String library, Path root)
            throws IOException, URISyntaxException {
        if (!bundle.matches("[a-zA-Z0-9_-]+") || !library.matches("[a-zA-Z0-9_-]+[.]dylib")) {
            throw new IOException("Invalid native bundle or library name");
        }
        URL resource = resourceUrl(loader, bundle + '/' + library);
        if (resource == null || !(resource.openConnection() instanceof JarURLConnection connection)) {
            throw new IOException("No native JAR for " + bundle);
        }
        Path jar = Path.of(connection.getJarFileURL().toURI());
        try (FileSystem archive = FileSystems.newFileSystem(jar)) {
            if (!Files.isRegularFile(archive.getPath(bundle, library))) {
                throw new IOException("Native library missing from " + bundle);
            }
            Properties artifact = new Properties();
            try (var input = Files.newInputStream(archive.getPath("/META-INF/maven", group,
                    bundle, "pom.properties"))) {
                artifact.load(input);
            }
            String version = artifact.getProperty("version");
            if (version == null || !version.matches("[0-9]+(?:[.][0-9]+)*")) {
                throw new IOException("Unknown native artifact version");
            }
            Path cache = root.resolve(version).resolve(bundle).toAbsolutePath();
            var privateMode = PosixFilePermissions.fromString("rwx------");
            Files.createDirectories(cache, PosixFilePermissions.asFileAttribute(privateMode));
            if (!Files.isDirectory(cache, LinkOption.NOFOLLOW_LINKS)
                    || !Files.getPosixFilePermissions(cache).equals(privateMode)) {
                throw new IOException("Native cache must be private");
            }
            try (FileChannel channel = FileChannel.open(cache.resolve(LOCK_SUFFIX), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                    FileLock lock = channel.lock();
                    var files = Files.newDirectoryStream(archive.getPath(bundle), "*.dylib")) {
                for (Path source : files) {
                    Path target = cache.resolve(source.getFileName().toString());
                    if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
                            && Files.mismatch(source, target) == -1) {
                        continue;
                    }
                    Path pending = Files.createTempFile(cache, "extract-", TEMP_SUFFIX);
                    try {
                        Files.copy(source, pending, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE,
                                StandardCopyOption.REPLACE_EXISTING);
                    } finally {
                        Files.deleteIfExists(pending);
                    }
                }
            }
            return cache.resolve(library);
        }
    }
}
