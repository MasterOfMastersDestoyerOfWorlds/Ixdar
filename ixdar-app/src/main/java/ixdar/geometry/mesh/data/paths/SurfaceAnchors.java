package ixdar.geometry.mesh.data.paths;

import java.util.Arrays;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import ixdar.geometry.mesh.data.paths.query.NearestVertex;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** Ordered surface attachments. Traces keep native crossings until bound on their source mesh. */
public final class SurfaceAnchors {
    public static final int FIELDS = 4;
    public static final double SUM_TOLERANCE = 1e-6;
    public final int[] vertexId;
    public final int[] edgeId;
    public final int[] faceId;
    public final double[] fraction;
    public int[] fan;
    public int[] first;
    public int[] second;
    public int[] third;
    public double[] u;
    public double[] v;

    /**
     * Allocate face attachments for a stroke or a set of named landmarks.
     *
     * @param count number of points
     */
    public SurfaceAnchors(int count) {
        this(new int[count], new int[count], new int[count], new double[count]);
        Arrays.fill(vertexId, -1);
        Arrays.fill(edgeId, -1);
        Arrays.fill(faceId, -1);
        Arrays.fill(fraction, -1);
        fan = new int[count];
        first = new int[count];
        Arrays.fill(first, -1);
        second = new int[count];
        third = new int[count];
        u = new double[count];
        v = new double[count];
    }

    /**
     * Wrap a trace without copying or allocating triangle data for transient geodesic paths.
     *
     * @param vertices ordered vertex IDs
     * @param edges crossed edge IDs
     * @param faces interior face IDs, or null when only vertices and edges occur
     * @param fractions parameters along oriented edges
     */
    public SurfaceAnchors(int[] vertices, int[] edges, int[] faces, double[] fractions) {
        vertexId = vertices;
        edgeId = edges;
        faceId = faces == null ? new int[vertices.length] : faces;
        if (faces == null) {
            Arrays.fill(faceId, -1);
        }
        fraction = fractions;
    }

    /**
     * Copy a stroke before applying a set of edits that may still be refused.
     *
     * @param other original point collection
     */
    public SurfaceAnchors(SurfaceAnchors other) {
        this(other.vertexId.clone(), other.edgeId.clone(), other.faceId.clone(), other.fraction.clone());
        if (other.fan != null) {
            fan = other.fan.clone();
            first = other.first.clone();
            second = other.second.clone();
            third = other.third.clone();
            u = other.u.clone();
            v = other.v.clone();
        }
    }

    /**
     * Bind one fan triangle with its ordered corners for validation across poses.
     *
     * @param mesh surface in the requested frame
     * @param index slot in the collection
     * @param face supporting face
     * @param triangle zero-based fan index
     * @param weightB weight at corner triangle + 1
     * @param weightC weight at corner triangle + 2
     * @throws IllegalArgumentException if the face, fan or weights are invalid
     */
    public void bind(MeshTopology mesh, int index, int face, int triangle, double weightB, double weightC) {
        if (face < 0 || !mesh.hasFace(face) || triangle < 0 || triangle > mesh.faceVertexCount(face) - 3
                || !(weightB >= 0 && weightC >= 0 && weightB + weightC <= 1 + SUM_TOLERANCE)) {
            throw new IllegalArgumentException("Invalid surface anchor on face " + face);
        }
        faceId[index] = face;
        fan[index] = triangle;
        first[index] = mesh.faceVertexAt(face, 0);
        second[index] = mesh.faceVertexAt(face, triangle + 1);
        third[index] = mesh.faceVertexAt(face, triangle + 2);
        u[index] = weightB;
        v[index] = weightC;
    }

    /**
     * Freeze native trace crossings into triangle coordinates without changing any cutting IDs on the trace.
     *
     * @param mesh surface in the requested frame
     * @param points surface positions for interior trace points
     * @return the bound collection
     * @throws IllegalArgumentException if no supporting face exists or the edge parameter is invalid
     */
    public SurfaceAnchors resolve(MeshTopology mesh, PackedPoints points) {
        if (fan != null) {
            return this;
        }
        SurfaceAnchors result = new SurfaceAnchors(points.size());
        for (int index = 0; index < points.size(); index++) {
            if (vertexId[index] >= 0) {
                result.along(mesh, index, vertexId[index], vertexId[index], 0);
            } else if (edgeId[index] >= 0) {
                int half = mesh.edgeHalfEdge(edgeId[index]);
                result.along(mesh, index, mesh.halfEdgeVertex(half), mesh.halfEdgeEndVertex(half), fraction[index]);
            } else if (faceId[index] < 0 || !Float.isFinite(project(result, mesh, index, faceId[index],
                    points.at(index), Float.POSITIVE_INFINITY))) {
                throw new IllegalArgumentException("Missing trace attachment at " + index);
            }
        }
        return result;
    }

