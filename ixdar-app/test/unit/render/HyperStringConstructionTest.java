package unit.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.text.Font;
import ixdar.gui.ui.text.HyperString;
import ixdar.gui.ui.text.HyperWord;

/** Scene constructors build text before a graphics context exists. */
class HyperStringConstructionTest {
    @Test
    void customFontMeasuresWithoutOpeningAGraphicsContext() {
        HyperString text = new HyperString();
        HyperWord word = text.addWord("measure", Color.TRANSPARENT);
        word.font = new Font();
        assertTrue(word.advance(Font.DEFAULT_ATLAS_SIZE_PX) > 0);
        word.font = null;
        assertSame(Font.DEFAULT_FONT, word.getFont());
    }

    @Test
    void buildsAndReadsWordsWithoutGraphics() {
        HyperString text = new HyperString();
        List<String> lines = List.of("first", "second");
        text.addWord(lines.getFirst(), Color.TRANSPARENT);
        text.newLine();
        text.addWord(lines.getLast(), Color.TRANSPARENT);
        HyperString copy = new HyperString();
        copy.addHyperString(text);
        assertEquals(lines, copy.plainLines());
    }
}
