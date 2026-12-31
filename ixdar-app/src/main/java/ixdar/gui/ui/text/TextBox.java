package ixdar.gui.ui.text;

import java.util.function.BooleanSupplier;

import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.Palette;
import ixdar.gui.Pane;
import ixdar.gui.ui.actions.Action;
import ixdar.platform.Clock;
import ixdar.platform.Compat;
import ixdar.scenes.Scene;
import ixdar.scenes.main.Toggle;

/** A wrapped input prompt, optionally preceded by the terminal's output. */
public class TextBox extends Pane {
    public static final String CARET = "|";
    public static final float BLINK_SECONDS = 0.5f;
    public static final float CARET_RISE = 0.1f;
    public static final Action NO_ACTION = () -> { };
    public float lastEdit;
    public String value = "";
    public String placeholder = "";
    public boolean focused;
    public HyperString history;

    /**
     * Create an input pane with either local or shared panel focus.
     * @param id viewport name
     * @param shown whether the pane is visible
     * @param focus shared focus toggle, or null for local focus
     */
    public TextBox(String id, BooleanSupplier shown, Toggle focus) {
        super(id, shown, focus);
    }

    /**
     * Append typed text and keep the insertion point in view.
     * @param text characters from the platform
     */
    public void append(String text) {
        lastEdit = Clock.time();
        value += text;
        scrollBox.scrollToEndPending = true;
    }

    /**
     * Delete one code point or the last word with its surrounding spaces.
     * @param word whether Control is held
     */
    public void backspace(boolean word) {
        lastEdit = Clock.time();
        if (word) {
            value = Compat.stripTrailing(value);
            int space = value.lastIndexOf(" ");
            value = space < 0 ? "" : Compat.stripTrailing(value.substring(0, space));
        } else if (!value.isEmpty()) {
            value = value.substring(0, value.offsetByCodePoints(value.length(), -1));
        }
        scrollBox.scrollToEndPending = true;
    }

    @Override
    public HyperString rows() {
        HyperString rows = new HyperString();
        if (history != null) {
            rows.addHyperString(history);
            rows.newLine();
        }
        Palette palette = Scene.activePalette();
        boolean active = focus == null ? focused : focus.value;
        if (!value.isEmpty()) {
            String[] words = value.split(" ", -1);
            for (int index = 0; index < words.length; index++) {
                String text = index == words.length - 1 ? words[index] : words[index] + " ";
                if (!text.isEmpty()) {
                    rows.addWordExact(text, palette.text, NO_ACTION, NO_ACTION, null);
                }
            }
        }
        if (active) {
            boolean visible = (int) ((Clock.time() - lastEdit) / BLINK_SECONDS) % 2 == 0;
            HyperWord caret = new HyperWord(CARET, visible ? palette.text : Color.TRANSPARENT,
                    NO_ACTION, NO_ACTION, null) {
                @Override
                public float advance(float height) {
                    float advance = super.advance(height);
                    return joinsPrevious ? advance / 2 : advance;
                }

                @Override
                public float glyphX() {
                    return joinsPrevious ? x - drawnWidth : x;
                }

                @Override
                public float glyphY() {
                    return y + rowHeight * CARET_RISE;
                }
            };
            caret.joinsPrevious = !value.isEmpty() && !value.endsWith(" ");
            rows.addWordExact(caret);
        }
        if (value.isEmpty()) {
            rows.addWord(placeholder, palette.mutedText);
        }
        rows.wrap();
        return rows;
    }
}
