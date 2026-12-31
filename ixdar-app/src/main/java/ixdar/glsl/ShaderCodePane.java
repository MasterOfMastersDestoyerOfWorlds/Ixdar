package ixdar.glsl;

import ixdar.gui.ui.code.CodePane;

import java.util.ArrayList;
import java.util.Map;

import org.joml.Vector2f;

import ixdar.scenes.Scene;
import ixdar.graphics.cameras.Bounds;
import ixdar.graphics.cameras.Camera2D;
import ixdar.platform.Clock;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.sdf.ShaderDrawable;
import ixdar.graphics.render.sdf.ShaderDrawable.Quad;
import ixdar.graphics.render.shaders.ShaderProgram;
import ixdar.graphics.render.text.ColorText;
import ixdar.gui.ui.Drawing;
import ixdar.gui.ui.text.HyperString;
import ixdar.platform.Platforms;
import ixdar.platform.input.Keys;
import ixdar.input.PointerDispatcher;
import ixdar.platform.input.PointerRegion;

/**
 * Renders shader source code into a scrollable pane area using HyperString.
 * Owns its HyperString buffer and a scroll subscription bound.
 */
public class ShaderCodePane extends CodePane implements PointerRegion {
    public static final float CROSSHAIR_LINE_WIDTH = 2f;
    public static final float CROSSHAIR_SIZE_PX = 20f;


    public static final String DEFAULT_VIEW_RIGHT = "RIGHT_CODE";


    private boolean showCode = true;
    private final ArrayList<String> displayedLines = new ArrayList<>();
    private final ArrayList<GlslParseText> cachedSuffixes = new ArrayList<>();
    private float lastMouseX = Float.NaN;
    private float lastMouseY = Float.NaN;
    private final ShaderProgram targetShader;
    private final String title;
    private Bounds parentBounds;
    private HyperString showCodeButton;

    private final ShaderDrawable uniformProvider;

    private int clickedLineIndex = -1;
    private String originalFragmentSource;
    private Map<Integer, GlslAssignment> statements;

    private boolean crosshairLocked = false;
    private float lockedX = 0f;
    private float lockedY = 0f;
    private Vector2f crosshairScreenPos = null;
    private boolean loaded = false;

    /**
     * Wire this pane up, resolving the target shader from {@code shader}, then {@code provider},
     * and registering its bounds, resize callbacks, and its {@link PointerDispatcher} subscription
     * of the code box and click subscription on the preview.
     *
     * @param parentBounds host region that the pane lays itself out within
     * @param webViews registry of named bounds keyed by view id; this pane registers itself
     * @param shader explicit shader to introspect, or {@code null} to fall back to {@code provider}
     * @param title human-readable label (defaults to {@code "Shader"} when {@code null})
     * @param provider runtime uniform/quad supplier used by mouse-driven evaluation
     * @param camera 2D camera whose views are refreshed when the pane resizes
     * @param canvas 3D canvas whose mouse state drives the live preview
     */
    public ShaderCodePane(Bounds parentBounds, Map<String, Bounds> webViews, ShaderProgram shader,
            String title,
            ShaderDrawable provider, Camera2D camera, Scene canvas) {

        super(DEFAULT_VIEW_RIGHT, canvas, GlslColorizer::colorize);
        parentBounds.setUpdateCallback(
                b -> b.update(0, 0,
                        showCode ? Platforms.get().getFrameBufferWidth() / 2 : Platforms.get().getFrameBufferWidth(),
                        Platforms.get().getFrameBufferHeight()));
        this.parentBounds = parentBounds;
        this.targetShader = shader != null ? shader : provider.getShader();
        this.title = title != null ? title : "Shader";
        this.uniformProvider = provider;
        Bounds paneBounds = scrollBox.bounds;
        place(webViews, b -> b.update(
                Platforms.get().getFrameBufferWidth() / 2,
                0,
                showCode ? Platforms.get().getFrameBufferWidth() / 2f : 0f,
                Platforms.get().getFrameBufferHeight()));

        showCodeButton = new HyperString();
        showCodeButton.addDynamicWordClick(() -> {
            Color label = canvas.palette.headingText;
            final ColorText<Float> HIDE = new ColorText<Float>("Hide Code", label);
            final ColorText<Float> SHOW = new ColorText<Float>("Show Code", label);
            return showCode ? HIDE : SHOW;
        }, canvas.palette.headingText, () -> {
            showCode = !showCode;
            if (showCode) {
                paneBounds.viewWidth = Platforms.get().getFrameBufferWidth() / 2f;
                parentBounds.viewWidth = Platforms.get().getFrameBufferWidth() / 2f;
            } else {
                paneBounds.viewWidth = 0f;
                parentBounds.viewWidth = Platforms.get().getFrameBufferWidth();
            }
            camera.updateView(paneBounds.id);
            camera.updateView(parentBounds.id);
        });
        showCodeButton.newLine();
        showCodeButton.addDynamicWord(() -> mouseText());
        showCodeButton.addDynamicWord(() -> {
            return new ColorText<Float>("FPS: " + Clock.fps(), canvas.palette.headingText);
        });
        PointerDispatcher pointer = PointerDispatcher.current();
        pointer.subscribe(paneBounds, scrollBox);
        pointer.clickBounds.add(parentBounds);
        pointer.clickRegions.add(this);
    }

