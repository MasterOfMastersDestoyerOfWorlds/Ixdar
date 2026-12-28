package ixdar.tools.review;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.joml.Vector2f;

import ixdar.graphics.cameras.Bounds;

/** Source offsets delimit only the editable payload, including for nested calls. */
final class ReviewCurve {
    public static final Pattern CALL = Pattern.compile(
            "#[^\\r\\n]*|\"(?:\\\\.|[^\"\\\\])*\"|\\bfloat_curve\\s*\\(\\s*points\\s*=\\s*\"([^\"]*)\"");
    public final List<Vector2f> points = new ArrayList<>();
    public final Bounds bounds = new Bounds(0, 0, 0, 0, "curve");
    public float padding;
    public boolean visible;
    public final int start;
    public final int end;
    public final Vector2f lower = new Vector2f(Float.POSITIVE_INFINITY);
    public final Vector2f upper = new Vector2f(Float.NEGATIVE_INFINITY);
    public final Vector2f dragOrigin = new Vector2f();
    public final Vector2f dragSpan = new Vector2f();
    public final Vector2f press = new Vector2f();
    public final Vector2f grabOffset = new Vector2f();
    public final Vector2f original = new Vector2f();

    ReviewCurve(Matcher match, ReviewCurve previous) {
        start = match.start(1);
        end = match.end(1);
        String[] values = match.group(1).split("\\s*,\\s*", -1);
        if (values.length % 2 != 0 || values.length <= 2) {
            throw new IllegalArgumentException("Expected at least two pairs");
        }
        for (int index = 0; index < values.length; index += 2) {
            Vector2f point = new Vector2f(Float.parseFloat(values[index]), Float.parseFloat(values[index + 1]));
            points.add(point);
            lower.min(point);
            upper.max(point);
        }
        if (!lower.isFinite() || !upper.isFinite() || lower.x == upper.x) {
            throw new IllegalArgumentException("Curve needs a finite input range");
        }
        lower.floor().min(new Vector2f(0));
        upper.ceil().max(new Vector2f(1));
        if (previous != null) {
            lower.min(previous.lower);
            upper.max(previous.upper);
        }
    }

    /**
     * Freeze the transform and grip so an off-centre press does not shift the other axis.
     * @param point selected control point, or null when inserting one
     * @param x press abscissa
     * @param y press ordinate
     */
    public void beginDrag(Vector2f point, float x, float y) {
        dragOrigin.set(lower);
        dragSpan.set(upper).sub(lower);
        press.set(x, y);
        grabOffset.zero();
        original.set(Float.NaN);
        if (point != null) {
            original.set(point);
            grabOffset.set(screen(point)).sub(press);
        }
    }

    /**
     * Validate ordered control points before splicing the literal into its source.
     * @param source original complete document or matched call for validation
     * @return source with only the selected pairs replaced
     */
    public String replace(String source) {
        points.sort(Comparator.comparingDouble(point -> point.x));
        float previous = Float.NEGATIVE_INFINITY;
        StringJoiner result = new StringJoiner(", ");
        for (Vector2f point : points) {
            if (!point.isFinite() || point.x <= previous) {
                throw new IllegalArgumentException("Curve inputs must be finite and distinct");
            }
            previous = point.x;
            result.add(point.x + "," + point.y);
        }
        return source.substring(0, start) + result + source.substring(end);
    }

    /**
     * Map a control point to plot space without changing its authored scale.
     * @param point authored control point
     * @return unit coordinates
     */
    public Vector2f unit(Vector2f point) {
        return new Vector2f(point).sub(lower).div(new Vector2f(upper).sub(lower));
    }

    /**
     * Place the entire point inside the plot border.
     * @param point authored coordinates
     * @return framebuffer position
     */
    public Vector2f screen(Vector2f point) {
        return unit(point).mul(bounds.viewWidth - 2 * padding, bounds.viewHeight - 2 * padding)
                .add(bounds.offsetX + padding, bounds.offsetY + padding);
    }

    /**
     * Invert the press-time transform. The inset selects endpoints, overshoot expands the axes.
     * @param point control point being edited
     * @param x pointer abscissa
     * @param y pointer ordinate
     */
    public void move(Vector2f point, float x, float y) {
        float width = bounds.viewWidth - 2 * padding;
        float height = bounds.viewHeight - 2 * padding;
        float dx = x + grabOffset.x - bounds.offsetX;
        float dy = y + grabOffset.y - bounds.offsetY;
        float horizontal = dx < 0 ? dx : dx > bounds.viewWidth ? dx - 2 * padding : Math.clamp(dx - padding, 0f, width);
        float vertical = dy < 0 ? dy : dy > bounds.viewHeight ? dy - 2 * padding : Math.clamp(dy - padding, 0f, height);
        point.set(horizontal / width, vertical / height).mul(dragSpan).add(dragOrigin);
        if (original.isFinite()) {
            if (x == press.x) {
                point.x = original.x;
            }
            if (y == press.y) {
                point.y = original.y;
            }
        }
        lower.min(new Vector2f(point).floor());
        upper.max(new Vector2f(point).ceil());
    }
}
