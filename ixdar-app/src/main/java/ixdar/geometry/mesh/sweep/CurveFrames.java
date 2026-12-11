package ixdar.geometry.mesh.sweep;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.MeshTopology;

/**
 * The moving frame of a curve, parallel-transported along its points: unit tangent, side and
 * outward (tangent x side) at each, right-handed. {@code curve_to_mesh} and
 * {@code deform_along_curve} both hang their geometry on it.
 */
public final class CurveFrames {

    public static final float DEGENERATE_TANGENT_LENGTH_SQ = 1e-20f;

    public static final float DEGENERATE_TRANSPORT_LENGTH_SQ = 1e-12f;

    /**
     * Per point the tangent: raw until {@link #transport} normalises it, a degenerate one replaced
     * by +Y there.
     */
    public final Vector3f[] tangents;

    /** Per point the transported side direction, a unit vector perpendicular to the tangent; empty until {@link #transport}. */
    public Vector3f[] sides = new Vector3f[0];

    /** Per point the unit direction tangent x side; empty until {@link #transport}. */
    public Vector3f[] outwards = new Vector3f[0];

    /**
     * Reads the tangents of a curve's points: the exact shape's where it has one, else the chord
     * across the neighbouring points (one-sided at the ends of an open curve).
     *
     * @param points        the curve's points, at least two
     * @param shapeTangents unit tangents of the exact shape at the points as {@link CurveGeometry#shapeTangents}
     *                      gives them, or null
     * @param closed        whether the last point joins back to the first
     */
    public CurveFrames(Vector3f[] points, double[] shapeTangents, boolean closed) {
        int count = points.length;
        tangents = new Vector3f[count];
        Vector3f[] shape = shapeTangents == null ? null : vectors(shapeTangents);
        for (int i = 0; i < count; i++) {
            if (shape != null) {
                tangents[i] = shape[i];
            } else if (closed) {
                tangents[i] = new Vector3f(points[(i + 1) % count]).sub(points[(i - 1 + count) % count]);
            } else if (i == 0) {
                tangents[i] = new Vector3f(points[1]).sub(points[0]);
            } else if (i == count - 1) {
                tangents[i] = new Vector3f(points[i]).sub(points[i - 1]);
            } else {
                tangents[i] = new Vector3f(points[i + 1]).sub(points[i - 1]);
            }
        }
    }

    /**
     * Packed double xyz triples as single-precision vectors.
     *
     * @param xyz three numbers per vector
     * @return one new vector per triple
     */
    public static Vector3f[] vectors(double[] xyz) {
        Vector3f[] vectors = new Vector3f[xyz.length / CurveGeometry.XYZ];
        for (int i = 0; i < vectors.length; i++) {
            vectors[i] = new Vector3f((float) xyz[i * CurveGeometry.XYZ], (float) xyz[i * CurveGeometry.XYZ + 1],
                    (float) xyz[i * CurveGeometry.XYZ + 2]);
        }
        return vectors;
    }

    /**
     * The direction the curve leaves its first point in.
     *
     * @return a new unit vector, or null when the first tangent has no length and the curve has no frame
     */
    public Vector3f startDirection() {
        Vector3f start = new Vector3f(tangents[0]);
        if (start.lengthSquared() < DEGENERATE_TANGENT_LENGTH_SQ) {
            return null;
        }
        return start.normalize();
    }

    /**
     * Makes a side direction a unit vector perpendicular to a tangent, a fresh perpendicular where
     * it vanishes, and finds the outward direction that completes the right-handed frame.
     *
     * @param tangent unit tangent
     * @param side    the side direction, overwritten with the orthonormalised one
     * @param outward receives tangent x side
     */
    public static void orthonormalize(Vector3f tangent, Vector3f side, Vector3f outward) {
        if (MeshTopology.projectOffAxis(side, tangent, DEGENERATE_TRANSPORT_LENGTH_SQ)) {
            side.normalize();
        } else {
            MeshTopology.tangentFrame(tangent).getColumn(0, side);
        }
        outward.set(tangent).cross(side).normalize();
        side.set(outward).cross(tangent).normalize();
    }

    /**
     * Carries a side direction along the tangents: at each point the previous side with its
     * tangent component removed (a fresh perpendicular where it vanishes), then orthonormalised.
     * Fills {@link #sides} and {@link #outwards} and normalises {@link #tangents} in place.
     *
     * @param startSide the side direction at the first point, perpendicular to its tangent, or null
     *                  to start from {@link MeshTopology#tangentFrame}'s first column
     */
    public void transport(Vector3f startSide) {
        int count = tangents.length;
        sides = new Vector3f[count];
        outwards = new Vector3f[count];
        Vector3f side = new Vector3f();
        Vector3f outward = new Vector3f();
        Vector3f tangent = tangents[0].normalize();
        if (startSide == null) {
            MeshTopology.tangentFrame(tangent).getColumn(0, side);
        } else {
            side.set(startSide);
        }
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                tangent = tangents[i];
                if (tangent.lengthSquared() < DEGENERATE_TANGENT_LENGTH_SQ) {
                    tangent.set(0, 1, 0);
                }
                tangent.normalize();
            }
            orthonormalize(tangent, side, outward);
            sides[i] = new Vector3f(side);
            outwards[i] = new Vector3f(outward);
        }
    }
}