    /** Bind a vertex or directed crossing to its first supporting fan. */
    private void along(MeshTopology mesh, int index, int start, int end, double fraction) {
        if (!(fraction >= 0 && fraction <= 1)) {
            throw new IllegalArgumentException("Invalid crossing fraction");
        }
        for (int i = 0; i < mesh.vertexFaceCount(start); i++) {
            int faceId = mesh.vertexFaceAt(start, i);
            int corners = mesh.faceVertexCount(faceId);
            for (int k = 0; k + 2 < corners; k++) {
                int x = mesh.faceVertexAt(faceId, 0);
                int y = mesh.faceVertexAt(faceId, k + 1);
                int z = mesh.faceVertexAt(faceId, k + 2);
                if ((x == start || y == start || z == start) && (x == end || y == end || z == end)) {
                    double weightB = (start == y ? 1 - fraction : 0) + (end == y ? fraction : 0);
                    double weightC = (start == z ? 1 - fraction : 0) + (end == z ? fraction : 0);
                    bind(mesh, index, faceId, k, weightB, weightC);
                    return;
                }
            }
        }
        throw new IllegalArgumentException("No supporting face for surface anchor");
    }

    /**
     * Bind a spline's ordered controls on its original surface.
     *
     * @param mesh surface in the requested frame
     * @param vertices ordered vertex IDs
     * @param count number of points
     * @return vertex attachments in input order
     */
    public static SurfaceAnchors vertices(MeshTopology mesh, int[] vertices, int count) {
        var result = new SurfaceAnchors(count);
        for (int i = 0; i < count; i++) {
            int vertex = vertices[i];
            result.along(mesh, i, vertex, vertex, 0);
            result.vertexId[i] = vertex;
        }
        return result;
    }

    /**
     * Serialize a landmark with the original shorter row for triangles.
     *
     * @param mesh surface in the requested frame
     * @param index slot in the collection
     * @param name unique landmark name
     * @return one DSL landmark
     * @throws IllegalArgumentException if the landmark name contains a delimiter or is empty
     */
    public String row(MeshTopology mesh, int index, String name) {
        if (name.isBlank() || name.indexOf(',') >= 0 || name.contains(";")) {
            throw new IllegalArgumentException("Invalid anchor name");
        }
        sample(mesh, index, new Vector3f(), null);
        String prefix = name + "," + faceId[index] + ",";
        if (mesh.faceVertexCount(faceId[index]) > 3) {
            prefix += fan[index] + ",";
        }
        double total = Math.max(1, u[index] + v[index]);
        return prefix + first[index] + "," + second[index] + "," + third[index] + ","
                + Math.max(0, 1 - u[index] - v[index]) + "," + u[index] / total + "," + v[index] / total;
    }

    /**
     * Sample a bound attachment. Legacy strokes first acquire corner IDs on their base mesh.
     *
     * @param mesh surface in the requested frame
     * @param index slot in the collection
     * @param dest receives the position
     * @param normal receives the unit normal, or null
     * @return dest
     * @throws IllegalArgumentException if the supporting corners changed or the normal is undefined
     */
    public Vector3f sample(MeshTopology mesh, int index, Vector3f dest, Vector3f normal) {
        if (fan == null) {
            throw new IllegalArgumentException("Resolve trace anchors on their source mesh first");
        }
        int face = faceId[index];
        if (first[index] < 0) {
            bind(mesh, index, face, fan[index], u[index], v[index]);
        }
        if (face < 0 || !mesh.hasFace(face) || mesh.faceVertexCount(face) < fan[index] + 3
                || mesh.faceVertexAt(face, 0) != first[index] || mesh.faceVertexAt(face, fan[index] + 1) != second[index]
                || mesh.faceVertexAt(face, fan[index] + 2) != third[index]) {
            throw new IllegalArgumentException("Surface anchor topology changed on face " + face);
        }
        Vector3f corner = new Vector3f();
        mesh.vertexPosition(first[index], dest);
        float b = (float) u[index];
        float c = (float) v[index];
        if (normal != null) {
            mesh.vertexPosition(second[index], normal).sub(dest);
            normal.cross(mesh.vertexPosition(third[index], corner).sub(dest)).normalize();
            if (!normal.isFinite() || normal.lengthSquared() == 0) {
                throw new IllegalArgumentException("Degenerate anchor triangle on face " + face);
            }
        }
        dest.mul(1f - b - c).fma(b, mesh.vertexPosition(second[index], corner));
        return dest.fma(c, mesh.vertexPosition(third[index], corner));
    }