    @Override
    public boolean shown() {
        return super.shown() && showCode;
    }

    @Override
    public HyperString rows() {
        if (loaded) {
            return scrollBox.text;
        }
        HyperString codeText = scrollBox.text;
        ShaderProgram shader = targetShader;
        try {
            displayedLines.clear();
            cachedSuffixes.clear();
            String fs = shader != null ? shader.getFragmentSource() : "";
            originalFragmentSource = fs;
            statements = GlslExpressionParser.byLine(GlslExpressionParser.fragment(fs));
            int gIndex = 0;
            Palette palette = canvas.palette;
            codeText.addDynamicWord(() -> {
                float mx = 0f;
                float my = 0f;
                if (crosshairLocked) {
                    mx = lockedX;
                    my = lockedY;
                } else if (canvas.mouse != null) {
                    mx = canvas.mouse.normalizedPosX;
                    my = canvas.mouse.normalizedPosY;
                }
                if (!crosshairLocked && mx == lastMouseX && my == lastMouseY) {
                    return GlslParseText.BLANK;
                }
                Map<String, GlslParseText> env = uniformProvider.getUniformMap();
                GlslParseText.put(env, "pos", mx, my, 0f);
                Quad q = uniformProvider.getQuad();
                if (q != null) {
                    Vector2f m = new Vector2f(mx, my);

                    Vector2f a = new Vector2f(q.bottomLeft);
                    Vector2f b = new Vector2f(q.bottomRight).sub(new Vector2f(q.bottomLeft),
                            new Vector2f());
                    Vector2f c = new Vector2f(q.topLeft).sub(new Vector2f(q.bottomLeft),
                            new Vector2f());
                    Vector2f am = m.sub(a, new Vector2f());

                    float u = (am.dot(b) / b.lengthSquared());
                    float v = (am.dot(c) / c.lengthSquared());

                    GlslParseText.put(env, "textureCoord", Math.clamp(u, 0, 1), Math.clamp(v, 0, 1));
                    GlslParseText.put(env, "scaledTextureCoord", Math.clamp(u * q.widthToHeightRatio, 0, q.texWidth),
                            Math.clamp(v, 0, q.texHeight));
                }
                GlslExpressionParser.evaluateAndAssign(displayedLines, env, cachedSuffixes);
                lastMouseX = mx;
                lastMouseY = my;
                return GlslParseText.BLANK;
            }, palette.mutedText);
            for (String ln : fs.split("\n")) {
                final int idx = gIndex;
                GlslAssignment statement = statements.get(idx + 1);
                boolean isAssignment = statement != null;
                addSource(idx, ln, () -> isAssignment && statement == statements.get(clickedLineIndex + 1),
                        isAssignment ? () -> onLineClicked(idx) : null);
                if (isAssignment) {
                    codeText.addWord("  ", palette.text, () -> {
                        hoverLineIndex = idx;
                    }, () -> {
                        if (hoverLineIndex == idx)
                            hoverLineIndex = -1;
                    }, () -> onLineClicked(idx));
                    codeText.addDynamicWord(() -> cachedSuffixes.get(idx), palette.mutedText, () -> {
                        hoverLineIndex = idx;
                    }, () -> {
                        if (hoverLineIndex == idx)
                            hoverLineIndex = -1;
                    },
                            () -> onLineClicked(idx));
                } else {
                    codeText.addWord("  ", palette.text);
                    codeText.addDynamicWord(() -> cachedSuffixes.get(idx), palette.mutedText);
                }
                codeText.newLine();
                displayedLines.add(ln);
                cachedSuffixes.add(GlslParseText.BLANK);
                gIndex++;
            }
            codeText.wrap();
            lastMouseX = Float.NaN;
            lastMouseY = Float.NaN;
        } catch (Exception e) {
            codeText.addLine("Failed to load shader from program", canvas.palette.error);
        }
        loaded = true;
        return codeText;
    }

