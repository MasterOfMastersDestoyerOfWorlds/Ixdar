package ixdar.geometry.mesh.scatter;

import java.util.Arrays;
import java.util.Random;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleView;

/**
 * Poisson-disk points over a mesh surface, drawn in proportion to area times a per-vertex density,
 * each carrying the surface normal, a growth direction on the tangent plane and the face it lies on.
 */
public class SurfaceScatter {
    public static final int ATTEMPTS_PER_POINT = 30;
    public static final int HASH_X = 73856093;
    public static final int HASH_Y = 19349663;
    public static final int HASH_Z = 83492791;
    public static final int NEIGHBOUR_CELLS = 27;
    public static final float MIN_LENGTH_SQUARED = 1e-20f;
    public static final float AXIS_DOMINANCE = 0.9f;

    public MeshTopology surface;
    public float[] density;
    public PackedPoints direction;
    public int count = 500;
    public float minDistance;
    public int seed;

    public PackedPoints positions = new PackedPoints();
    public PackedPoints normals = new PackedPoints();
    public PackedPoints directions = new PackedPoints();
    public int[] faceIndices = new int[0];

    /**
     * Chooses points by dart throwing weighted by area times density (Poisson-disk sampling, Cook,
     * ACM TOG 1986), keeping a dart no nearer than the minimum distance to a kept point; with none
     * given that is half the square root of the surface area per point. Fills the output arrays.
     */
    public void scatter() {
        int[] activeOf = density != null || direction != null ? surface.activeIndexById() : null;
        int[] faceOfTriangle = new int[surface.triangleCount()];
        TriangleView view = surface.readTriangles(faceOfTriangle);
        int[] activeFaceById = new int[surface.faceIdBound()];
        for (int activeFace = 0; activeFace < surface.faceCount(); activeFace++) {
            activeFaceById[surface.faceIdAt(activeFace)] = activeFace;
        }
        int triangles = view.cornerCount() / 3;
        double[] cumulative = new double[triangles];
        double weightTotal = 0;
        double areaTotal = 0;
        Vector3f edgeA = new Vector3f();
        Vector3f edgeB = new Vector3f();
        Vector3f origin = new Vector3f();
        for (int triangle = 0; triangle < triangles; triangle++) {
            int a = view.vertexId(3 * triangle);
            int b = view.vertexId(3 * triangle + 1);
            int c = view.vertexId(3 * triangle + 2);
            view.position(a, origin);
            view.position(b, edgeA).sub(origin);
            view.position(c, edgeB).sub(origin);
            double area = 0.5 * edgeA.cross(edgeB).length();
            double meanDensity = density == null ? 1.0
                    : (density[activeOf[a]] + density[activeOf[b]] + density[activeOf[c]]) / 3.0;
            areaTotal += area;
            weightTotal += area * Math.max(meanDensity, 0.0);
            cumulative[triangle] = weightTotal;
        }
        positions = new PackedPoints(0);
        normals = new PackedPoints(0);
        directions = new PackedPoints(0);
        faceIndices = new int[0];
        if (weightTotal <= 0 || count <= 0) {
            return;
        }
        float spacing = minDistance > 0f ? minDistance : (float) (0.5 * Math.sqrt(areaTotal / count));
        int tableSize = Integer.highestOneBit(Math.max(count, 1) * 2 - 1) * 2;
        int[] bucketHead = new int[tableSize];
        Arrays.fill(bucketHead, -1);
        int[] chain = new int[count];
        int[] faces = new int[count];
        Vector3f point = new Vector3f();
        Random random = new Random(seed);
        Vector3f normal = new Vector3f();
        int kept = 0;
        Vector3f heading = new Vector3f();
        Vector3f vertexNormal = new Vector3f();
        for (int attempt = 0; kept < count && attempt < count * ATTEMPTS_PER_POINT; attempt++) {
            int triangle = Arrays.binarySearch(cumulative, random.nextDouble() * weightTotal);
            triangle = Math.min(triangle < 0 ? -triangle - 1 : triangle, triangles - 1);
            float root = (float) Math.sqrt(random.nextFloat());
            float across = random.nextFloat();
            float[] weight = { 1f - root, root * (1f - across), root * across };
            point.zero();
            normal.zero();
            heading.zero();
            for (int corner = 0; corner < 3; corner++) {
                int vertex = view.vertexId(3 * triangle + corner);
                point.fma(weight[corner], view.position(vertex, origin));
                normal.fma(weight[corner], surface.vertexNormal(vertex, vertexNormal));
                if (direction != null) {
                    heading.fma(weight[corner], direction.get(activeOf[vertex], edgeA));
                }
            }
            int cellX = (int) Math.floor(point.x / spacing);
            int cellY = (int) Math.floor(point.y / spacing);
            int cellZ = (int) Math.floor(point.z / spacing);
            boolean crowded = false;
            for (int cell = 0; cell < NEIGHBOUR_CELLS && !crowded; cell++) {
                int bucket = ((cellX + cell % 3 - 1) * HASH_X ^ (cellY + cell / 3 % 3 - 1) * HASH_Y
                        ^ (cellZ + cell / 9 - 1) * HASH_Z) & (tableSize - 1);
                for (int other = bucketHead[bucket]; other >= 0 && !crowded; other = chain[other]) {
                    crowded = positions.at(other).distanceSquared(point) < spacing * spacing;
                }
            }
            if (!crowded) {
                int bucket = (cellX * HASH_X ^ cellY * HASH_Y ^ cellZ * HASH_Z) & (tableSize - 1);
                chain[kept] = bucketHead[bucket];
                bucketHead[bucket] = kept;
                faces[kept] = activeFaceById[faceOfTriangle[triangle]];
                kept++;
                positions.append(point);
                if (normal.lengthSquared() < MIN_LENGTH_SQUARED) {
                    normal.set(0f, 1f, 0f);
                }
                normal.normalize();
                normals.append(normal);
                heading.fma(-heading.dot(normal), normal);
                if (heading.lengthSquared() < MIN_LENGTH_SQUARED) {
                    boolean nearX = Math.abs(normal.x) < AXIS_DOMINANCE;
                    heading.set(nearX ? 1f : 0f, nearX ? 0f : 1f, 0f);
                    heading.fma(-heading.dot(normal), normal);
                }
                directions.append(heading.normalize());
            }
        }
        faceIndices = Arrays.copyOf(faces, kept);
    }
}
