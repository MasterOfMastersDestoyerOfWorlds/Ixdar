package ixdar.nodegraph.nodes.curve;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** Normalized cumulative arc length per separate polyline. */
final class CurveProgress {
    private CurveProgress() {
    }

    public static float[] rooted(CurveGeometry curves) {
        for (int i = 0; i < curves.curveCount(); i++) {
            if (curves.closed[i] || curves.pointCount(i) == 0) {
                throw new IllegalArgumentException("Rooted operations require nonempty open curves.");
            }
        }
        return factors(curves.positions, curves.curveOffsets);
    }

    public static float[] factors(PackedPoints positions, int[] offsets) {
        float[] factors = new float[positions.size()];
        for (int curve = 1; curve < offsets.length; curve++) {
            int first = offsets[curve - 1];
            int stop = offsets[curve];
            double length = 0;
            for (int i = first + 1; i < stop; i++) {
                length += Math.sqrt(positions.distanceSquared(i, i - 1));
                factors[i] = (float) length;
            }
            if (length > 0) {
                for (int i = first + 1; i < stop; i++) {
                    factors[i] /= (float) length;
                }
            }
        }
        return factors;
    }
}
