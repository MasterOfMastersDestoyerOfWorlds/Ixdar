package ixdar.geometry.mesh.data.representation;

import org.joml.Vector3f;

/**
 * Borrowed fan triangles in active face order. Corner values are live vertex IDs,
 * including on edited meshes with gaps. Valid until the source is changed.
 * No mutable buffer or cursor escapes the view.
 */
public final class TriangleView {
    private final PackedPoints positions;
    private final int[] corners;

    TriangleView(PackedPoints positions, int[] corners) {
        this.positions = positions;
        this.corners = corners;
    }

    TriangleView(PackedPoints positions, int[] corners, int[] faceOfTriangle) {
        this(positions, corners);
        if (faceOfTriangle != null) {
            for (int face = 0; face < corners.length / 3; face++) {
                faceOfTriangle[face] = face;
            }
        }
    }

    /**
     * Size of the fan index buffer.
     * @return number of triangle corners
     */
    public int cornerCount() {
        return corners.length;
    }

    /**
     * Look up a corner in face winding order.
     * @param index flat triangle corner index
     * @return the original vertex ID
     */
    public int vertexId(int index) {
        return corners[index];
    }

    /**
     * Read coordinates without creating a point object.
     * @param vertexId live vertex ID, never a removed slot
     * @param dest caller-owned result
     * @return the coordinates copied into dest
     */
    public Vector3f position(int vertexId, Vector3f dest) {
        return positions.get(vertexId, dest);
    }

    /**
     * Measure one fan triangle without materializing its three positions.
     *
     * @param corner flat offset of the first corner, a multiple of three
     * @return unsigned triangle area
     */
    public double area(int corner) {
        return TriangleGeometry.area(positions, corners[corner], corners[corner + 1], corners[corner + 2]);
    }

    /**
     * Measure oriented volume using a previously gathered fan or the source's own triangles.
     *
     * @param mesh source of vertex coordinates
     * @param supplied triangle vertex IDs in fan order, or null to borrow them from the mesh
     * @return signed volume, positive for outward winding
     */
    public static double signedVolume(MeshTopology mesh, int[] supplied) {
        int[] corners = supplied == null ? mesh.readTriangles(null).corners : supplied;
        Vector3f first = new Vector3f();
        Vector3f second = new Vector3f();
        Vector3f third = new Vector3f();
        double tripleProducts = 0.0;
        for (int corner = 0; corner + 2 < corners.length; corner += 3) {
            mesh.vertexPosition(corners[corner], first);
            mesh.vertexPosition(corners[corner + 1], second);
            mesh.vertexPosition(corners[corner + 2], third);
            tripleProducts += first.dot(second.cross(third));
        }
        return tripleProducts / MeshTopology.TETRAHEDRA_PER_PARALLELEPIPED;
    }
}