    /**
     * Project onto incident faces within two rings of the nearest vertex.
     *
     * @param mesh surface in the requested frame
     * @param nearest vertex index of the source mesh
     * @param point query in mesh coordinates
     * @param index slot in the collection
     * @return supporting face or -1 if none exists
     */
    public int anchor(MeshTopology mesh, NearestVertex nearest, Vector3fc point, int index) {
        int start = nearest.nearest(point, Float.POSITIVE_INFINITY);
        if (start < 0) {
            return -1;
        }
        float best = Float.POSITIVE_INFINITY;
        for (int at = 0; at < mesh.vertexFaceCount(start); at++) {
            best = project(this, mesh, index, mesh.vertexFaceAt(start, at), point, best);
            if (best == 0) {
                return faceId[index];
            }
        }
        for (int edge = 0; edge < mesh.vertexEdgeCount(start); edge++) {
            int neighbor = mesh.edgeOtherVertex(mesh.vertexEdgeAt(start, edge), start);
            int adjacent = mesh.vertexFaceCount(neighbor);
            for (int at = 0; at < adjacent; at++) {
                best = project(this, mesh, index, mesh.vertexFaceAt(neighbor, at), point, best);
            }
        }
        return Float.isFinite(best) ? faceId[index] : -1;
    }

    /**
     * Carry a projected point between refinement and sculpt meshes with corresponding face corners.
     *
     * @param source projection mesh
     * @param nearest search index for the source
     * @param point position to project
     * @param target mesh with matching fan order
     * @param faceMap target face for each source face
     * @param dest receives the carried point
     * @return dest
     * @throws IllegalArgumentException if the source has no supporting face
     */
    public Vector3f transfer(MeshTopology source, NearestVertex nearest, Vector3fc point, MeshTopology target,
            int[] faceMap, Vector3f dest) {
        int face = anchor(source, nearest, point, 0);
        if (face < 0) {
            throw new IllegalArgumentException("No supporting face for transfer");
        }
        bind(target, 0, faceMap[face], fan[0], u[0], v[0]);
        return sample(target, 0, dest, null);
    }

    /** Improve a squared-distance bound within a polygon fan (Ericson, section 5.1.5). */
    private static float project(SurfaceAnchors target, MeshTopology mesh, int index, int faceId, Vector3fc point,
            float best) {
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();
        Vector3f c = new Vector3f();
        int corners = mesh.faceVertexCount(faceId);
        mesh.vertexPosition(mesh.faceVertexAt(faceId, 0), a);
        for (int fan = 0; fan + 2 < corners; fan++) {
            mesh.vertexPosition(mesh.faceVertexAt(faceId, fan + 1), b).sub(a);
            mesh.vertexPosition(mesh.faceVertexAt(faceId, fan + 2), c).sub(a);
            float apX = point.x() - a.x;
            float apY = point.y() - a.y;
            float apZ = point.z() - a.z;
            float d1 = b.x * apX + b.y * apY + b.z * apZ;
            float d2 = c.x * apX + c.y * apY + c.z * apZ;
            float bb = b.lengthSquared();
            float bc = b.dot(c);
            float cc = c.lengthSquared();
            float d3 = d1 - bb;
            float d4 = d2 - bc;
            float d5 = d1 - bc;
            float d6 = d2 - cc;
            float vc = d1 * d4 - d3 * d2;
            float vb = d5 * d2 - d1 * d6;
            float va = d3 * d6 - d5 * d4;
            float u;
            float v;
            if (d1 <= 0f && d2 <= 0f) {
                u = 0f;
                v = 0f;
            } else if (d3 >= 0f && d4 <= d3) {
                u = 1f;
                v = 0f;
            } else if (d6 >= 0f && d5 <= d6) {
                u = 0f;
                v = 1f;
            } else if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
                u = d1 / (d1 - d3);
                v = 0f;
            } else if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
                u = 0f;
                v = d2 / (d2 - d6);
            } else if (va <= 0f && d4 - d3 >= 0f && d5 - d6 >= 0f) {
                v = (d4 - d3) / ((d4 - d3) + (d5 - d6));
                u = 1f - v;
            } else {
                float denominator = 1f / (va + vb + vc);
                u = vb * denominator;
                v = vc * denominator;
            }
            float offX = a.x + u * b.x + v * c.x - point.x();
            float offY = a.y + u * b.y + v * c.y - point.y();
            float offZ = a.z + u * b.z + v * c.z - point.z();
            float distance = offX * offX + offY * offY + offZ * offZ;
            if (distance < best) {
                best = distance;
                target.bind(mesh, index, faceId, fan, u, v);
            }
        }
        return best;
    }
}
