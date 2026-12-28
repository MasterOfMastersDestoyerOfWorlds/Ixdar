package ixdar.tools.review;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Evidence stays tied to the original source and camera even when the model changes. */
final class ReviewBook {
    public static final long MAGIC = 0x44534C4E4F544553L;
    public static final int VERSION = 2;
    public Map<String, String> sources = new LinkedHashMap<>();
    public List<ReviewCapture> captures = new ArrayList<>();
    public List<ReviewNote> notes = new ArrayList<>();
    public transient Path path;
    public byte[] baseline;

    enum Status { OPEN, REVIEW, DONE }

    /**
     * Read a complete revision. Never treat an unknown schema as an empty book.
     * @param model canonical DSL path
     * @return review document and its compare-and-swap token
     * @throws IOException for an unreadable or unsupported document
     */
    public static ReviewBook open(Path model) throws IOException {
        String name = model.getFileName().toString();
        Path file = model.resolveSibling(name.substring(0, name.lastIndexOf('.')) + ".dslnotes");
        byte[] raw = Files.exists(file) ? Files.readAllBytes(file) : null;
        ReviewBook book = new ReviewBook();
        if (raw != null) {
            try (ReviewReader reader = new ReviewReader(raw)) {
                book = reader.readBook();
            }
        }
        book.path = file;
        book.baseline = raw;
        return book;
    }

    /**
     * Serialize writers with the CLI using a stable inode, even across atomic replacement.
     * @param path destination
     * @param expected previously observed content
     * @param next complete replacement
     * @throws IOException if another writer changed the document or persistence failed
     */
    public static void replace(Path path, byte[] expected, byte[] next) throws IOException {
        try (FileChannel channel = FileChannel.open(Path.of(path + ".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE); var lock = channel.lock()) {
            if (!Arrays.equals(Files.exists(path) ? Files.readAllBytes(path) : null, expected)) {
                throw new IOException("External change. Reload before editing.");
            }
            Path temporary = Files.createTempFile(path.getParent(), ".review", ".tmp");
            try {
                Files.write(temporary, next);
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }

    /**
     * Publish one edit after checking the previous version.
     * @throws IOException if persistence failed
     */
    public void save() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ReviewWriter writer = new ReviewWriter(bytes)) {
            writer.writeBook(this);
        }
        byte[] next = bytes.toByteArray();
        replace(path, baseline, next);
        baseline = next;
    }
}
