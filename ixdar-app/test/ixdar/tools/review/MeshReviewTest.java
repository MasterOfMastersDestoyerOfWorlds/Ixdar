package ixdar.tools.review;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.graphics.cameras.Camera3D;
import ixdar.graphics.render.color.Palettes;
import ixdar.gui.ui.code.GLSLColorizer;
import ixdar.gui.ui.code.DslColorizer;
import ixdar.tools.ControlHint;

class MeshReviewTest {
    private static final String CURVE_CALL = "float_curve(points=\"0,-2, 1,3\")";
    private static final String ORIGINAL = "source";
    private static final String EXTERNAL = "external";

    @Test
    void galleryScrollsBothWaysWithFractionalSwipesAndWheel() {
        ReviewGallery gallery = new ReviewGallery(null);
        gallery.bar.visibleLength = 200;
        gallery.bar.contentLength = 500;
        gallery.scroll(-0.5, 0, 100);
        assertEquals(50f, gallery.bar.scrollOffset);
        gallery.scroll(0.25, -0.01, 100);
        assertEquals(25f, gallery.bar.scrollOffset);
        gallery.scroll(0, -1, 100);
        assertEquals(125f, gallery.bar.scrollOffset);
        gallery.scroll(2, 0, 100);
        assertEquals(0f, gallery.bar.scrollOffset);
    }

    @Test
    void annotationsKeepIndependentHistoriesAndAdvertiseControls() {
        ReviewCapture first = new ReviewCapture("a.png", ORIGINAL, null, List.of());
        AnnotationTool drawing = new AnnotationTool(null, first);
        AnnotationTool other = new AnnotationTool(null, new ReviewCapture("b.png", ORIGINAL, null, List.of()));
        drawing.before = drawing.ink;
        drawing.ink = List.of(new ReviewStroke(0, List.of(new float[]{0, 1})));
        assertTrue(drawing.onRelease(0, 0, false));
        assertFalse(other.undo());
        assertTrue(drawing.undo());
        assertTrue(drawing.ink.isEmpty());
        assertTrue(drawing.redo());
        assertEquals(1, drawing.ink.size());
        assertTrue(first.strokes.isEmpty());
        List<ControlHint> controls = new ArrayList<>();
        drawing.addControls(controls);
        assertTrue(controls.stream().anyMatch(hint -> hint.controlHeld && hint.action != null));
        assertTrue(controls.stream().anyMatch(hint -> hint.shiftHeld && hint.controlHeld));
    }

    @Test
    void dslCallsLiteralsAndCommentsHaveSeparateColours() {
        var palette = Palettes.DARK;
        var tokens = DslColorizer.colorize("def part(x=1) # example", palette);
        assertEquals(palette.accent, GLSLColorizer.colorize("#version 300 es", palette).getFirst().color.getFirst());
        assertEquals(palette.text, GLSLColorizer.colorize("def", palette).getFirst().color.getFirst());
        assertEquals(palette.accent, tokens.getFirst().color.getFirst());
        assertTrue(tokens.stream().anyMatch(token -> token.color.contains(palette.success)));
        assertTrue(tokens.stream().anyMatch(token -> token.color.contains(palette.headingText)));
        assertEquals(palette.mutedText, tokens.getLast().color.getFirst());
    }

    @Test
    void plotMappingExpandsOncePerDragAndRetainsTheRangeAcrossPreviews() {
        Matcher matcher = ReviewCurve.CALL.matcher(CURVE_CALL);
        assertTrue(matcher.find());
        ReviewCurve curve = new ReviewCurve(matcher, null);
        curve.bounds.update(100, 20, 220, 120);
        curve.padding = 10;
        var first = curve.points.getFirst();
        var last = curve.points.getLast();
        assertEquals(110, curve.screen(first).x);
        assertEquals(30, curve.screen(first).y);
        assertEquals(310, curve.screen(last).x);
        assertEquals(130, curve.screen(last).y);
        curve.beginDrag(first, 110, 30);
        curve.move(first, 60, 160);
        float expanded = first.y;
        assertTrue(first.x < 0 && expanded > 3);
        assertTrue(curve.screen(first).x >= 110 && curve.screen(first).y <= 130);
        curve.move(first, 60, 160);
        assertEquals(expanded, first.y);
        curve.move(first, 210, 80);
        assertEquals(0.5f, first.x);
        assertEquals(0.5f, first.y);
        ReviewCurve reloaded = new ReviewCurve(matcher, curve);
        assertEquals(curve.upper, reloaded.upper);
        assertEquals(curve.lower, reloaded.lower);
    }

