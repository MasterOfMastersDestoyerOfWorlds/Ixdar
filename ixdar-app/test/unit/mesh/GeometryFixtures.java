package unit.mesh;

import java.util.Map;
import java.util.function.IntFunction;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.field.Vector3Value;

/** File-backed test graphs. Each evaluation owns its mutable geometry. */
public final class GeometryFixtures {
    private static final String TUBE_HEIGHT = "tube.height";
    private static final String TUBE_SEGMENTS = "tube.segments";
    private static final String TUBE_RINGS = "tube.rings";
    private static final String POLYLINE = "polyline.dsl";
    private static final String GRID = "grid.dsl";
    private static final String U_TILES = "rest.u_tiles";
    private static final String V_TILES = "rest.v_tiles";
    private static final String MESH_OUTPUT = "mesh";
    private static final String NEXT_POINT = "; ";
    private static final String PATH_POINTS = "path.points";

    private GeometryFixtures() {
    }

    static NodeGraphRuntime graph(String file) {
        return NodeGraphRuntime.fromResource("test/resources/dsl/fixtures/" + file);
    }

    static GeometryBundle geometry(String file) {
        return geometry(file, Map.of());
    }

    static GeometryBundle geometry(String file, Map<String, Object> inputs) {
        return geometry(file, "geometry", inputs);
    }

    private static GeometryBundle geometry(String file, String output, Map<String, Object> inputs) {
        try {
            NodeGraphRuntime runtime = graph(file);
            return (GeometryBundle) runtime.executeGraphResult(runtime.lastId(), output, inputs);
        } catch (Exception failure) {
            throw new AssertionError("Cannot evaluate fixture " + file, failure);
        }
    }

    static GeometryBundle joined(int count, IntFunction<GeometryBundle> part) {
        GeometryBundle result = part.apply(0);
        for (int index = 1; index < count; index++) {
            result = geometry("join_meshes.dsl", Map.of("joined.a", result, "joined.b", part.apply(index)));
        }
        return result;
    }

    static GeometryBundle translatedCube(float offset) {
        return geometry("translated_cube.dsl", Map.of("block.translation", new Vector3Value(offset, offset, offset)));
    }

    static PackedPoints quadWithTip() {
        return points(0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0, 0, 2, 0);
    }

    static HalfEdgeMesh triangulatedGrid(int columns, int rows) {
        return (HalfEdgeMesh) geometry(GRID, Map.of(U_TILES, columns - 1,
                V_TILES, rows - 1,
                "rest.triangulate", true)).mesh();
    }

    static HalfEdgeMesh rightTriangle(float side) {
        return (HalfEdgeMesh) geometry("triangle.dsl", Map.of(
                "corners.points", "0,0,0; " + side + ",0,0; 0," + side + ",0")).mesh();
    }

    static GeometryBundle torus(float major, float minor, int around, int sides) {
        return geometry("torus.dsl", Map.of("surface.major_radius", major,
                "surface.minor_radius", minor,
                "surface.major_segments", around,
                "surface.minor_segments", sides));
    }

    static PackedPoints cylinderRows(int sides, int rows, float height) {
        return geometry("tube_rows.dsl", Map.of(TUBE_HEIGHT, height,
                TUBE_SEGMENTS, sides,
                TUBE_RINGS, rows,
                "upright.translation", new Vector3Value(0f, 0f, height / 2)))
                .mesh().packedPositions(null);
    }

    static PackedPoints xyGrid(int columns, int rows) {
        return gridPoints(columns, rows, 0);
    }

    static PackedPoints axialRows(int sides, int rows, float radius, float halfLength) {
        return geometry("axial_rows.dsl", Map.of("tube.radius", radius,
                TUBE_HEIGHT, 2 * halfLength,
                TUBE_SEGMENTS, sides,
                TUBE_RINGS, rows - 1)).mesh().packedPositions(null);
    }

    static HalfEdgeMesh roundTube(int sides, int rows, float radius, float length) {
        return (HalfEdgeMesh) geometry("round_tube.dsl", Map.of("barrel.segments", sides,
                "barrel.rings", rows - 1,
                "barrel.radius", radius,
                "barrel.height", length)).mesh();
    }

    static GeometryBundle weldedSphere(float size, int resolution) {
        return geometry("sphere.dsl", Map.of("raw.size", size,
                "raw.resolution", resolution));
    }

    static GeometryBundle icosphere(float radius, int subdivisions) {
        return geometry("icosphere.dsl", MESH_OUTPUT, Map.of("ball.radius", radius,
                "ball.subdivisions", subdivisions));
    }

    static GeometryBundle polyline(float... coordinates) {
        StringBuilder source = new StringBuilder();
        for (int index = 0; index < coordinates.length; index++) {
            if (index > 0) {
                source.append(index % 3 == 0 ? NEXT_POINT : ",");
            }
            source.append(coordinates[index]);
        }
        return geometry(POLYLINE, Map.of(PATH_POINTS, source.toString()));
    }

    static CurveGeometry planar(float[] xy, boolean closed) {
        double[] polygon = new double[xy.length];
        for (int index = 0; index < xy.length; index++) {
            polygon[index] = xy[index];
        }
        return CurveGeometry.of(geometry(POLYLINE, Map.of(PATH_POINTS, planarPointsText(polygon),
                "path.closed", closed)));
    }

    static String planarPointsText(double[] xy) {
        StringBuilder source = new StringBuilder();
        for (int coordinate = 0; coordinate < xy.length; coordinate += 2) {
            if (coordinate > 0) {
                source.append(NEXT_POINT);
            }
            source.append((float) xy[coordinate]).append(',').append((float) xy[coordinate + 1]).append(",0");
        }
        return source.toString();
    }

    static HalfEdgeMesh simplex() {
        return (HalfEdgeMesh) geometry("simplex.dsl", MESH_OUTPUT, Map.of()).mesh();
    }

    /**
     * Read ordered control points without interpolation between them.
     *
     * @param coordinates packed xyz triples with distinct consecutive points
     * @return positions in input order
     * @throws AssertionError if controls collapse during evaluation
     */
    public static PackedPoints points(float... coordinates) {
        PackedPoints positions = CurveGeometry.of(polyline(coordinates)).positions;
        if (positions.size() * 3 != coordinates.length) {
            throw new AssertionError("Curve node merged fixture points");
        }
        return positions;
    }

    static PackedPoints gridPoints(int columns, int rows, float bottom) {
        PackedPoints grid = geometry(GRID, Map.of(U_TILES, rows - 1,
                V_TILES, columns - 1)).mesh().packedPositions(null);
        for (int vertex = 0; vertex < grid.size(); vertex++) {
            float x = grid.get(vertex, 2) + (columns - 1) / 2f;
            float y = grid.get(vertex, 0) + (rows - 1) / 2f;
            grid.set(vertex, x, bottom + y, 0);
        }
        return grid;
    }

    static PackedPoints row(int count) {
        return xyGrid(count, 2).slice(0, count);
    }

    static PackedPoints strip(int columns, float bottom) {
        return gridPoints(columns, 2, bottom);
    }

    static PackedPoints planarPoints(float[][] corners) {
        float[] xy = new float[corners.length * 2];
        for (int index = 0; index < corners.length; index++) {
            xy[index * 2] = corners[index][0];
            xy[index * 2 + 1] = corners[index][1];
        }
        return planar(xy, false).positions;
    }

    static PackedPoints unitSquare() {
        return points(0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0);
    }
}

