package ixdar.geometry.mesh.sweep;

import java.util.Arrays;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * Sweeps a cross-section along an open path, one ring per profile corner, placed by distance,
 * scaled by radius and turned by twist. A zero radius is a pole; the result is wound with its side
 * faces pointing away from the path, which holds for an open sweep wherever it sits.
 */
public final class ProfileSweep {
    public static final float POLE_RADIUS = 1e-6f;
    public static final int INITIAL_FACES = 16;
    public static final int INITIAL_CORNERS = 64;
    public static final float QUAD_CORNER_WEIGHT = 0.25f;
    public static final float HALF = 0.5f;

    /** Path points, at least two. */
    public final Vector3f[] path;

    /** Cross-section corners along the first frame axis, drawn for radius 1. */
    public final float[] sectionU;

    /** Cross-section corners along the second frame axis, drawn for radius 1. */
    public final float[] sectionV;

    /** Radius of each ring. */
    public final float[] radius;

    /** Distance of each ring along the path from its first point; beyond either end, the end tangent continues. */
    public final float[] distance;

    /** Rotation of each ring about the path, counterclockwise looking against the path direction, in radians. */
    public final float[] twist;

    /** Whether the two ends are closed. */
    public final boolean fillCaps;

    private int[] faceSizes = new int[INITIAL_FACES];
    private int faceCount;
    private int[] faceCorners = new int[INITIAL_CORNERS];
    private int cornerCount;

    /**
     * Holds the arrays directly.
     *
     * @param path     path points, at least two
     * @param sectionU cross-section along the first frame axis
     * @param sectionV cross-section along the second frame axis, same length
     * @param radius   radius per ring
     * @param distance distance along the path per ring, same length as radius
     * @param twist    rotation about the path per ring in radians, same length as radius
     * @param fillCaps whether to close the two ends
     */
    public ProfileSweep(Vector3f[] path, float[] sectionU, float[] sectionV, float[] radius, float[] distance,
            float[] twist, boolean fillCaps) {
        this.path = path;
        this.sectionU = sectionU;
        this.sectionV = sectionV;
        this.radius = radius;
        this.distance = distance;
        this.twist = twist;
        this.fillCaps = fillCaps;
    }

