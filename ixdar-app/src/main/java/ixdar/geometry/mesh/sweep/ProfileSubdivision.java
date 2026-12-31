package ixdar.geometry.mesh.sweep;

import java.util.function.BiFunction;

import org.joml.Vector3f;

/** A trimmed sector of a six-junction branch attachment. */
public record ProfileSubdivision(SurfaceContinuity parent, int quadrant, int half, BiFunction<Float, Float, Vector3f> pointMap) {
    /**
     * Evaluate the trimmed branch collar.
     * @param u first child coordinate
     * @param v second child coordinate
     * @return position on the original patch
     */
    public Vector3f point(float u, float v) {
        return pointMap.apply(u, v);
    }
}
