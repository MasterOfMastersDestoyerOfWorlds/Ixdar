
package ixdar.graphics.render.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.joml.Vector2f;

import ixdar.graphics.cameras.Camera;
import ixdar.graphics.cameras.Camera2D;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.sdf.SDFTexture;
import ixdar.gui.ui.text.HyperString;
import ixdar.gui.ui.text.HyperWord;
import ixdar.platform.Platforms;

public class Font {
    public static final String RES = "res";
    public static final String FONT_ATLAS_INIT_FAILED = "Font atlas init failed";
    public static final float DEFAULT_ATLAS_SIZE_PX = 32f;
    public static final int DEFAULT_MAX_TEXT_WIDTH = 64;
    public static final float BASELINE_OFFSET_RATIO = 0.25f;
    public static final double FLOOR_EPSILON = 0.0001;
    public static final float MEDIAN_MAX_MIP_LEVEL = 4f;

    public static final Font DEFAULT_FONT = new Font();
    private static final String ATLAS_JSON_PATH = "opensans.json";
    private static final String ATLAS_IMAGE_PATH = "opensans.png";
    private static final String KEY_GLYPHS_JSON_PATH = "keyglyphs.json";
    private static final String KEY_GLYPHS_IMAGE_PATH = "keyglyphs.png";
    public Map<Character, Glyph> glyphs;
    public float fontHeight;
    public float fontWidth;
    public int maxTextWidth;
    private final String jsonPath;
    private final String imagePath;
    private boolean metricsRequested;
    private float distanceRange;
    private final Map<Integer, SDFTexture> textures = new HashMap<>();

    private float pxPerEm;
    private float ascenderPx;
    private float descenderPx;
    private Map<Integer, Map<Integer, Float>> kerningEm;

    /**
     * The key glyph atlas ({@link ixdar.platform.input.Keys#glyph}), a second texture whose glyphs
     * share this font's em, drawn for the characters {@link #glyphs} lacks; {@code null} in the
     * key glyph font itself.
     */
    private Font keyGlyphs;

    /**
     * Describe OpenSans and its shortcut atlas without touching the platform.
     */
    public Font() {
        this(ATLAS_JSON_PATH, ATLAS_IMAGE_PATH);
        keyGlyphs = new Font(KEY_GLYPHS_JSON_PATH, KEY_GLYPHS_IMAGE_PATH);
    }

    /**
     * Describe a standalone MSDF font from platform resources without a secondary shortcut atlas.
     * @param jsonPath atlas metrics resource
     * @param imagePath atlas texture resource
     */
    public Font(String jsonPath, String imagePath) {
        this.jsonPath = jsonPath;
        this.imagePath = imagePath;
    }

    /** Request glyph metrics once. GPU textures are local to the rendering context. */
    public void loadMetrics() {
        if (metricsRequested || !Platforms.isInitialized()) {
            return;
        }
        metricsRequested = true;
        if (keyGlyphs != null) {
            keyGlyphs.loadMetrics();
        }
        Consumer<String> finish = json -> {
            try {
                if (json == null || json.isEmpty()) {
                    Platforms.get().log(FONT_ATLAS_INIT_FAILED);
                    return;
                }
                FontAtlasDTO root = Platforms.get().parseFontAtlas(json);
                if (root == null || root.atlas == null || root.metrics == null) {
                    Platforms.get().log(FONT_ATLAS_INIT_FAILED);
                    return;
                }
                FontAtlasData atlas = new FontAtlasData();
                atlas.width = root.atlas.width;
                atlas.height = root.atlas.height;
                atlas.sizePx = (float) root.atlas.size;
                float lineHeightEm = (float) root.metrics.lineHeight;
                atlas.derivedLineHeight = (atlas.sizePx > 0f ? atlas.sizePx * lineHeightEm : DEFAULT_ATLAS_SIZE_PX * lineHeightEm);
                this.glyphs = buildGlyphs(root);
                this.pxPerEm = atlas.sizePx;
                this.ascenderPx = (float) (atlas.sizePx * root.metrics.ascender);
                this.descenderPx = (float) (atlas.sizePx * root.metrics.descender);
                this.kerningEm = buildKerning(root);
                this.fontHeight = atlas.derivedLineHeight;
                this.fontWidth = atlas.sizePx;
                distanceRange = (float) root.atlas.distanceRange;
                this.maxTextWidth = DEFAULT_MAX_TEXT_WIDTH;
            } catch (Throwable e) {
                Platforms.get().log(FONT_ATLAS_INIT_FAILED);
            }
        };
        String source = Platforms.get().trySyncLoadSource(RES, jsonPath);
        if (source != null && !source.isEmpty()) {
            finish.accept(source);
        } else {
            Platforms.get().loadSourceAsync(RES, jsonPath, Platforms.gl().getPlatformID(), finish);
        }
    }