    @Test
    void radiusPlotsKeepAbsoluteHeightsAcrossEdits() {
        Matcher matcher = ReviewCurve.CALL.matcher("float_curve(points=\"0,0.2, 0.5,0.8, 1,0.2\")");
        assertTrue(matcher.find());
        ReviewCurve curve = new ReviewCurve(matcher, null);
        assertEquals(0.2f, curve.unit(curve.points.getFirst()).y);
        assertEquals(0.8f, curve.unit(curve.points.get(1)).y);
        curve.bounds.update(0, 0, 220, 120);
        curve.padding = 10;
        var peak = curve.points.get(1);
        curve.beginDrag(peak, 114, 91);
        curve.move(peak, 114, 51);
        assertEquals(0.5f, peak.x);
        assertEquals(0.4f, curve.unit(curve.points.get(1)).y);
        assertEquals(0.2f, curve.unit(curve.points.getLast()).y);
    }

    @Test
    void curveEditsPreserveCommentsScaleAndSurroundingSource() {
        String source = "# " + CURVE_CALL + "\r\nradius = " + CURVE_CALL + ".closure # end\r\n";
        Matcher matcher = ReviewCurve.CALL.matcher(source);
        assertTrue(matcher.find());
        assertTrue(matcher.find());
        ReviewCurve curve = new ReviewCurve(matcher, null);
        assertEquals(1, curve.unit(curve.points.getLast()).y);
        curve.points.getLast().y = 2;
        assertEquals(source.substring(0, curve.start) + "0.0,-2.0, 1.0,2.0" + source.substring(curve.end),
                curve.replace(source));
        curve.points.getLast().x = 0;
        assertThrows(IllegalArgumentException.class, () -> curve.replace(source));
        assertTrue(matcher.find());
        assertNull(matcher.group(1));
        assertFalse(matcher.find());
    }

    @Test
    void noteHeightIncludesWrappedTextRepliesAndAttachmentRows() {
        ReviewNote note = new ReviewNote("123456", null);
        assertEquals(3, new NoteLayout(note, 0, 5, String::length).rows);
        note.attachments.add("one.png");
        assertEquals(5, new NoteLayout(note, 0, 5, String::length).rows);
        note.replies.add(new ReviewEntry("ok"));
        assertEquals(7, new NoteLayout(note, 0, 5, String::length).rows);
        note.status = ReviewBook.Status.DONE;
        assertEquals(8, new NoteLayout(note, 0, 5, String::length).rows);
        note.attachments.clear();
        assertEquals(6, new NoteLayout(note, 0, 5, String::length).rows);
    }

    @Test
    void wrapsMeasuredRowsWithoutSplittingSurrogates() {
        ReviewNote note = new ReviewNote("iiiiW\n😀x", null);
        NoteLayout layout = new NoteLayout(note, 0, 4, text -> text.indexOf('W') >= 0 || text.indexOf(0x1F600) >= 0 ? text.length() + 2 : text.length());
        assertEquals(List.of("iiii", "W", "😀", "x"), layout.body);
    }

