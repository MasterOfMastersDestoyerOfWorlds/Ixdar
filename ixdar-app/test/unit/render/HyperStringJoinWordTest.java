package unit.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ixdar.graphics.cameras.Camera2D;
import ixdar.graphics.render.text.ColorText;
import ixdar.graphics.render.text.Font;
import ixdar.gui.ui.Drawing;
import ixdar.gui.ui.text.HyperString;
import ixdar.gui.ui.text.HyperWord;
import ixdar.gui.ui.text.TextBox;
import ixdar.platform.Platform;
import ixdar.platform.Platforms;
import ixdar.platform.gl.GL;
import ixdar.platform.input.Keys;
import unit.GlStandIn;

/**
 * Words appended with {@link HyperString#joinWord} wrap with the run they join: they share a row
 * whenever the run fits the view, and a run wider than the view still wraps word by word.
 */
class HyperStringJoinWordTest {

    private static final float ROW = Drawing.FONT_HEIGHT_PIXELS;

    private static final int VIEW_HEIGHT = 1000;

    private static final int PAIRS = 12;

    private static final int WORDS_PER_PAIR = 4;

    private static final float EXACT = 0f;

    private Platform suitePlatform;

    private GL suiteGl;

    /**
     * A GL stand-in so the font loads.
     */
    @BeforeEach
    void installGlStandIn() {
        suitePlatform = Platforms.get();
        suiteGl = Platforms.gl();
        Platforms.init(suitePlatform, GlStandIn.create());
    }

    /**
     * Put the suite's GL back.
     */
    @AfterEach
    void restoreSuiteGl() {
        Platforms.init(suitePlatform, suiteGl);
    }

    @Test
    void drawAStandaloneShortcutAtlasBetweenTextWords() {
        Font shortcut = new Font("keyglyphs.json", "keyglyphs.png");
        HyperString text = new HyperString();
        HyperWord left = text.addWord("hold", text.defaultColor);
        String key = String.valueOf(Keys.LEFT_SHIFT.glyph);
        text.addWordExact(key, text.defaultColor, null, null, null);
        HyperWord middle = text.getLastWord();
        middle.font = shortcut;
        HyperWord right = text.addWord("now", text.defaultColor);
        Camera2D camera = new Camera2D(1, 1, 1f, 0, 0, null);
        camera.updateView(0, 0, VIEW_HEIGHT, VIEW_HEIGHT);
        Font drawing = Drawing.getDrawing().font;
        drawing.drawHyperString(text, ROW, ROW, ROW, camera);
        assertSame(drawing, left.getFont());
        assertSame(shortcut, middle.getFont());
        assertSame(drawing, right.getFont());
        assertTrue(middle.drawnWidth > 0);
        assertEquals(middle.x + middle.drawnWidth, right.x, EXACT);
    }

    @Test
    void sharedDynamicTextKeepsIndependentFontsAndBounds() {
        HyperString text = new HyperString();
        ColorText<String> phrase = new ColorText<>("shared");
        Font override = new Font();
        text.addDynamicWord(() -> phrase);
        text.addDynamicWord(() -> phrase);
        text.getLastWord().setFont(override);
        layOut(text, VIEW_HEIGHT);
        HyperWord first = text.words.getFirst().subWords.getFirst();
        HyperWord next = text.words.getLast().subWords.getFirst();
        assertSame(Drawing.getDrawing().font, first.getFont());
        assertSame(override, next.getFont());
        assertEquals(first.drawnWidth, next.x, EXACT);
        Font changed = new Font();
        text.setFont(changed);
        layOut(text, VIEW_HEIGHT);
        assertSame(changed, first.getFont());
        assertSame(override, next.getFont());
    }

    @Test
    void aWordCanPinTheCurrentFontBeforeTheStringChanges() {
        HyperString text = new HyperString();
        Font original = new Font();
        text.setFont(original);
        HyperWord inherited = text.addWord("inherited", text.defaultColor);
        HyperWord pinned = text.addWord("pinned", text.defaultColor);
        assertSame(original, inherited.getFont());
        pinned.setFont(original);
        text.setFont(null);
        assertSame(Font.DEFAULT_FONT, inherited.getFont());
        assertSame(original, pinned.getFont());
        pinned.setFont(null);
        assertSame(Font.DEFAULT_FONT, pinned.getFont());
    }

