package ixdar.geometry.mesh.data.bundle;

import ixdar.nodegraph.field.UvField;

/**
 * A {@link UvField} backed by flat per-corner arrays, indexed {@code faceId * 3 + corner}. The
 * generic array-backed implementation: a mesh file's texture coordinates and a seamless solve's
 * output are the same per-corner data, and both materialize into this.
 */
public final class CornerUvField implements UvField {

    public static final String SLOT = "_uv";

    public static final int CORNERS_PER_FACE = 3;

    /** {@code u} per corner, {@code faceCount * 3} long. */
    public final double[] cornerU;

    /** {@code v} per corner, the same length and order as {@link #cornerU}. */
    public final double[] cornerV;

    /**
     * Wrap two equal-length per-corner arrays.
     *
     * @param cornerU {@code u} per corner, length divisible by three
     * @param cornerV {@code v} per corner, the same length as {@code cornerU}
     * @throws IllegalArgumentException when the arrays are null, differ in length, or are not whole
     *     faces
     */
    public CornerUvField(double[] cornerU, double[] cornerV) {
        if (cornerU == null || cornerV == null || cornerU.length != cornerV.length
                || cornerU.length % CORNERS_PER_FACE != 0) {
            throw new IllegalArgumentException(
                    "corner u and v must be equal-length arrays of whole faces");
        }
        this.cornerU = cornerU;
        this.cornerV = cornerV;
    }

    /**
     * The per-corner UV field a bundle carries.
     *
     * @param bundle bundle to read, may be null
     * @return the field in {@link #SLOT}, or null when the bundle has none
     */
    public static CornerUvField of(GeometryBundle bundle) {
        if (bundle == null) {
            return null;
        }
        return bundle.slots().get(SLOT) instanceof CornerUvField field ? field : null;
    }

    /**
     * Faces this field covers.
     *
     * @return face count
     */
    public int faceCount() {
        return cornerU.length / CORNERS_PER_FACE;
    }

    /**
     * Where one corner sits in {@link #cornerU} and {@link #cornerV}.
     *
     * @param faceId face id, which is the face index on a dense mesh
     * @param corner corner index in {@code [0, 3)}
     * @return index into the corner arrays
     */
    public int offset(int faceId, int corner) {
        return faceId * CORNERS_PER_FACE + corner;
    }

    /**
     * This field after every triangle's corners are reversed, as a mirroring transform reverses
     * the winding the corners are read in.
     *
     * @return a new field whose corner {@code c} of each face is this field's corner {@code 2 - c}
     */
    public CornerUvField withReversedWinding() {
        double[] reversedU = cornerU.clone();
        double[] reversedV = cornerV.clone();
        for (int face = 0; face < faceCount(); face++) {
            for (int corner = 0; corner < CORNERS_PER_FACE; corner++) {
                int source = offset(face, CORNERS_PER_FACE - 1 - corner);
                reversedU[offset(face, corner)] = cornerU[source];
                reversedV[offset(face, corner)] = cornerV[source];
            }
        }
        return new CornerUvField(reversedU, reversedV);
    }

    @Override
    public double u(int faceId, int corner) {
        return cornerU[offset(faceId, corner)];
    }

    @Override
    public double v(int faceId, int corner) {
        return cornerV[offset(faceId, corner)];
    }
}