    @Test
    void legacyScreenshotLinksCanBeEditedAndDetached(@TempDir Path directory) throws IOException {
        Path model = directory.resolve("old.dsl");
        ReviewBook book = ReviewBook.open(model);
        String oldImage = "old.png";
        String newImage = "new.png";
        book.sources.put(ORIGINAL, ORIGINAL);
        ReviewNote note = new ReviewNote("nose", new ReviewAnchor(ORIGINAL, oldImage, null, -1, -1, -1,
                null, null, null, List.of("source/nose_ball"), List.of()));
        note.attachments = null;
        book.notes.add(note);
        book.save();
        book = ReviewBook.open(model);
        assertEquals(List.of(oldImage), book.notes.getFirst().attachments);
        book.notes.getFirst().attachments.add(newImage);
        book.save();
        book = ReviewBook.open(model);
        assertEquals(List.of(oldImage, newImage), book.notes.getFirst().attachments);
        book.notes.getFirst().attachments.clear();
        book.save();
        assertTrue(ReviewBook.open(model).notes.getFirst().attachments.isEmpty());
    }

    @Test
    void originalEvidenceAndRepliesSurviveReopenAndStaleWriter(@TempDir Path directory) throws IOException {
        Path model = directory.resolve("test.dsl");
        ReviewBook book = ReviewBook.open(model);
        ReviewAnchor anchor = new ReviewAnchor("v1", "first.png", null, 1, 2, 3,
                new int[]{2, 4, 8}, new float[]{0.25f, 0.25f, 0.5f}, new float[]{0, 1, 2}, List.of("tower"), List.of(1));
        ReviewNote note = new ReviewNote("Move", anchor);
        book.notes.add(note);
        book.sources.put(anchor.revision, ORIGINAL);
        book.captures.add(new ReviewCapture(anchor.capture, anchor.revision, null,
                List.of(new ReviewStroke(0, List.of(new float[]{1, 2})))));
        book.save();
        ReviewBook stale = ReviewBook.open(model);
        note.text = "Move twice";
        note.replies.add(new ReviewEntry("Moved"));
        note.status = ReviewBook.Status.REVIEW;
        note.transition();
        assertEquals(ReviewBook.Status.DONE, note.status);
        note.transition();
        book.save();
        assertThrows(IOException.class, stale::save);
        ReviewBook loaded = ReviewBook.open(model);
        assertEquals(note.id, loaded.notes.getFirst().id);
        assertEquals(note.text, loaded.notes.getFirst().text);
        ReviewNote restored = loaded.notes.getFirst();
        assertEquals(note.history.size(), restored.history.size());
        for (int index = 0; index < note.history.size(); index++) {
            assertEquals(note.history.get(index).time, restored.history.get(index).time);
            assertEquals(note.history.get(index).text, restored.history.get(index).text);
        }
        assertEquals(ReviewBook.Status.OPEN, loaded.notes.getFirst().status);
        assertEquals(note.replies.getFirst().text, restored.replies.getFirst().text);
        assertEquals(note.replies.getFirst().time, restored.replies.getFirst().time);
        assertArrayEquals(anchor.triangle, restored.anchor.triangle);
        assertArrayEquals(anchor.barycentric, restored.anchor.barycentric);
        assertArrayEquals(anchor.position, restored.anchor.position);
        assertEquals(anchor.tags, restored.anchor.tags);
        assertEquals(anchor.lines, restored.anchor.lines);
        loaded.save();
        assertArrayEquals(book.baseline, loaded.baseline);
        assertEquals(1, loaded.captures.getFirst().strokes.size());
        ReviewCapture current = loaded.captures.getFirst();
        ReviewCapture previous = stale.captures.getFirst();
        current.replaceInk(previous, List.of());
        assertThrows(IOException.class, () -> current.replaceInk(previous, previous.strokes));
        Files.writeString(model, EXTERNAL);
        assertThrows(IOException.class, () -> ReviewBook.replace(model, ORIGINAL.getBytes(StandardCharsets.UTF_8),
                "edited".getBytes(StandardCharsets.UTF_8)));
        assertEquals(EXTERNAL, Files.readString(model));
    }

