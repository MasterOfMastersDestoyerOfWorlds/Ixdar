package ixdar.input;

import static ixdar.platform.input.Keys.ACTION_PRESS;
import static ixdar.platform.input.Keys.ACTION_RELEASE;
import static ixdar.platform.input.Keys.MOUSE_BUTTON_LEFT;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.function.Predicate;

import ixdar.graphics.cameras.Bounds;
import ixdar.graphics.cameras.CameraController;
import ixdar.platform.Clock;
import ixdar.platform.Platform.CursorShape;
import ixdar.platform.Platforms;
import ixdar.platform.input.KeyNames;
import ixdar.platform.input.PointerRegion;
import ixdar.scenes.Scene;
import ixdar.tools.Tool;

/**
 * Stands in front of a platform's {@link MouseTrap}: each pointer event is offered to the
 * subscribed {@link PointerRegion}s first, then to the active tool of the trap's {@link Scene},
 * and only what neither takes reaches the trap.
 */
public class PointerDispatcher {

    private static final HashMap<Integer, PointerDispatcher> DISPATCHERS_BY_PLATFORM = new HashMap<>();

    /** Subscribed regions' screen rectangles, parallel to {@link #regions}. */
    public final ArrayList<Bounds> regionBounds = new ArrayList<>();

    /** Subscribed regions in subscription order; earlier ones win where they overlap. */
    public final ArrayList<PointerRegion> regions = new ArrayList<>();

    /** Framebuffer-pixel rectangles, y up, that hand clicks to {@link #clickRegions}, parallel to it. */
    public final ArrayList<Bounds> clickBounds = new ArrayList<>();

    /** Regions subscribed for clicks alone, in subscription order; the first under a click takes it. */
    public final ArrayList<PointerRegion> clickRegions = new ArrayList<>();

    /** The region holding the current left press, or {@code null} while none does. */
    public PointerRegion pressHolder;

    /** Window x of the press {@link #pressHolder} took. */
    public float pressWindowX;

    /** Window y of the press {@link #pressHolder} took. */
    public float pressWindowY;

    /** Window x of the cursor since the held press, its latest drag. */
    public float heldCursorWindowX;

    /** Window y of the cursor since the held press. */
    public float heldCursorWindowY;

    /** The scene tool offered the current left press, told of its release; {@code null} for none. */
    public Tool pressTool;

    /** Whether {@link #pressTool} took the press's drag, so the trap never saw the press. */
    public boolean toolHoldsPress;
    public CursorShape pressShape = CursorShape.DEFAULT;

    /**
     * The dispatcher for one platform, created on first use.
     *
     * @param platformId platform ID as {@link Platforms} registers it
     * @return that platform's dispatcher
     */
    public static PointerDispatcher forPlatform(int platformId) {
        return DISPATCHERS_BY_PLATFORM.computeIfAbsent(platformId, id -> new PointerDispatcher());
    }

    /**
     * The dispatcher for the platform current in {@link Platforms}.
     *
     * @return that platform's dispatcher
     */
    public static PointerDispatcher current() {
        return forPlatform(Platforms.gl().getPlatformID());
    }

    /**
     * Ask {@code region} for pointer input while the cursor is inside {@code bounds}.
     *
     * @param bounds screen rectangle, framebuffer pixels, y up, recalculated at every test
     * @param region the region's input handler
     */
    public void subscribe(Bounds bounds, PointerRegion region) {
        regionBounds.add(bounds);
        regions.add(region);
    }

    /**
     * Drop every subscription of {@code region}, for clicks or otherwise, releasing its press if
     * it holds one.
     *
     * @param region region to unregister
     */
    public void unsubscribe(PointerRegion region) {
        for (int index = regions.size() - 1; index >= 0; index--) {
            if (regions.get(index) == region) {
                regions.remove(index);
                regionBounds.remove(index);
            }
        }
        for (int index = clickRegions.size() - 1; index >= 0; index--) {
            if (clickRegions.get(index) == region) {
                clickRegions.remove(index);
                clickBounds.remove(index);
            }
        }
        if (pressHolder == region) {
            pressHolder = null;
        }
    }


