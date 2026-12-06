package ixdar.nodegraph.field;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.NodeContext;

/**
 * The points of a geometry bundle as a field domain: curve points when the bundle carries a curve,
 * else mesh vertices in dense order. Placement nodes (instance_on_points, scatter_points) and the
 * field nodes given a {@code geometry} port read the same order, so a field has one element per
 * placed point.
 */
public final class PointDomain {
    public static final float MIN_LENGTH_SQUARED = 1e-20f;

    private PointDomain() {
    }

    /**
     * A field node's {@code geometry} input, the points or mesh its values are over, or a failure
     * naming the missing argument when the statement gives none.
     *
     * @param ctx  the field node's context
     * @param port the node's geometry port
     * @return the geometry, or null after reporting the failure
     */
    public static GeometryBundle required(NodeContext ctx, InputPort port) {
        GeometryBundle geometry = ctx.getInput(port.name, GeometryBundle.class);
        if (geometry == null) {
            ctx.reportFailure("a field node needs " + port.name + "=, the mesh or curve whose points its values"
                    + " are over, e.g. input_position(" + port.name + "=grid.mesh)");
        }
        return geometry;
    }

    /**
     * The identity index field {@code data[i] = i} over a geometry's elements: a curve's points,
     * else the larger of its mesh's vertex and face counts, so one field indexes either domain.
     *
     * @param bundle geometry to count
     * @return a {@link FloatField} of indices, or {@code 0f} when there are no elements
     */
    public static Object indices(GeometryBundle bundle) {
        MeshTopology mesh = bundle.mesh();
        int count = bundle.slots().get(CurveGeometry.SLOT) instanceof CurveGeometry curve ? curve.pointCount()
                : mesh == null ? 0 : Math.max(mesh.vertexCount(), mesh.faceCount());
        if (count == 0) {
            return 0f;
        }
        float[] data = new float[count];
        for (int index = 0; index < count; index++) {
            data[index] = index;
        }
        return new FloatField(data);
    }

    /**
     * Points of the bundle: its curve's points when it has a curve, else its mesh vertices.
     *
     * @param bundle geometry to read; may be null
     * @return the points in domain order, empty when the bundle holds neither
     */
    public static PackedPoints points(GeometryBundle bundle) {
        if (bundle == null) {
            return new PackedPoints();
        }
        if (bundle.slots().get(CurveGeometry.SLOT) instanceof CurveGeometry curve) {
            return curve.positions;
        }
        return bundle.mesh() == null ? new PackedPoints() : bundle.mesh().packedPositions(null);
    }

    /**
     * Tangent of every domain point: along the first outgoing edge for a mesh vertex, along the
     * polyline (central difference, one-sided at an open end) for a curve point.
     *
     * @param bundle geometry to read; may be null
     * @return one unit tangent per domain point; +X where a point has no direction
     */
    public static Vector3Field tangents(GeometryBundle bundle) {
        if (bundle != null && bundle.slots().get(CurveGeometry.SLOT) instanceof CurveGeometry curve) {
            return new Vector3Field(curveTangents(curve));
        }
        MeshTopology mesh = bundle == null ? null : bundle.mesh();
        return new Vector3Field(mesh == null ? new PackedPoints() : mesh.firstEdgeDirections());
    }

    /**
     * Normal of every domain point: the vertex normal for a mesh, and for a curve the unit vector
     * in the curve's own plane perpendicular to its tangent and pointing away from its centroid,
     * so a stone on a ring band has its up axis outward.
     *
     * @param bundle geometry to read; may be null
     * @return one unit normal per domain point
     */
    public static Vector3Field normals(GeometryBundle bundle) {
        if (bundle != null && bundle.slots().get(CurveGeometry.SLOT) instanceof CurveGeometry curve) {
            return new Vector3Field(curveNormals(curve));
        }
        MeshTopology mesh = bundle == null ? null : bundle.mesh();
        int count = mesh == null ? 0 : mesh.vertexCount();
        PackedPoints normals = new PackedPoints(count);
        Vector3f normal = new Vector3f();
        for (int vertex = 0; vertex < count; vertex++) {
            normals.set(vertex, mesh.vertexNormal(mesh.vertexIdAt(vertex), normal));
        }
        return new Vector3Field(normals);
    }

    /**
     * Tangent of every curve point by central difference along its polyline, one-sided at an open
     * end and wrapping on a closed curve.
     *
     * @param curve curves to read
     * @return one unit tangent per point; +X where neighbours coincide
     */
    public static PackedPoints curveTangents(CurveGeometry curve) {
        PackedPoints tangents = new PackedPoints(curve.pointCount());
        Vector3f direction = new Vector3f();
        for (int k = 0; k < curve.curveCount(); k++) {
            int first = curve.curveOffsets[k];
            int count = curve.curveOffsets[k + 1] - first;
            for (int local = 0; local < count; local++) {
                int before = curve.closed[k] ? (local + count - 1) % count : Math.max(local - 1, 0);
                int after = curve.closed[k] ? (local + 1) % count : Math.min(local + 1, count - 1);
                direction.set(curve.positions.at(first + after)).sub(curve.positions.at(first + before));
                if (direction.lengthSquared() >= MIN_LENGTH_SQUARED) {
                    direction.normalize();
                } else {
                    direction.set(1f, 0f, 0f);
                }
                tangents.set(first + local, direction);
            }
        }
        return tangents;
    }

    /**
     * Normal of every curve point: perpendicular to the tangent in the plane of its curve (the
     * Newell normal of its points), flipped to point away from the curve's centroid.
     *
     * @param curve curves to read
     * @return one unit normal per point
     */
    public static PackedPoints curveNormals(CurveGeometry curve) {
        PackedPoints tangents = curveTangents(curve);
        PackedPoints normals = new PackedPoints(curve.pointCount());
        Vector3f centroid = new Vector3f();
        Vector3f plane = new Vector3f();
        Vector3f cross = new Vector3f();
        Vector3f normal = new Vector3f();
        int owner = -1;
        int end = 0;
        for (int point = 0; point < normals.size(); point++) {
            while (point == end) {
                owner++;
                end = curve.curveOffsets[owner + 1];
                centroid.zero();
                plane.zero();
                for (int member = curve.curveOffsets[owner]; member < end; member++) {
                    int successor = member + 1 < end ? member + 1 : curve.curveOffsets[owner];
                    centroid.add(curve.positions.at(member));
                    plane.add(curve.positions.at(member).cross(curve.positions.at(successor), cross));
                }
                centroid.div(Math.max(end - curve.curveOffsets[owner], 1));
            }
            Vector3f tangent = tangents.at(point);
            Vector3f axis = plane;
            if (plane.lengthSquared() < MIN_LENGTH_SQUARED) {
                float x = Math.abs(tangent.x);
                float y = Math.abs(tangent.y);
                float z = Math.abs(tangent.z);
                axis = new Vector3f(x <= y && x <= z ? 1f : 0f, y < x && y <= z ? 1f : 0f, z < x && z < y ? 1f : 0f);
            }
            axis.cross(tangent, normal);
            if (normal.lengthSquared() >= MIN_LENGTH_SQUARED) {
                normal.normalize();
            }
            if (normal.dot(curve.positions.at(point).sub(centroid)) < 0f) {
                normal.negate();
            }
            normals.set(point, normal);
        }
        return normals;
    }
}
