package ixdar.gui.ui.code;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.text.ColorText;
import ixdar.gui.Pane;
import ixdar.gui.ui.actions.Action;
import ixdar.gui.ui.text.HyperString;
import ixdar.scenes.Scene;

/** Shared shader and model source rows. Wrapped tokens keep the source line's actions. */
public abstract class CodePane extends Pane {
    public final BiFunction<String, Palette, List<ColorText<?>>> colorizer;
    public final Scene canvas;
    public int hoverLineIndex = -1;

    /**
     * Create the scrollable source area for a scene.
     * @param id viewport name
     * @param canvas host of this pane
     * @param colorizer syntax rules for a line of source
     */
    protected CodePane(String id, Scene canvas, BiFunction<String, Palette, List<ColorText<?>>> colorizer) {
        super(id, () -> canvas.active, null);
        this.colorizer = colorizer;
        this.canvas = canvas;
        scrollBox.clearRows();
    }

    @Override
    public HyperString rows() {
        return scrollBox.text;
    }

    /**
     * Cache token layout until the palette or the line's selection changes.
     * @param index source line shared by every fragment of this statement
     * @param source text to highlight
     * @param selected whether the line contributes to the current selection
     * @param click selection action, absent for noninteractive lines
     */
    public void addSource(int index, String source, BooleanSupplier selected, Action click) {
        addSource(index, palette -> colorizer.apply(source, palette), selected, click, "");
    }

    /**
     * Keep the selected line's explanation in the same wrapped, clickable word as its tokens.
     * @param index shared hover index for all lines of the statement
     * @param tokens source spans in the current palette
     * @param selected whether the statement is displayed
     * @param click action for the entire line, or null
     * @param explanation muted suffix shown only on selection
     */
    public void addSource(int index, Function<Palette, List<ColorText<?>>> tokens, BooleanSupplier selected,
            Action click, String explanation) {
        ColorText<Object> phrase = new ColorText<>();
        scrollBox.text.addDynamicWord(() -> {
            Palette palette = canvas.palette;
            boolean active = selected.getAsBoolean();
            boolean hovered = hoverLineIndex == index && !active;
            Object style = active ? palette.highlight : hovered ? palette.hovered(palette.highlight) : palette;
            if (phrase.data != style) {
                phrase.resetText();
                phrase.data = style;
                phrase.dirty = true;
                for (var token : tokens.apply(palette)) {
                    for (int part = 0; part < token.text.size(); part++) {
                        phrase.addWord(token.text.get(part), active ? palette.highlight
                                : hovered ? palette.hovered(palette.highlight) : token.color.get(part));
                    }
                }
                if (active && !explanation.isEmpty()) {
                    phrase.addWord(explanation, palette.mutedText);
                }
            }
            return phrase;
        }, canvas.palette.text, () -> {
            if (click != null) {
                hoverLineIndex = index;
            }
        }, () -> {
            if (hoverLineIndex == index) {
                hoverLineIndex = -1;
            }
        }, click);
    }
}