    /**
     * The first eligible subscribed region under the trap's cursor, each region's bounds
     * recalculated first so a resized pane is tested at its current size. The cursor is tested in
     * framebuffer pixels, y up, the way clicks are.
     *
     * @param trap trap whose cursor position is tested
     * @param eligible which regions may take the input, such as those claiming the wheel
     * @return that region, or {@code null} when the cursor is in none or has not moved yet
     */
    public PointerRegion regionUnderCursor(MouseTrap trap, Predicate<PointerRegion> eligible) {
        if (trap.lastX == Integer.MIN_VALUE) {
            return null;
        }
        for (int index = 0; index < regions.size(); index++) {
            Bounds bounds = regionBounds.get(index);
            PointerRegion region = regions.get(index);
            if (bounds == null || !eligible.test(region)) {
                continue;
            }
            bounds.recalc();
            boolean inside = trap.normalizedPosX >= bounds.offsetX
                    && trap.normalizedPosX <= bounds.offsetX + bounds.viewWidth
                    && trap.normalizedPosY >= bounds.offsetY
                    && trap.normalizedPosY <= bounds.offsetY + bounds.viewHeight;
            if (inside) {
                return region;
            }
        }
        return null;
    }

    /**
     * A button event. A left press goes to a region under the cursor that {@link
     * PointerRegion#claimsPointer claims the pointer}, else to the active scene tool, which may
     * take its drag, else to the trap; the release follows the press, and the tool hears it either way.
     *
     * @param trap the platform's current trap
     * @param button button index
     * @param action {@code ACTION_PRESS} or {@code ACTION_RELEASE}
     * @param mods modifier-key bitmask
     */
    public void mouseButton(MouseTrap trap, int button, int action, int mods) {
        if (button == MOUSE_BUTTON_LEFT && action == ACTION_PRESS && trap.active) {
            PointerRegion region = regionUnderCursor(trap,
                    under -> under.claimsPointer(trap.normalizedPosX, trap.normalizedPosY));
            pressTool = region == null ? activeTool(trap) : null;
            toolHoldsPress = pressTool != null
                    && pressTool.onPress(trap.normalizedPosX, trap.normalizedPosY, mods);
            if (region != null || toolHoldsPress) {
                pressShape = toolHoldsPress ? pressTool.cursorShape(trap.normalizedPosX, trap.normalizedPosY)
                        : CursorShape.DEFAULT;
                pressHolder = region;
                pressWindowX = trap.lastX;
                pressWindowY = trap.lastY;
                heldCursorWindowX = pressWindowX;
                heldCursorWindowY = pressWindowY;
                if (region != null) {
                    region.onPress(trap.normalizedPosX, trap.normalizedPosY);
                }
                return;
            }
        }
        if (button == MOUSE_BUTTON_LEFT && action == ACTION_RELEASE && pressHolder != null) {
            PointerRegion region = pressHolder;
            pressHolder = null;
            boolean click = Math.hypot(heldCursorWindowX - pressWindowX,
                    heldCursorWindowY - pressWindowY) < MouseTrap.CLICK_DRAG_THRESHOLD_PX;
            region.onRelease(trap.camera.getNormalizePosX(heldCursorWindowX),
                    trap.camera.getNormalizePosY(heldCursorWindowY), click);
            return;
        }
        boolean consumed = false;
        if (button == MOUSE_BUTTON_LEFT && action == ACTION_RELEASE && pressTool != null) {
            Tool tool = pressTool;
            pressTool = null;
            if (toolHoldsPress) {
                toolHoldsPress = false;
                tool.onRelease(trap.normalizedPosX, trap.normalizedPosY, Math.hypot(trap.lastX - pressWindowX,
                        trap.lastY - pressWindowY) <= MouseTrap.CLICK_DRAG_THRESHOLD_PX);
                return;
            }
            boolean click = !trap.heldPressDragged && trap.heldPressPosition != null
                    && trap.heldPressPosition.distance(trap.lastX, trap.lastY) <= MouseTrap.CLICK_DRAG_THRESHOLD_PX;
            consumed = tool.onRelease(trap.normalizedPosX, trap.normalizedPosY, click);
        }
        boolean finishedDrag = button == MOUSE_BUTTON_LEFT && action == ACTION_RELEASE && trap.heldPressDragged;
        trap.trackPress(button, action);
        if (consumed || finishedDrag) {
            trap.mouseReleased();
            return;
        }
        trap.mouseButton(button, action, mods);
    }