    private GlslParseText mouseText() {
        float mx = 0f, my = 0f;
        if (canvas.mouse != null) {
            mx = canvas.mouse.normalizedPosX;
            my = canvas.mouse.normalizedPosY;
        }
        return new GlslParseText("mx=" + GlslParseText.formatFixed(mx) + " my=" + GlslParseText.formatFixed(my));
    }

    /**
     * Render the pane: lazy-load the shader source on first call, draw the colourised
     * code lines under the pane view, draw the show/hide button plus readouts under the
     * parent view, and overlay a cyan crosshair when the live-preview lock is active.
     *
     * @param camera 2D camera supplying the view transforms for both bounds
     */
    public void drawWithPreview(Camera2D camera) {
        draw(camera);
        Drawing d = Drawing.getDrawing();
        camera.updateView(parentBounds.id);
        d.font.drawHyperStringRows(showCodeButton, 0, 0, Drawing.FONT_HEIGHT_PIXELS, camera);

        if (crosshairLocked && crosshairScreenPos != null) {
            float crosshairSize = CROSSHAIR_SIZE_PX;
            float cx = crosshairScreenPos.x;
            float cy = crosshairScreenPos.y;

            Color cursor = canvas.palette.highlight;
            d.sdfLine.setStroke(CROSSHAIR_LINE_WIDTH, false, 1f, 0f, false, false, false, camera);
            d.sdfLine.draw(new Vector2f(cx - crosshairSize, cy), new Vector2f(cx + crosshairSize, cy), cursor,
                    camera);
            d.sdfLine.draw(new Vector2f(cx, cy - crosshairSize), new Vector2f(cx, cy + crosshairSize), cursor,
                    camera);
        }
    }

    private void onLineClicked(int idx) {
        clickedLineIndex = idx;
        targetShader.reloadWithFragmentSource(ShaderBranchInjector.preview(statements.get(idx + 1)));
    }

    /**
     * A click on the live preview beside the code: left restores the original shader and frees the
     * crosshair, right locks the crosshair at the cursor or frees it.
     *
     * @param button button index
     */
    @Override
    public void onClick(int button) {
        if (button == Keys.MOUSE_BUTTON_LEFT) {
            if (originalFragmentSource != null) {
                targetShader.reloadWithFragmentSource(originalFragmentSource);
            }
            hoverLineIndex = -1;
            clickedLineIndex = -1;
            crosshairLocked = false;
            crosshairScreenPos = null;
        } else if (button == Keys.MOUSE_BUTTON_RIGHT) {
            crosshairLocked = !crosshairLocked;
            if (crosshairLocked) {
                if (canvas.mouse != null) {
                    lockedX = canvas.mouse.normalizedPosX;
                    lockedY = canvas.mouse.normalizedPosY;
                    crosshairScreenPos = new Vector2f(lockedX, lockedY);
                }
            } else {
                crosshairScreenPos = null;
            }
        }
    }

    /**
     * Unused: the pane is subscribed for clicks on the preview alone, and the code scrolls in
     * {@link #scrollBox}.
     *
     * @param scrollUp unused
     * @param deltaSeconds unused
     */
    @Override
    public void onScroll(boolean scrollUp, double deltaSeconds) {
    }
}
