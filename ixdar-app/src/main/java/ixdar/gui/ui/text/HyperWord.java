package ixdar.gui.ui.text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import ixdar.graphics.cameras.Bounds;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.text.ColorText;
import ixdar.graphics.render.text.Font;
import ixdar.gui.ui.actions.Action;

public class HyperWord {
    public static final String WORD_BOUNDS_ID = "WORD";

    public final CharSequence charSequence;
    public Color color;
    /** Colour of the band drawn round the word's glyphs, {@link Color#TRANSPARENT} for none. */
    public Color borderColor = Color.TRANSPARENT;
    /** Width of that band outside the glyph edges, in screen pixels. */
    public float borderPixels;
    public Supplier<ColorText<?>> wordAction;
    public boolean isDynamic = false;
    public Action hoverAction;
    /** What a click on the word does; {@code null} for a word a click leaves alone. */
    public Action clickAction;
    /** Whether a click on the word does something: whether it was built with a {@link #clickAction}. */
    public boolean clickable;
    public boolean newLine = false;
    /**
     * Whether a wrap never falls between this word and the one before, so the two move to a new
     * row together; set by {@link HyperString#joinWord}. Only static words join.
     */
    public boolean joinsPrevious;
    public float yScreenOffset;
    public float xScreenOffset;
    public float rowHeight;
    /** Width as drawn on screen in pixels, set by {@link #setBounds}; hit tests use it. */
    public float drawnWidth;
    public Action clearHover;
    public float x;
    public float y;
    public Bounds viewBounds;
    public ArrayList<HyperWord> subWords;
    public boolean culled = false;
    /** Optional word-specific font. Null inherits the enclosing string's font. */
    public Font font;
    Font inheritedFont = Font.DEFAULT_FONT;
    private Font measuredWith;
    private ColorText<?> phrase;
    private int phraseRevision;
    private float width;

    /**
     * Build a static word with optional hover and click actions.
     *
     * @param word word text (typically with a trailing space)
     * @param c word color
     * @param hoverAction action invoked while hovered
     * @param clearHover action invoked when hover leaves
     * @param clickAction action invoked on click, {@code null} for none
     */
    public HyperWord(String word, Color c, Action hoverAction, Action clearHover, Action clickAction) {
        charSequence = word;
        color = c;
        this.hoverAction = hoverAction;
        this.clearHover = clearHover;
        this.clickAction = clickAction;
        clickable = clickAction != null;
        viewBounds = new Bounds(0, 0, 0, 0, WORD_BOUNDS_ID);
    }

    /**
     * Build a newline sentinel word (zero width, empty char stream).
     *
     * @param b {@code true} to mark this entry as a line break
     */
    public HyperWord(boolean b) {
        newLine = b;
        charSequence = "";
        this.width = 0;
        viewBounds = new Bounds(0, 0, 0, 0, WORD_BOUNDS_ID);
    }

    /**
     * Build a dynamic word whose text is supplied each frame; renders
     * {@code "?MissingWord?"} until the supplier produces sub-words.
     *
     * @param wordAction supplier returning the up-to-date colored phrase
     * @param c default color
     * @param hoverAction action invoked while hovered
     * @param clearHover action invoked when hover leaves
     * @param clickAction action invoked on click, {@code null} for none
     */
    public HyperWord(Supplier<ColorText<?>> wordAction, Color c, Action hoverAction, Action clearHover,
            Action clickAction) {
        String val = "?MissingWord?";
        charSequence = val;
        color = c;
        this.wordAction = wordAction;
        this.hoverAction = hoverAction;
        this.clearHover = clearHover;
        this.clickAction = clickAction;
        clickable = clickAction != null;
        viewBounds = new Bounds(0, 0, 0, 0, WORD_BOUNDS_ID);
        isDynamic = true;
    }

    /**
     * Cache the world and screen positions of this word, its drawn size and the containing view
     * rectangle, whose id names the view the word is drawn in. The hit-test rectangle is exactly
     * the drawn one.
     *
     * @param x world-space x of the bottom-left
     * @param y world-space y of the bottom-left
     * @param xScreen screen-space x of the bottom-left
     * @param yScreen screen-space y of the bottom-left
     * @param drawnWidth width of the word as drawn, in pixels
     * @param height row height in pixels
     * @param viewBounds clipping rectangle for hit-testing
     */
    public void setBounds(float x, float y, float xScreen, float yScreen, float drawnWidth, float height,
            Bounds viewBounds) {
        this.x = x;
        this.y = y;
        this.xScreenOffset = xScreen;
        this.yScreenOffset = yScreen;
        this.drawnWidth = drawnWidth;
        this.viewBounds.update(viewBounds);
        this.viewBounds.id = viewBounds.id;
        this.rowHeight = height;
    }

    /**
     * Locate the first glyph independently of the word's hit box.
     * @return horizontal origin in pixels
     */
    public float glyphX() {
        return x;
    }

    /**
     * Locate the glyphs without shifting the row used for scrolling.
     * @return vertical origin in pixels
     */
    public float glyphY() {
        return y;
    }