    /**
     * Cursor motion: while a region or the scene tool holds the press it is the holder's drag,
     * otherwise the trap's, which {@link MouseTrap#trackDrag tracks} it against its held press.
     *
     * @param trap the platform's current trap
     * @param window platform window handle (for GL mouse-state polling)
     * @param x cursor x in window pixels
     * @param y cursor y in window pixels
     */
    public void moveOrDrag(MouseTrap trap, long window, float x, float y) {
        if (pressHolder == null && !toolHoldsPress) {
            trap.moveOrDrag(window, x, y);
        } else {
            mouseDragged(trap, x, y);
        }
    }

    /**
     * A move with the left button held: the holding region's or scene tool's drag wherever the
     * cursor now is, the trap's cursor following the tool's; the trap's drag when neither holds it.
     *
     * @param trap the platform's current trap
     * @param x cursor x in window pixels
     * @param y cursor y in window pixels
     */
    public void mouseDragged(MouseTrap trap, float x, float y) {
        if (pressHolder == null && !toolHoldsPress) {
            trap.trackDrag(x, y);
            trap.mouseDragged(x, y);
            return;
        }
        heldCursorWindowX = x;
        heldCursorWindowY = y;
        if (toolHoldsPress) {
            trap.mousePos(x, y);
            pressTool.onDrag(trap.camera.getNormalizePosX(x), trap.camera.getNormalizePosY(y));
            return;
        }
        pressHolder.onDrag(trap.camera.getNormalizePosX(x), trap.camera.getNormalizePosY(y));
    }

    /**
     * Per-frame: the queued wheel deltas, both axes, go whole to a region under the cursor that
     * {@link PointerRegion#claimsWheel claims them}, with the cursor and the held modifiers;
     * otherwise the vertical one steps a region or reaches the trap, and the horizontal is dropped.
     *
     * @param trap trap whose frame this is
     * @param shiftMod speed multiplier, passed to the trap
     */
    public void paintUpdate(MouseTrap trap, float shiftMod) {
        double deltaX = trap.queuedScrollDeltaX;
        trap.queuedScrollDeltaX = 0;
        if (trap.queuedScrollDelta != 0 || deltaX != 0) {
            PointerRegion claimer = trap.active ? regionUnderCursor(trap, PointerRegion::claimsWheel) : null;
            if (claimer != null) {
                double deltaY = trap.queuedScrollDelta;
                trap.queuedScrollDelta = 0;
                KeyGuy keys = trap.canvas == null ? null : trap.canvas.keys;
                int mods = keys == null ? 0
                        : (keys.shiftMask ? KeyNames.MOD_SHIFT : 0) | (keys.controlMask ? KeyNames.MOD_CONTROL : 0);
                claimer.onScrollDelta(deltaX, deltaY, trap.normalizedPosX, trap.normalizedPosY, mods);
            } else if (trap.queuedScrollDelta != 0 && !trap.usesWheel()
                    && System.currentTimeMillis() - trap.timeLastScroll <= MouseTrap.SCROLL_DECAY_MS) {
                PointerRegion region = regionUnderCursor(trap, any -> true);
                if (region != null) {
                    region.onScroll(trap.queuedScrollDelta < 0,
                            Clock.deltaTime() * CameraController.SCROLL_SPEED_SCALE);
                    return;
                }
            }
        }
        trap.trackZoomFrame();
        trap.paintUpdate(shiftMod);
    }

    /**
     * The tool that takes what no region does: the active tool of the scene the trap drives.
     *
     * @param trap the platform's current trap
     * @return that tool, or {@code null} when the trap's canvas hosts no tools
     */
    private static Tool activeTool(MouseTrap trap) {
        return trap.canvas == null ? null : trap.canvas.activeTool;
    }
}
