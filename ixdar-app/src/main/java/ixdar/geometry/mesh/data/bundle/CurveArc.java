package ixdar.geometry.mesh.data.bundle;

import org.joml.Vector3d;

import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * The one circular-arc sampler: an arc through three points, from a centre and two angles, or
 * rounding a corner, sampled in double precision at equal angles and written as exact
 * rational-quadratic {@link CurveSegments}. Every point it makes lies on its circle to double
 * rounding.
 */
public final class CurveArc {

    public static final double COLLINEAR_SINE = 1e-9;

    public static final double MIN_BEND = 1e-9;

    public static final double QUARTER_TURN = Math.PI / 2.0;

    /** The circle's centre. */
    public final Vector3d centre;

    /** The circle's radius. */
    public final double radius;

    /** Unit vector from the centre to the arc's start. */
    public final Vector3d startDirection;

    /** Unit vector at the centre, perpendicular to {@link #startDirection}, toward increasing angle. */
    public final Vector3d sweepDirection;

    /** The angle the arc turns through, in radians, positive toward {@link #sweepDirection}. */
    public final double sweep;

    /** For a corner rounding, how far from the corner along each side the arc touches it; else 0. */
    public final double tangentLength;

    private CurveArc(Vector3d centre, double radius, Vector3d startDirection, Vector3d normal, double sweep,
            double tangentLength) {
        this.centre = centre;
        this.radius = radius;
        this.startDirection = startDirection;
        this.sweepDirection = new Vector3d(normal).cross(startDirection).normalize();
        this.sweep = sweep;
        this.tangentLength = tangentLength;
    }

    /**
     * The arc from {@code a} through {@code b} to {@code c}, on the circle through the three.
     *
     * @param a start point
     * @param b a point the arc passes through, between the ends
     * @param c end point
     * @return the counter-clockwise arc about {@code (b - a) x (c - a)}
     * @throws IllegalArgumentException when the three points are collinear or coincide
     */
    public static CurveArc throughThreePoints(Vector3d a, Vector3d b, Vector3d c) {
        Vector3d ab = new Vector3d(b).sub(a);
        Vector3d ac = new Vector3d(c).sub(a);
        Vector3d normal = new Vector3d(ab).cross(ac);
        double normalSquared = normal.lengthSquared();
        double scale = ab.lengthSquared() * ac.lengthSquared();
        if (normalSquared <= COLLINEAR_SINE * scale) {
            throw new IllegalArgumentException(
                    "circle_curve: the three points are collinear or coincide, so no circle passes through them");
        }
        Vector3d towardCentre = new Vector3d(ac).mul(ab.lengthSquared())
                .sub(new Vector3d(ab).mul(ac.lengthSquared())).cross(normal).div(2.0 * normalSquared);
        Vector3d centre = new Vector3d(a).add(towardCentre);
        normal.normalize();
        Vector3d start = new Vector3d(a).sub(centre);
        double radius = start.length();
        start.div(radius);
        Vector3d sweepDirection = new Vector3d(normal).cross(start);
        Vector3d offset = new Vector3d(c).sub(centre);
        double endAngle = Math.atan2(offset.dot(sweepDirection), offset.dot(start));
        double sweep = endAngle <= 0.0 ? endAngle + 2.0 * Math.PI : endAngle;
        return new CurveArc(centre, radius, start, normal, sweep, 0.0);
    }

    /**
     * The arc of the circle about {@code centre} between two angles.
     *
     * @param centre     the circle's centre
     * @param radius     the circle's radius, positive
     * @param startAngle the start angle in radians, counter-clockwise about {@code normal} from the
     *                   plane's reference axis (+X for a +Z or a -Y normal)
     * @param sweep      the angle to turn through, in radians; negative turns clockwise
     * @param normal     the plane's normal
     * @return the arc from the start angle through the sweep
     */
    public static CurveArc fromAngles(Vector3d centre, double radius, double startAngle, double sweep,
            Vector3d normal) {
        Vector3d unitNormal = new Vector3d(normal).normalize();
        Vector3d helper = Math.abs(unitNormal.y) < 1.0 - COLLINEAR_SINE ? new Vector3d(0.0, 1.0, 0.0)
                : new Vector3d(0.0, 0.0, 1.0);
        Vector3d reference = new Vector3d(helper).cross(unitNormal).normalize();
        Vector3d second = new Vector3d(unitNormal).cross(reference);
        Vector3d start = reference.mul(Math.cos(startAngle)).add(second.mul(Math.sin(startAngle)));
        return new CurveArc(new Vector3d(centre), radius, start, unitNormal, sweep, 0.0);
    }

