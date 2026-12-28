package ixdar.tools.review;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reads only the versioned binary format, with all lengths checked against the remaining file. */
final class ReviewReader extends DataInputStream {
    ReviewReader(byte[] bytes) {
        super(new ByteArrayInputStream(bytes));
    }

    /**
     * Decode one document, rejecting duplicate identities and unknown revisions.
     * @return the review with all evidence resolved
     * @throws IOException for malformed, truncated or unsupported files
     */
    public ReviewBook readBook() throws IOException {
        if (readLong() != ReviewBook.MAGIC || readInt() != ReviewBook.VERSION) {
            throw new IOException("Unsupported .dslnotes format. The original was left untouched.");
        }
        ReviewBook book = new ReviewBook();
        for (int left = count(); left > 0; left--) {
            if (book.sources.put(text(), text()) != null) {
                throw new IOException("Duplicate source revision");
            }
        }
        Set<String> images = new HashSet<>();
        for (int left = count(); left > 0; left--) {
            ReviewCapture capture = new ReviewCapture(text(), text(), camera(), List.of());
            if (!book.sources.containsKey(capture.revision) || !images.add(capture.image)) {
                throw new IOException("Invalid capture");
            }
            for (int strokes = count(); strokes > 0; strokes--) {
                ReviewStroke stroke = new ReviewStroke(readFloat(), new ArrayList<>());
                for (int points = count(); points > 0; points--) {
                    stroke.points.add(new float[]{readFloat(), readFloat()});
                }
                capture.strokes.add(stroke);
            }
            book.captures.add(capture);
        }
        Set<String> ids = new HashSet<>();
        for (int left = count(); left > 0; left--) {
            ReviewNote note = new ReviewNote(this);
            if (!ids.add(note.id)) {
                throw new IOException("Duplicate review note");
            }
            if (!book.sources.containsKey(note.anchor.revision)) {
                throw new IOException("Invalid review thread");
            }
            book.notes.add(note);
        }
        if (available() != 0) {
            throw new IOException("Trailing review data");
        }
        return book;
    }

    /**
     * Read a byte length or collection size.
     * @return nonnegative length bounded by the remaining evidence
     * @throws IOException for an invalid size
     */
    public int count() throws IOException {
        int size = readInt();
        if (size < 0 || size > available()) {
            throw new IOException("Invalid review length");
        }
        return size;
    }

    /**
     * Decode a length-prefixed UTF-8 string, including full DSL snapshots.
     * @return decoded text
     * @throws IOException for bad lengths or invalid UTF-8
     */
    public String text() throws IOException {
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(readNBytes(count()))).toString();
    }

    /**
     * Read an optional camera pose.
     * @return pose or null for an unpositioned note
     * @throws IOException on incomplete evidence
     */
    public ReviewCamera camera() throws IOException {
        return readBoolean() ? new ReviewCamera(this) : null;
    }
}