    @Test
    void adjacentWordsUseTheirOwnMetricsAndInheritAgainWhenCleared() {
        Font drawing = Drawing.getDrawing().font;
        Font inherited = new Font();
        Font override = new Font();
        override.loadMetrics();
        override.fontHeight *= 2;
        HyperString text = new HyperString();
        String label = "pair";
        HyperWord first = text.addWord(label, text.defaultColor);
        HyperWord next = text.addWord(label, text.defaultColor);
        next.setFont(override);
        text.setFont(inherited);
        layOut(text, VIEW_HEIGHT);
        assertSame(inherited, first.getFont());
        assertSame(override, next.getFont());
        assertTrue(first.drawnWidth > 0);
        assertEquals(first.drawnWidth / 2, next.drawnWidth, EXACT);
        float total = first.drawnWidth + next.drawnWidth;
        assertEquals(total, text.getWidthPixels(), EXACT);
        Camera2D camera = new Camera2D(1, 1, 1f, 0, 0, null);
        camera.updateView(0, 0, VIEW_HEIGHT, VIEW_HEIGHT);
        drawing.drawHyperString(text, total / 2, ROW, ROW, camera);
        assertEquals(0f, first.x, EXACT);
        assertEquals(first.drawnWidth, next.x, EXACT);
        assertSame(override, next.getFont());
        next.setFont(null);
        layOut(text, VIEW_HEIGHT);
        assertSame(inherited, next.getFont());
        text.setFont(null);
        layOut(text, VIEW_HEIGHT);
        assertSame(drawing, next.getFont());
    }

    @Test
    void splitPiecesKeepTheWordOverride() {
        HyperString text = new HyperString();
        Font override = new Font();
        HyperWord word = text.addWord("unbroken", text.defaultColor);
        word.setFont(override);
        text.wrap();
        layOut(text, word.advance(ROW) / 2);
        assertTrue(text.words.size() > 1);
        for (HyperWord piece : text.words) {
            assertSame(override, piece.getFont());
        }
    }

    @Test
    void caretPlacementUsesTheLastGlyphButRespectsATypedSpace() {
        TextBox input = new TextBox("test", () -> true, null);
        input.focused = true;
        input.append("abc");
        HyperString row = input.rows();
        layOut(row, VIEW_HEIGHT);
        HyperWord word = row.words.getFirst();
        HyperWord caret = row.words.getLast();
        assertEquals(word.y, caret.y, EXACT);
        assertEquals(word.x + word.drawnWidth - caret.drawnWidth, caret.glyphX(), EXACT);
        assertEquals(word.y + ROW * TextBox.CARET_RISE, caret.glyphY(), EXACT);
        input.append(" ");
        row = input.rows();
        layOut(row, VIEW_HEIGHT);
        assertEquals(row.words.getFirst().drawnWidth, row.words.getLast().glyphX(), EXACT);
    }

    @Test
    void aRunThatFitsMovesToTheNextRowWhole() {
        HyperString bar = new HyperString();
        for (int pair = 0; pair < PAIRS; pair++) {
            HyperWord key = bar.addWord("double-click " + pair + ":", bar.defaultColor);
            bar.joinWord(key, "does it", bar.defaultColor);
        }
        bar.wrap();
        int rows = layOut(bar, widthOf(bar, 0, WORDS_PER_PAIR) * 3);
        assertTrue(rows > 1, "twelve pairs wrap in a view three pairs wide");
        for (int index = 1; index < bar.words.size(); index++) {
            HyperWord word = bar.words.get(index);
            if (word.joinsPrevious) {
                assertEquals(bar.words.get(index - 1).y, word.y, EXACT,
                        "a wrap fell inside a run at word " + index + " '" + word.charSequence + "'");
            }
        }
    }

    @Test
    void aRunWiderThanTheViewWrapsWordByWord() {
        HyperString bar = new HyperString();
        HyperWord first = bar.addWord("one", bar.defaultColor);
        bar.joinWord(first, "two three four five six seven eight", bar.defaultColor);
        bar.wrap();
        int rows = layOut(bar, widthOf(bar, 0, 2));
        assertTrue(rows > 1, "the run spread over rows instead of running off the view");
    }

    /**
     * Lay {@code text} out from the top of a view {@code width} pixels wide.
     *
     * @param text  the string
     * @param width view width in pixels
     * @return rows the text took
     */
    private static int layOut(HyperString text, float width) {
        Camera2D camera = new Camera2D(1, 1, 1f, 0, 0, null);
        camera.updateView(0, 0, (int) Math.ceil(width), VIEW_HEIGHT);
        return text.setLineOffsetFromTopRow(camera, 0, 0f, ROW);
    }

    /**
     * Drawn width of words {@code from} up to {@code to} at the row height.
     *
     * @param text the string
     * @param from first word
     * @param to   word after the last
     * @return width in pixels
     */
    private static float widthOf(HyperString text, int from, int to) {
        float width = 0f;
        for (int index = from; index < to; index++) {
            width += text.words.get(index).advance(ROW);
        }
        return width;
    }
}