    /**
     * Builds the surface once.
     *
     * @return the mesh with normals computed; closed when the ends are closed
     */
    public HalfEdgeMesh build() {
        int rings = radius.length;
        int around = sectionU.length;
        float[] arc = new float[path.length];
        for (int point = 1; point < path.length; point++) {
            arc[point] = arc[point - 1] + path[point].distance(path[point - 1]);
        }
        PackedPoints points = new PackedPoints(0);
        int[][] ringVertices = new int[rings][around];
        Vector3f frameU = new Vector3f();
        Vector3f frameV = new Vector3f();
        Vector3f axis = new Vector3f();
        Vector3f centre = new Vector3f();
        Vector3f[] ringCentre = new Vector3f[rings];
        Vector3f[] ringAxis = new Vector3f[rings];
        for (int ring = 0; ring < rings; ring++) {
            int segment = 0;
            while (segment + 2 < path.length && arc[segment + 1] < distance[ring]) {
                segment++;
            }
            while (segment > 0 && path[segment + 1].distanceSquared(path[segment]) == 0f) {
                segment--;
            }
            float length = path[segment + 1].distance(path[segment]);
            axis.set(path[segment + 1]).sub(path[segment]).div(Math.max(length, Float.MIN_NORMAL));
            centre.set(path[segment]).fma(distance[ring] - arc[segment], axis);
            ringCentre[ring] = new Vector3f(centre);
            ringAxis[ring] = new Vector3f(axis);
            if (ring == 0) {
                MeshTopology.tangentFrame(axis).getColumn(0, frameU);
            } else {
                frameU.fma(-axis.dot(frameU), axis);
                if (frameU.lengthSquared() < Float.MIN_NORMAL) {
                    MeshTopology.tangentFrame(axis).getColumn(0, frameU);
                }
            }
            frameV.set(axis).cross(frameU).normalize();
            frameU.set(frameV).cross(axis).normalize();
            boolean pole = radius[ring] <= POLE_RADIUS;
            double cosine = Math.cos(twist[ring]);
            double sine = Math.sin(twist[ring]);
            for (int step = 0; step < around; step++) {
                if (pole && step > 0) {
                    ringVertices[ring][step] = ringVertices[ring][0];
                    continue;
                }
                float along = pole ? 0f : radius[ring] * (float) (sectionU[step] * cosine - sectionV[step] * sine);
                float across = pole ? 0f : radius[ring] * (float) (sectionU[step] * sine + sectionV[step] * cosine);
                ringVertices[ring][step] = points.append(centre.x + frameU.x * along + frameV.x * across,
                        centre.y + frameU.y * along + frameV.y * across,
                        centre.z + frameU.z * along + frameV.z * across);
            }
        }
        float outward = 0f;
        Vector3f radial = new Vector3f();
        Vector3f diagonal = new Vector3f();
        Vector3f faceNormal = new Vector3f();
        for (int ring = 0; ring + 1 < rings; ring++) {
            for (int step = 0; step < around; step++) {
                int next = (step + 1) % around;
                int lowA = ringVertices[ring][step];
                int highA = ringVertices[ring + 1][step];
                int highB = ringVertices[ring + 1][next];
                int lowB = ringVertices[ring][next];
                radial.set(points.at(lowA)).add(points.at(highA)).add(points.at(highB)).add(points.at(lowB))
                        .mul(QUAD_CORNER_WEIGHT).sub(ringCentre[ring]).fma(-HALF, centre.set(ringCentre[ring + 1])
                                .sub(ringCentre[ring]));
                radial.fma(-radial.dot(ringAxis[ring]), ringAxis[ring]);
                diagonal.set(points.at(lowB)).sub(points.at(highA));
                points.at(highB).sub(points.at(lowA)).cross(diagonal, faceNormal);
                outward += faceNormal.dot(radial);
                if (twist[ring] == twist[ring + 1]) {
                    addFace(lowA, highA, highB, lowB);
                } else if (points.at(lowA).distanceSquared(points.at(highB)) <= points.at(highA).distanceSquared(points.at(lowB))) {
                    addFace(lowA, highA, highB);
                    addFace(lowA, highB, lowB);
                } else {
                    addFace(lowA, highA, lowB);
                    addFace(highA, highB, lowB);
                }
            }
        }
        int last = rings - 1;
        if (fillCaps && last > 0 && radius[0] > POLE_RADIUS) {
            addFace(ringVertices[0]);
        }
        if (fillCaps && last > 0 && radius[last] > POLE_RADIUS) {
            int[] reversed = new int[around];
            for (int step = 0; step < around; step++) {
                reversed[step] = ringVertices[last][around - 1 - step];
            }
            addFace(reversed);
        }
        float volume = outward;
        int faceStart = 0;
        for (int face = 0; outward == 0f && face < faceCount; face++) {
            int first = faceCorners[faceStart];
            for (int k = 1; k + 1 < faceSizes[face]; k++) {
                int b = faceCorners[faceStart + k];
                int c = faceCorners[faceStart + k + 1];
                volume += points.at(first).dot(points.at(b).cross(points.at(c)));
            }
            faceStart += faceSizes[face];
        }
        faceStart = 0;
        for (int face = 0; volume < 0f && face < faceCount; face++) {
            for (int low = faceStart, high = faceStart + faceSizes[face] - 1; low < high; low++, high--) {
                int swap = faceCorners[low];
                faceCorners[low] = faceCorners[high];
                faceCorners[high] = swap;
            }
            faceStart += faceSizes[face];
        }
        HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocateMixed(points, Arrays.copyOf(faceSizes, faceCount),
                Arrays.copyOf(faceCorners, cornerCount));
        mesh.computeNormals();
        return mesh;
    }

    private void addFace(int... ids) {
        int[] kept = new int[ids.length];
        int count = 0;
        for (int id : ids) {
            if (count == 0 || kept[count - 1] != id) {
                kept[count++] = id;
            }
        }
        if (count > 1 && kept[0] == kept[count - 1]) {
            count--;
        }
        if (count < 3) {
            return;
        }
        if (faceCount == faceSizes.length) {
            faceSizes = Arrays.copyOf(faceSizes, faceCount * 2);
        }
        if (cornerCount + count > faceCorners.length) {
            faceCorners = Arrays.copyOf(faceCorners, Math.max(faceCorners.length * 2, cornerCount + count));
        }
        faceSizes[faceCount++] = count;
        for (int k = 0; k < count; k++) {
            faceCorners[cornerCount++] = kept[k];
        }
    }
}