    @Test
    void offlineEditorReadsViewerEvidenceAndWritesReplies(@TempDir Path directory) throws Exception {
        Path model = directory.resolve("offline.dsl");
        ReviewBook book = ReviewBook.open(model);
        Camera3D camera = new Camera3D(new Vector3f(0, 0, 3f), -90f, 0f);
        ReviewCamera pose = new ReviewCamera(camera, true);
        book.sources.put(ORIGINAL, ORIGINAL);
        String name = "image.dslnotes.png";
        ReviewStroke stroke = new ReviewStroke(0.25f, new ArrayList<>());
        stroke.append(0.25f, 0.5f);
        stroke.append(1f, 0.5f);
        book.captures.add(new ReviewCapture(name, ORIGINAL, pose, List.of(stroke)));
        ReviewNote note = new ReviewNote("Move eye", new ReviewAnchor(ORIGINAL, name, pose, 1, 2, 3,
                new int[]{2, 4, 8}, new float[]{0.25f, 0.25f, 0.5f}, new float[]{0, 1, 2}, List.of("eye"), List.of(1)));
        note.attachments.add(name);
        book.notes.add(note);
        book.save();
        String reply = "Fixed 🧊";
        Process cli = new ProcessBuilder("python3", "-m", "ixdar_automation_cli.notes", "reply",
                model.toString(), note.id, reply).directory(Path.of("..").toFile()).redirectErrorStream(true).start();
        String log = new String(cli.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, cli.waitFor(), log);
        ReviewBook updated = ReviewBook.open(model);
        ReviewNote edited = updated.notes.getFirst();
        assertEquals(reply, edited.replies.getFirst().text);
        edited.replies.clear();
        updated.save();
        assertArrayEquals(book.baseline, updated.baseline);
    }

    @Test
    void binarySidecarRejectsTruncationAndUnsupportedVersions(@TempDir Path directory) throws IOException {
        Path model = directory.resolve("binary.dsl");
        ReviewBook book = ReviewBook.open(model);
        String snapshot = "mesh 🧊".repeat(20000);
        book.sources.put(ORIGINAL, snapshot);
        book.save();
        assertEquals(snapshot, ReviewBook.open(model).sources.get(ORIGINAL));
        byte[] bytes = Files.readAllBytes(book.path);
        assertEquals("DSLNOTES", new String(bytes, 0, Long.BYTES, StandardCharsets.US_ASCII));
        Files.write(book.path, Arrays.copyOf(bytes, bytes.length - 1));
        assertThrows(IOException.class, () -> ReviewBook.open(model));
        bytes[Long.BYTES] = 1;
        Files.write(book.path, bytes);
        assertThrows(IOException.class, () -> ReviewBook.open(model));
        assertArrayEquals(bytes, Files.readAllBytes(book.path));
    }

    @Test
    void matchesMovedStatementsWithoutReusingFaceNumbersOrAmbiguousNames() {
        String placement = "column = transform_geometry()";
        String original = "shape = cylinder()\n" + placement;
        String owner = "placed/column";
        ReviewAnchor anchor = new ReviewAnchor("base", "original.png", null, 1, 2, 3,
                null, null, null, List.of(owner), List.of(1, 2));
        ReviewNote note = new ReviewNote("Check placement", anchor);
        String[] moved = ("# header\n" + original).split(MeshReview.LINE_BREAK);
        List<String> candidates = List.of("renumbered/column");
        Map<Integer, List<String>> objects = Map.of(2, candidates, 3, candidates);
        assertEquals(candidates, note.associate("moved", original, moved, objects));
        List<String> duplicate = List.of(owner, "second");
        assertTrue(note.associate("duplicate", original, moved, Map.of(2, duplicate, 3, duplicate)).isEmpty());
        assertEquals("Ambiguous anchor", note.warning);
        moved[2] = placement.replace("column", "renamed");
        assertTrue(note.associate("rename", original, moved, Map.of(2, duplicate, 3, duplicate)).isEmpty());
        assertEquals("Changed geometry", note.warning);
        assertTrue(note.associate("removed", original, moved, Map.of()).isEmpty());
        assertEquals("Missing anchor", note.warning);
        assertEquals(anchor, note.anchor);
    }
}
