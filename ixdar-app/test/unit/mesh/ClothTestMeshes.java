package unit.mesh;

import java.util.Set;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.analysis.segmentation.SemanticPatchDecomposer;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** Small meshes for cloth tests and benchmarks: a flat quad sheet, an outward-wound box and sphere. */
public final class ClothTestMeshes {

    private static final int BOX_CORNERS = 8;

    private static final int[][] BOX_FACES = {
        {1, 3, 7, 5}, {0, 4, 6, 2}, {2, 6, 7, 3}, {0, 1, 5, 4}, {4, 5, 7, 6}, {0, 2, 3, 1}};

    private ClothTestMeshes() {
    }

    /**
     * A flat square sheet of quads in the XZ plane, centred on the Y axis.
     *
     * @param cells quads along each side
     * @param size  side length
     * @param y     height of the sheet
     * @return the sheet
     */
    public static MeshTopology grid(int cells, float size, float y) {
        return gridWithHoles(cells, size, y, Set.of());
    }

    /**
     * {@link #grid} minus some quads, numbered row by row.
     *
     * @param cells quads along each side
     * @param size  side length
     * @param y     height of the sheet
     * @param holes numbers of the quads left out
     * @return the sheet
     */
    public static MeshTopology gridWithHoles(int cells, float size, float y, Set<Integer> holes) {
        int side = cells + 1;
        PackedPoints positions = new PackedPoints(side * side);
        for (int row = 0; row < side; row++) {
            for (int column = 0; column < side; column++) {
                positions.set(row * side + column, (column / (float) cells - 0.5f) * size, y,
                        (row / (float) cells - 0.5f) * size);
            }
        }
        int kept = cells * cells - holes.size();
        int[] sizes = new int[kept];
        int[] corners = new int[kept * 4];
        int written = 0;
        for (int quad = 0; quad < cells * cells; quad++) {
            if (holes.contains(quad)) {
                continue;
            }
            int base = quad / cells * side + quad % cells;
            sizes[written] = 4;
            int[] ring = {base, base + side, base + side + 1, base + 1};
            System.arraycopy(ring, 0, corners, written++ * 4, 4);
        }
        return HalfEdgeMeshOps.bulkAllocateMixed(positions, sizes, corners);
    }

    /**
     * How many times an edge of one mesh passes through the inside of a triangle of the other, edges
     * of each against triangles of the other (Moller and Trumbore 1997 for each test), which together
     * find every crossing of two meshes whose triangles are not coplanar.
     *
     * @param sheet   first mesh
     * @param sheetAt positions of the first mesh, by active vertex
     * @param other   second mesh, at its own positions
     * @return the number of crossings
     */
    public static int crossingPairs(MeshTopology sheet, PackedPoints sheetAt, MeshTopology other) {
        int[][] triangles = {sheet.triangulate(TriangulationRule.FAN, new int[sheet.triangleCount()]),
            other.triangulate(TriangulationRule.FAN, new int[other.triangleCount()])};
        PackedPoints[] positions = {sheetAt, SemanticPatchDecomposer.positionsById(other)};
        int count = 0;
        Vector3f from = new Vector3f();
        Vector3f to = new Vector3f();
        Vector3f[] corner = {new Vector3f(), new Vector3f(), new Vector3f()};
        for (int role = 0; role < 2; role++) {
            int[] edgeOwner = triangles[role];
            int[] triangleOwner = triangles[1 - role];
            for (int edgeTriangle = 0; edgeTriangle < edgeOwner.length; edgeTriangle += 3) {
                for (int side = 0; side < 3; side++) {
                    positions[role].get(edgeOwner[edgeTriangle + side], from);
                    positions[role].get(edgeOwner[edgeTriangle + (side + 1) % 3], to);
                    for (int triangle = 0; triangle < triangleOwner.length; triangle += 3) {
                        for (int at = 0; at < 3; at++) {
                            positions[1 - role].get(triangleOwner[triangle + at], corner[at]);
                        }
                        Vector3f direction = to.sub(from, new Vector3f());
                        Vector3f edgeOne = corner[1].sub(corner[0], new Vector3f());
                        Vector3f edgeTwo = corner[2].sub(corner[0], new Vector3f());
                        Vector3f cross = direction.cross(edgeTwo, new Vector3f());
                        float determinant = edgeOne.dot(cross);
                        Vector3f offsetFrom = from.sub(corner[0], new Vector3f());
                        Vector3f across = offsetFrom.cross(edgeOne, new Vector3f());
                        float u = offsetFrom.dot(cross) / determinant;
                        float v = direction.dot(across) / determinant;
                        float along = edgeTwo.dot(across) / determinant;
                        count += Math.abs(determinant) > 1e-12f && u > 0f && v > 0f && u + v < 1f && along > 0f
                                && along < 1f ? 1 : 0;
                    }
                }
            }
        }
        return count;
    }