    /**
     * Compute the rendered pixel width of {@code text}, accounting for
     * kerning and taking the maximum across newline-separated lines.
     *
     * @param text source text (may contain {@code \n})
     * @return widest line's pixel width
     */
    public float getWidth(CharSequence text) {
        loadMetrics();
        if (glyphs == null) {
            return 0f;
        }
        float maxWidthPx = 0f;
        float lineAdvanceEm = 0f;
        int prevCodePoint = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                maxWidthPx = Math.max(maxWidthPx, lineAdvanceEm * pxPerEm);
                lineAdvanceEm = 0f;
                prevCodePoint = -1;
                continue;
            }
            if (c == '\r') {
                continue;
            }
            Glyph g = glyph(c);
            if (g == null) {
                prevCodePoint = -1;
                continue;
            }
            if (prevCodePoint != -1) {
                lineAdvanceEm += getKerningEm(prevCodePoint, c);
            }
            lineAdvanceEm += g.advance;
            prevCodePoint = c;
        }
        return Math.max(maxWidthPx, lineAdvanceEm * pxPerEm);
    }

    /**
     * Compute rendered pixel height as line count times {@link #fontHeight}.
     *
     * @param text source text (may contain {@code \n})
     * @return total pixel height for all lines
     */
    public int getHeight(CharSequence text) {
        loadMetrics();
        if (glyphs == null) {
            return 0;
        }
        int lines = 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                lines++;
            }
        }
        return Math.round(lines * fontHeight);
    }

    /**
     * Free the GL atlas texture.
     */
    public void dispose() {
        SDFTexture texture = textures.remove(Platforms.gl().getPlatformID());
        if (texture != null) {
            texture.texture.delete();
        }
        if (keyGlyphs != null) {
            keyGlyphs.dispose();
        }
    }

    private SDFTexture texture() {
        loadMetrics();
        if (glyphs == null) {
            return null;
        }
        int id = Platforms.gl().getPlatformID();
        if (!textures.containsKey(id)) {
            textures.put(id, null);
            Platforms.get().loadTexture(imagePath, id, image -> {
                SDFTexture texture = new SDFTexture(image);
                texture.setSharpCorners(true);
                texture.setPxRange(distanceRange);
                texture.setMedianMaxMipLevel(MEDIAN_MAX_MIP_LEVEL);
                textures.put(id, texture);
            });
        }
        return textures.get(id);
    }

    /**
     * Lay out a {@link HyperString} centered on {@code (x, y)} and draw all
     * its words (including dynamic sub-words) under a single SDF shader pass.
     *
     * @param hyperString text to render
     * @param x center x in world coordinates
     * @param y center y in world coordinates
     * @param height row height in pixels
     * @param camera 2D camera providing transform and z-index
     */
    public void drawHyperString(HyperString hyperString, float x, float y, float height, Camera2D camera) {
        for (int line = 0; line < hyperString.lines; line++) {
            hyperString.setLineOffsetCentered(camera, x, y - line * height, height, line);
        }
        ArrayList<HyperWord> words = new ArrayList<>();
        for (int lineNumber = 0; lineNumber < hyperString.lines; lineNumber++) {
            hyperString.draw();
            words.addAll(hyperString.getLine(lineNumber));
        }
        drawWords(words, height, camera);
    }

    /**
     * Lay out and draw multiple {@link HyperString}s at parallel positions
     * in consecutive runs of the same font.
     *
     * @param hyperStrings strings to render
     * @param xLoc center positions, one per string (must match length)
     * @param height row height in pixels
     * @param camera 2D camera providing transform and z-index
     */
    public void drawHyperStrings(ArrayList<HyperString> hyperStrings, ArrayList<Vector2f> xLoc, float height,
            Camera2D camera) {
        for (int j = 0; j < hyperStrings.size(); j++) {
            hyperStrings.get(j).anchor.set(xLoc.get(j).x, xLoc.get(j).y, 0f);
            hyperStrings.get(j).anchorCamera = null;
        }
        drawAnchoredStrings(hyperStrings, height, camera);
    }

    /**
     * Lay out each string centred on its anchor ({@link HyperString#layoutAtAnchor}) and draw the
     * shown ones in font runs; a hidden string is neither drawn nor registered for hover
     * and clicks.
     *
     * @param hyperStrings strings to render, each anchored in 2D or 3D
     * @param height       row height in pixels
     * @param camera       2D camera the strings are drawn through
     */
    public void drawAnchoredStrings(List<HyperString> hyperStrings, float height, Camera2D camera) {
        ArrayList<HyperWord> words = new ArrayList<>();
        for (HyperString hyperString : hyperStrings) {
            hyperString.layoutAtAnchor(camera, height);
            if (!hyperString.shown) {
                continue;
            }
            hyperString.draw();
            for (int lineNumber = 0; lineNumber < hyperString.lines; lineNumber++) {
                words.addAll(hyperString.getLine(lineNumber));
            }
        }
        drawWords(words, height, camera);
    }

    /**
     * Lay out a {@link HyperString} top-down starting at {@code row} with a
     * vertical scroll offset, draw the visible (non-culled, non-newline)
     * words in consecutive runs of the same font.
     *
     * @param hyperString text to render
     * @param row row index of the first line from the top
     * @param scrollOffsetY vertical scroll offset in pixels
     * @param height row height in pixels
     * @param camera 2D camera providing transform and z-index
     */
    public void drawHyperStringRows(HyperString hyperString, int row, float scrollOffsetY, float height,
            Camera2D camera) {

        hyperString.setLineOffsetFromTopRow(camera, row, scrollOffsetY, height);
        hyperString.draw();
        ArrayList<HyperWord> words = new ArrayList<>();
        for (int lineNumber = 0; lineNumber < hyperString.lines; lineNumber++) {
            for (HyperWord word : hyperString.getLine(lineNumber)) {
                if (!word.culled && !word.newLine) {
                    words.add(word);
                }
            }
        }
        drawWords(words, height, camera);
    }

    /**
     * Draw laid-out words in consecutive runs of the same font. If any is outlined, draw all outlines first, then all
     * fills, so no outline lands on a neighbouring glyph's fill.
     *
     * @param words  the words, laid out
     * @param height row height in pixels
     * @param camera camera providing the z-index
     */
    private void drawWords(List<HyperWord> words, float height, Camera camera) {
        ArrayList<HyperWord> parts = new ArrayList<>();
        boolean outlined = false;
        for (HyperWord word : words) {
            for (HyperWord part : word.subWords != null ? word.subWords : List.of(word)) {
                if (part.newLine) {
                    continue;
                }
                parts.add(part);
                outlined |= part.borderPixels > 0 && part.borderColor.toVector4f().w > 0;
            }
        }
        int[] layers = outlined ? new int[] { SDFTexture.LAYER_BORDER_ONLY, SDFTexture.LAYER_FILL_ONLY }
                : new int[] { SDFTexture.LAYER_FILL_OVER_BORDER };
        for (int layer : layers) {
            int start = 0;
            while (start < parts.size()) {
                Font font = parts.get(start).getFont();
                int end = start + 1;
                while (end < parts.size() && parts.get(end).getFont() == font) {
                    end++;
                }
                if (font.texture() != null) {
                    List<HyperWord> run = parts.subList(start, end);
                    font.drawLayer(font, run, layer, height, camera);
                    if (font.keyGlyphs != null && font.keyGlyphs.texture() != null && run.stream()
                            .flatMapToInt(part -> part.charSequence.chars())
                            .anyMatch(ch -> font.keyGlyphs.glyphs.containsKey((char) ch)
                                    && !font.glyphs.containsKey((char) ch))) {
                        font.drawLayer(font.keyGlyphs, run, layer, height, camera);
                    }
                }
                start = end;
            }
        }
    }

    /**
     * Draw a run using this font's metrics. Glyphs on the other atlas only advance the pen.
     * @param atlas text or shortcut atlas
     * @param parts consecutive words sharing a font
     * @param layer SDF layer to draw
     * @param height row height in pixels
     * @param camera camera providing the z-index
     */
    private void drawLayer(Font atlas, List<HyperWord> parts, int layer, float height, Camera camera) {
        float scale = height / fontHeight;
        float emPx = pxPerEm * scale;
        SDFTexture sdfTexture = atlas.texture();
        sdfTexture.setup(camera);
        sdfTexture.setLayer(layer);
        for (HyperWord part : parts) {
            sdfTexture.setWordBorder(part.borderColor, part.borderPixels);
            float originX = part.glyphX();
            float baselineY = part.glyphY() + ascenderPx * scale * BASELINE_OFFSET_RATIO;
            float penEm = 0f;
            int prevCodePoint = -1;
            for (int i = 0; i < part.charSequence.length(); i++) {
                char ch = part.charSequence.charAt(i);
                if (ch == '\n') {
                    baselineY -= fontHeight * scale;
                    penEm = 0f;
                    prevCodePoint = -1;
                    continue;
                }
                Glyph g = ch == '\r' ? null : glyph(ch);
                if (g == null) {
                    prevCodePoint = ch == '\r' ? prevCodePoint : -1;
                    continue;
                }
                penEm += prevCodePoint == -1 ? 0f : getKerningEm(prevCodePoint, ch);
                float width = (g.planeRight - g.planeLeft) * emPx;
                float glyphHeight = (g.planeTop - g.planeBottom) * emPx;
                if (width > 0 && glyphHeight > 0 && atlas.glyphs.get(ch) == g) {
                    sdfTexture.drawRegionNoSetup(originX + (penEm + g.planeLeft) * emPx,
                            baselineY + g.planeBottom * emPx, width, glyphHeight,
                            g.x, g.y, g.width, g.height, part.color, camera);
                }
                penEm += g.advance;
                prevCodePoint = ch;
            }
        }
        sdfTexture.cleanup(camera);
    }

    /**
     * The glyph drawn for {@code ch}: the text atlas's, else the {@link #keyGlyphs} atlas's.
     *
     * @param ch the character
     * @return its glyph, or {@code null} when neither atlas has it or the atlas is still loading
     */
    private Glyph glyph(char ch) {
        Glyph g = glyphs.get(ch);
        if (g == null && keyGlyphs != null && keyGlyphs.glyphs != null) {
            g = keyGlyphs.glyphs.get(ch);
        }
        return g;
    }

    private static Map<Character, Glyph> buildGlyphs(FontAtlasDTO root) {
        HashMap<Character, Glyph> map = new HashMap<>();
        if (root.glyphs == null)
            return map;
        for (FontAtlasDTO.GlyphEntry ge : root.glyphs) {
            if (ge.atlasBounds == null) {
                map.put((char) ge.unicode, new Glyph(0, 0, 0, 0, (float) ge.advance, 0f, 0f, 0f, 0f));
                continue;
            }
            int x = (int) Math.floor(ge.atlasBounds.left + FLOOR_EPSILON);
            int y = (int) Math.floor(ge.atlasBounds.bottom + FLOOR_EPSILON);
            int width = (int) Math.round(ge.atlasBounds.right - ge.atlasBounds.left);
            int height = (int) Math.round(ge.atlasBounds.top - ge.atlasBounds.bottom);
            if (width <= 0 || height <= 0)
                continue;
            char ch = (char) ge.unicode;
            float pl = ge.planeBounds != null ? (float) ge.planeBounds.left : 0f;
            float pb = ge.planeBounds != null ? (float) ge.planeBounds.bottom : 0f;
            float pr = ge.planeBounds != null ? (float) ge.planeBounds.right : 0f;
            float pt = ge.planeBounds != null ? (float) ge.planeBounds.top : 0f;
            map.put(ch, new Glyph(width, height, x, y, (float) ge.advance, pl, pb, pr, pt));
        }
        for (SpecialGlyphs specialGlyph : SpecialGlyphs.values()) {
            map.put(specialGlyph.getChar(), specialGlyph.glyph);
        }
        return map;
    }

    private static Map<Integer, Map<Integer, Float>> buildKerning(FontAtlasDTO root) {
        HashMap<Integer, Map<Integer, Float>> kerning = new HashMap<>();
        if (root.kerning == null)
            return kerning;
        for (FontAtlasDTO.KerningEntry ke : root.kerning) {
            int u1 = ke.unicode1;
            int u2 = ke.unicode2;
            float advEm = (float) ke.advance;
            kerning.computeIfAbsent(u1, k -> new HashMap<>()).put(u2, advEm);
        }
        return kerning;
    }

    private float getKerningEm(int prevCodePoint, int codePoint) {
        if (kerningEm == null)
            return 0f;
        Map<Integer, Float> m = kerningEm.get(prevCodePoint);
        if (m == null)
            return 0f;
        Float v = m.get(codePoint);
        return v != null ? v.floatValue() : 0f;
    }

    private static class FontAtlasData {
        int width;
        int height;
        float sizePx;
        float derivedLineHeight;
    }

}
