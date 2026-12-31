package ixdar.geometry.mesh.sweep;

import java.util.Arrays;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import static ixdar.geometry.mesh.sweep.ProfileSweep.INITIAL_FACES;
import static ixdar.geometry.mesh.sweep.ProfileSweep.INITIAL_CORNERS;
import static ixdar.geometry.mesh.sweep.ProfileSweep.HALF;
import static ixdar.geometry.mesh.sweep.ProfileSweep.QUAD_CORNER_WEIGHT;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** Connects successive sampled profiles, sharing a single vertex where a ring closes to a pole. */
final class RingSurface {
    private int[] faceSizes = new int[INITIAL_FACES];
    private int faceCount;
    private int[] faceCorners = new int[INITIAL_CORNERS];
    private int cornerCount;

    /**
     * Stitch the rings once in station order.
     *
     * @param points output positions
     * @param ringVertices shared vertex indices for every station
     * @param ringCentre station origins
     * @param ringAxis station normals
     * @param twist rotation angles or null for aligned rings
     * @param fillCaps close non-pole ends
     * @return connected mesh with outward winding
     */
    public HalfEdgeMesh connect(PackedPoints points, int[][] ringVertices, Vector3f[] ringCentre, Vector3f[] ringAxis,
            float[] twist, boolean fillCaps) {
        int rings = ringVertices.length;
        int around = ringVertices[0].length;
        Vector3f centre = new Vector3f();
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
                if (twist == null || twist[ring] == twist[ring + 1]) {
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
        if (fillCaps && last > 0 && ringVertices[0][0] != ringVertices[0][1]) {
            addFace(ringVertices[0]);
        }
        if (fillCaps && last > 0 && ringVertices[last][0] != ringVertices[last][1]) {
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
