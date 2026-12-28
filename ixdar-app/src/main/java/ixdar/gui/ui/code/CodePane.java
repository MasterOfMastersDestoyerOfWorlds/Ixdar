package ixdar.gui.ui.code;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.text.ColorText;
import ixdar.gui.ui.actions.Action;
import ixdar.gui.ui.menu.MenuScrollBox;
import ixdar.scenes.Scene;

/** Shared shader and model source rows. Wrapped tokens keep the source line's actions. */
public class CodePane {
    public final MenuScrollBox codeBox;
    public final BiFunction<String, Palette, List<ColorText<?>>> colorizer;
    public final Scene canvas;
    public int hoverLineIndex = -1;
    public boolean showCode = true;

    /**
     * Create the scrollable source area for a scene.
     * @param id viewport name
     * @param canvas host of this pane
     * @param colorizer syntax rules for a line of source
     */
    public CodePane(String id, Scene canvas, BiFunction<String, Palette, List<ColorText<?>>> colorizer) {
        this.colorizer = colorizer;
        this.canvas = canvas;
        codeBox = new MenuScrollBox(id, () -> showCode && canvas.active);
        codeBox.clearRows();
    }

    /**
     * Cache token layout until the palette or the line's selection changes.
     * @param index source line shared by every fragment of this statement
     * @param source text to highlight
     * @param selected whether the line contributes to the current selection
     * @param click selection action, absent for noninteractive lines
     */
    public void addSource(int index, String source, BooleanSupplier selected, Action click) {
        ColorText<Object> phrase = new ColorText<>();
        codeBox.text.addDynamicWord(() -> {
            Palette palette = canvas.palette;
            boolean active = selected.getAsBoolean();
            boolean hovered = hoverLineIndex == index && !active;
            Object style = active ? palette.highlight : hovered ? palette.hovered(palette.highlight) : palette;
            if (phrase.data != style) {
                phrase.resetText();
                phrase.data = style;
                phrase.dirty = true;
                for (var token : colorizer.apply(source, palette)) {
                    for (int part = 0; part < token.text.size(); part++) {
                        phrase.addWord(token.text.get(part), active ? palette.highlight
                                : hovered ? palette.hovered(palette.highlight) : token.color.get(part));
                    }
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
