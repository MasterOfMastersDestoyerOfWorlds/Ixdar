package ixdar.tools.review;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Big-endian, length-prefixed review evidence shared with the offline editor. */
final class ReviewWriter extends DataOutputStream {
    ReviewWriter(ByteArrayOutputStream bytes) {
        super(bytes);
    }

    /**
     * Write a complete book, retaining the order of sources, strokes and threads.
     * @param book current review
     * @throws IOException if the output cannot be written
     */
    public void writeBook(ReviewBook book) throws IOException {
        writeLong(ReviewBook.MAGIC);
        writeInt(ReviewBook.VERSION);
        writeInt(book.sources.size());
        for (var source : book.sources.entrySet()) {
            text(source.getKey());
            text(source.getValue());
        }
        writeInt(book.captures.size());
        for (ReviewCapture capture : book.captures) {
            text(capture.image);
            text(capture.revision);
            camera(capture.camera);
            writeInt(capture.strokes.size());
            for (ReviewStroke stroke : capture.strokes) {
                writeFloat(stroke.hue);
                writeInt(stroke.points.size());
                for (float[] point : stroke.points) {
                    writeFloat(point[0]);
                    writeFloat(point[1]);
                }
            }
        }
        writeInt(book.notes.size());
        for (ReviewNote note : book.notes) {
            note.write(this);
        }
    }

    /**
     * Store UTF-8 with a four-byte length.
     * @param text content
     * @throws IOException on write failure
     */
    public void text(String text) throws IOException {
        byte[] encoded = text.getBytes(StandardCharsets.UTF_8);
        writeInt(encoded.length);
        write(encoded);
    }

    /**
     * Store a camera when the evidence has one.
     * @param camera optional pose
     * @throws IOException on write failure
     */
    public void camera(ReviewCamera camera) throws IOException {
        writeBoolean(camera != null);
        if (camera != null) {
            camera.write(this);
        }
    }
}