    /**
     * An axis-aligned cube centred on the origin, faces wound outward.
     *
     * @param half half the side length
     * @return the box
     */
    public static MeshTopology box(float half) {
        PackedPoints positions = new PackedPoints(BOX_CORNERS);
        for (int corner = 0; corner < BOX_CORNERS; corner++) {
            positions.set(corner, (corner & 1) == 0 ? -half : half, (corner >> 1 & 1) == 0 ? -half : half,
                    (corner >> 2 & 1) == 0 ? -half : half);
        }
        int[] sizes = new int[BOX_FACES.length];
        int[] corners = new int[BOX_FACES.length * 4];
        for (int face = 0; face < BOX_FACES.length; face++) {
            sizes[face] = 4;
            System.arraycopy(BOX_FACES[face], 0, corners, face * 4, 4);
        }
        return HalfEdgeMeshOps.bulkAllocateMixed(positions, sizes, corners);
    }

    /**
     * A UV sphere centred on the origin, faces wound outward.
     *
     * @param radius   sphere radius
     * @param segments columns around the axis; rows are half as many
     * @return the sphere
     */
    public static MeshTopology sphere(float radius, int segments) {
        int rings = segments / 2 - 1;
        PackedPoints positions = new PackedPoints(rings * segments + 2);
        positions.set(0, 0f, radius, 0f);
        positions.set(1, 0f, -radius, 0f);
        for (int ring = 0; ring < rings; ring++) {
            double polar = Math.PI * (ring + 1) / (rings + 1);
            for (int column = 0; column < segments; column++) {
                double azimuth = 2 * Math.PI * column / segments;
                positions.set(2 + ring * segments + column, (float) (radius * Math.sin(polar) * Math.cos(azimuth)),
                        (float) (radius * Math.cos(polar)), (float) (radius * Math.sin(polar) * Math.sin(azimuth)));
            }
        }
        int faces = segments * 2 + (rings - 1) * segments;
        int[] sizes = new int[faces];
        int[] corners = new int[segments * 6 + (rings - 1) * segments * 4];
        int face = 0;
        int cursor = 0;
        for (int column = 0; column < segments; column++) {
            int next = (column + 1) % segments;
            int[] top = {0, 2 + next, 2 + column};
            int[] bottom = {1, 2 + (rings - 1) * segments + column, 2 + (rings - 1) * segments + next};
            sizes[face++] = 3;
            System.arraycopy(top, 0, corners, cursor, 3);
            cursor += 3;
            sizes[face++] = 3;
            System.arraycopy(bottom, 0, corners, cursor, 3);
            cursor += 3;
            for (int ring = 0; ring < rings - 1; ring++) {
                int upper = 2 + ring * segments;
                int lower = upper + segments;
                int[] quad = {upper + column, upper + next, lower + next, lower + column};
                sizes[face++] = 4;
                System.arraycopy(quad, 0, corners, cursor, 4);
                cursor += 4;
            }
        }
        return HalfEdgeMeshOps.bulkAllocateMixed(positions, sizes, corners);
    }
}