    /**
     * The arc that rounds the corner, tangent to both sides.
     *
     * @param previous the point before the corner
     * @param corner   the corner point
     * @param next     the point after the corner
     * @param radius   the rounding radius
     * @return the arc from the tangent point on the previous side to the one on the next side, its
     *         {@link #tangentLength} how far from the corner it touches each side; null when the
     *         corner is straight
     * @throws IllegalArgumentException when a side has no length or the sides fold straight back
     */
    public static CurveArc fillet(Vector3d previous, Vector3d corner, Vector3d next, double radius) {
        Vector3d towardPrevious = new Vector3d(previous).sub(corner);
        Vector3d towardNext = new Vector3d(next).sub(corner);
        if (towardPrevious.lengthSquared() == 0.0 || towardNext.lengthSquared() == 0.0) {
            throw new IllegalArgumentException("join_curves: a rounded corner has a side of zero length");
        }
        towardPrevious.normalize();
        towardNext.normalize();
        double sine = new Vector3d(towardPrevious).cross(towardNext).length();
        double cosine = towardPrevious.dot(towardNext);
        if (sine <= MIN_BEND && cosine < 0.0) {
            return null;
        }
        if (sine <= MIN_BEND) {
            throw new IllegalArgumentException("join_curves: a rounded corner folds straight back on itself");
        }
        double interior = Math.atan2(sine, cosine);
        double bisectorLength = radius / Math.sin(0.5 * interior);
        Vector3d centre = new Vector3d(corner).add(new Vector3d(towardPrevious).add(towardNext).normalize()
                .mul(bisectorLength));
        double tangentDistance = radius / Math.tan(0.5 * interior);
        Vector3d start = new Vector3d(corner).add(new Vector3d(towardPrevious).mul(tangentDistance)).sub(centre);
        Vector3d end = new Vector3d(corner).add(new Vector3d(towardNext).mul(tangentDistance)).sub(centre);
        Vector3d normal = new Vector3d(start).cross(end).normalize();
        return new CurveArc(centre, radius, start.div(radius), normal, Math.PI - interior, tangentDistance);
    }

    /**
     * The point of the arc a given angle along it.
     *
     * @param angle radians from the start, 0 to {@link #sweep}
     * @param point receives the point
     * @return {@code point}
     */
    public Vector3d pointAt(double angle, Vector3d point) {
        return point.set(centre).fma(radius * Math.cos(angle), startDirection)
                .fma(radius * Math.sin(angle), sweepDirection);
    }

    /**
     * The arc at {@code chords + 1} evenly spaced angles, ends included, each worked out in double
     * precision and stored once as a float.
     *
     * @param chords the number of chords, at least 1
     * @return the points in order from the start of the arc to its end
     */
    public PackedPoints sample(int chords) {
        PackedPoints sampled = new PackedPoints(chords + 1);
        Vector3d point = new Vector3d();
        for (int i = 0; i <= chords; i++) {
            pointAt(sweep * i / chords, point);
            sampled.set(i, (float) point.x, (float) point.y, (float) point.z);
        }
        return sampled;
    }

    /**
     * Appends the arc to a curve as rational-quadratic pieces of equal sweep, none turning more
     * than a quarter circle, so the weight {@code cos(piece / 2)} stays well above 0.
     *
     * @param segments the curve being built
     */
    public void appendTo(CurveSegmentsBuilder segments) {
        int pieces = Math.max(1, (int) Math.ceil(Math.abs(sweep) / QUARTER_TURN - MIN_BEND));
        double piece = sweep / pieces;
        double weight = Math.cos(0.5 * piece);
        Vector3d from = new Vector3d();
        Vector3d control = new Vector3d();
        Vector3d to = new Vector3d();
        for (int index = 0; index < pieces; index++) {
            pointAt(piece * index, from);
            pointAt(piece * (index + 0.5), control).sub(centre).div(weight).add(centre);
            pointAt(piece * (index + 1), to);
            segments.quadratic(from, control, to, weight);
        }
    }
}