    /**
     * Override the enclosing string's font without loading graphics resources.
     * @param font word font, or null to inherit
     */
    public void setFont(Font font) {
        this.font = font;
    }

    /**
     * Resolve the font for measurement and drawing.
     * @return the word's own font or its enclosing string's font
     */
    public Font getFont() {
        return font == null ? inheritedFont : font;
    }

    /**
     * Cache the atlas advance until the word's font or graphics context changes.
     * @param height row height in pixels
     * @return scaled advance in pixels
     */
    public float advance(float height) {
        Font selected = getFont();
        if (measuredWith != selected) {
            width = selected.getWidth(charSequence);
            if (selected.fontHeight <= 0) {
                return 0;
            }
            measuredWith = selected;
        }
        return height / selected.fontHeight * width;
    }

    /**
     * Fire {@link #clearHover} when the cursor is no longer inside this word
     * (or any of its dynamic sub-words).
     *
     * @param normalizedPosX cursor x in screen-normalized coordinates
     * @param normalizedPosY cursor y in screen-normalized coordinates
     */
    public void calculateClearHover(float normalizedPosX, float normalizedPosY) {
        if (subWords != null && !subWords.isEmpty()) {
            boolean insideAny = false;
            for (HyperWord child : subWords) {
                if (!child.newLine &&
                        (normalizedPosX > child.xScreenOffset && normalizedPosX < child.xScreenOffset + child.drawnWidth) &&
                        (normalizedPosY > child.yScreenOffset && normalizedPosY < child.yScreenOffset + child.rowHeight)
                        &&
                        child.viewBounds.contains(normalizedPosX, normalizedPosY)) {
                    insideAny = true;
                    break;
                }
            }
            if (!insideAny) {
                clearHover.perform();
            }
        }
        if (!newLine && !(normalizedPosX > xScreenOffset && normalizedPosX < xScreenOffset + drawnWidth &&
                normalizedPosY > yScreenOffset && normalizedPosY < yScreenOffset + rowHeight)) {
            clearHover.perform();
        }
    }

    /**
     * Fire {@link #hoverAction} when the cursor is inside this word and the
     * containing view bounds; recurses into dynamic sub-words.
     *
     * @param normalizedPosX cursor x in screen-normalized coordinates
     * @param normalizedPosY cursor y in screen-normalized coordinates
     */
    public void calculateHover(float normalizedPosX, float normalizedPosY) {
        if (subWords != null && !subWords.isEmpty()) {
            for (HyperWord child : subWords) {
                child.calculateHover(normalizedPosX, normalizedPosY);
            }
        }
        if (!newLine && normalizedPosX > xScreenOffset && normalizedPosX < xScreenOffset + drawnWidth &&
                normalizedPosY > yScreenOffset && normalizedPosY < yScreenOffset + rowHeight
                && viewBounds.contains(normalizedPosX, normalizedPosY)) {
            hoverAction.perform();
        }
    }

    /**
     * The plain text of this word as last drawn: a dynamic word's sub-words once a frame has
     * supplied them, its placeholder before.
     *
     * @return the drawn text
     */
    @Override
    public String toString() {
        if (subWords == null) {
            return (String) charSequence;
        }
        StringBuilder drawn = new StringBuilder();
        for (HyperWord child : subWords) {
            drawn.append(child.charSequence);
        }
        return drawn.toString();
    }

    /**
     * Fire {@link #clickAction}, if any, when the cursor is inside this word and the
     * containing view bounds; recurses into dynamic sub-words.
     *
     * @param normalizedPosX cursor x in screen-normalized coordinates
     * @param normalizedPosY cursor y in screen-normalized coordinates
     */
    public void click(float normalizedPosX, float normalizedPosY) {
        if (subWords != null && !subWords.isEmpty()) {
            for (HyperWord child : subWords) {
                child.click(normalizedPosX, normalizedPosY);
            }
        }
        if (clickAction != null && !newLine && normalizedPosX > xScreenOffset
                && normalizedPosX < xScreenOffset + drawnWidth
                && normalizedPosY > yScreenOffset && normalizedPosY < yScreenOffset + rowHeight
                && viewBounds.contains(normalizedPosX, normalizedPosY)) {
            clickAction.perform();
        }
    }

    /**
     * Keep layout local to this word even when several words share a supplied phrase.
     *
     * @return current per-token sub-word list
     */
    public List<HyperWord> parts() {
        if (wordAction == null) {
            return List.of(this);
        }
        ColorText<?> colorText = wordAction.get();
        int revision = colorText.revision();
        if (phrase != colorText || phraseRevision != revision) {
            phrase = colorText;
            phraseRevision = revision;
            subWords = new ArrayList<>();
            int i = 0;
            for (String textPart : colorText.text) {
                HyperWord part = new HyperWord(textPart + " ", colorText.color.get(i), hoverAction, clearHover,
                        clickAction);
                part.borderColor = borderColor;
                part.borderPixels = borderPixels;
                subWords.add(part);
                i++;
                if (i >= colorText.color.size()) {
                    i = 0;
                }
            }
        }
        for (HyperWord part : subWords) {
            part.inheritedFont = getFont();
        }
        return subWords;
    }

}
