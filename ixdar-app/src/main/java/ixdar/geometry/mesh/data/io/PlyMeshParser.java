package ixdar.geometry.mesh.data.io;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * Reads ASCII and binary (little- and big-endian) PLY into a mesh ({@link MeshLoader#indexedMesh}):
 * vertex positions, optional {@code nx/ny/nz} normals (computed from the faces when absent), and a
 * face list assembled by {@link OffMeshParser#buildMesh}.
 */
public final class PlyMeshParser {

    public static final String ELEMENT = "element";

    public static final String PROPERTY = "property";

    public static final String FORMAT = "format";

    public static final String ASCII = "ascii";

    public static final String BINARY_LITTLE_ENDIAN = "binary_little_endian";

    public static final String BINARY_BIG_ENDIAN = "binary_big_endian";

    public static final String LIST = "list";

    public static final String VERTEX_ELEMENT = "vertex";

    public static final String FACE_ELEMENT = "face";

    private static final String LINE_BREAK = "\n";

    private static final List<String> VERTEX_FIELDS = List.of("x", "y", "z", "nx", "ny", "nz");

    private static final int NORMAL_FIELD = 3;

    private static final int BYTE_MASK = 0xFF;

    private static final int SHORT_MASK = 0xFFFF;

    private static final long INT_MASK = 0xFFFFFFFFL;

    private static final String FLOAT_TYPE = "float";

    private static final String UCHAR_TYPE = "uchar";

    private static final String INT_TYPE = "int";

    private static final int LIST_FIELDS = 5;

    private PlyMeshParser() {
    }

    /**
     * Parse a PLY file, ASCII or binary of either byte order.
     *
     * @param content the file's bytes
     * @return the mesh, or an empty one when the file declares no vertices; vertex normals are
     *     computed from the faces when the file carries none
     * @throws IOException if the format is unknown, the body ends early, or an ASCII body line is
     *     malformed
     */
    public static MeshTopology load(byte[] content) throws IOException {
        return load(content, false);
    }

    /**
     * Read polygons with optional fan triangulation before mesh construction.
     *
     * @param content PLY file bytes
     * @param triangulate split each polygon as OBJ does
     * @return parsed mesh
     * @throws IOException on malformed input
     */
    public static MeshTopology load(byte[] content, boolean triangulate) throws IOException {
        String format = ASCII;
        List<String> elementNames = new ArrayList<>();
        List<Integer> elementCounts = new ArrayList<>();
        List<List<String[]>> elementProperties = new ArrayList<>();
        int lineStart = 0;
        while (lineStart < content.length) {
            int end = lineStart;
            while (end < content.length && content[end++] != '\n') {
            }
            String line = new String(content, lineStart, end - lineStart, StandardCharsets.ISO_8859_1).trim();
            lineStart = end;
            if (line.equals(MeshLoader.END_HEADER)) {
                break;
            }
            String[] parts = line.split(MeshLoader.S);
            if (parts[0].equals(FORMAT)) {
                format = parts.length < 2 ? "" : parts[1];
            } else if (parts[0].equals(ELEMENT) && parts.length >= HalfEdgeMesh.TRIANGLE_CORNERS) {
                elementNames.add(parts[1]);
                elementCounts.add(Integer.parseInt(parts[2]));
                elementProperties.add(new ArrayList<>());
            } else if (parts[0].equals(PROPERTY) && !elementNames.isEmpty()) {
                elementProperties.get(elementNames.size() - 1).add(parts);
            }
        }
        boolean ascii = format.equals(ASCII);
        if (!ascii && !format.equals(BINARY_LITTLE_ENDIAN) && !format.equals(BINARY_BIG_ENDIAN)) {
            throw new IOException("Unknown PLY format: " + format);
        }
        int vertexElement = elementNames.indexOf(VERTEX_ELEMENT);
        if (vertexElement < 0 || elementCounts.get(vertexElement) == 0) {
            return new HalfEdgeMesh();
        }
        List<String> vertexProperties = new ArrayList<>();
        for (String[] declaration : elementProperties.get(vertexElement)) {
            vertexProperties.add(declaration[declaration.length - 1]);
        }
        int vertexCount = elementCounts.get(vertexElement);
        int last = elementNames.size() - 1;
        boolean packed = false;
        if (triangulate && !ascii && elementNames.get(last).equals(FACE_ELEMENT)
                && elementNames.indexOf(FACE_ELEMENT) == last && elementCounts.get(last) > 0
                && elementProperties.get(last).size() == 1) {
            String[] polygon = elementProperties.get(last).get(0);
            packed = polygon.length == LIST_FIELDS && polygon[1].equals(LIST)
                    && polygon[2].equals(UCHAR_TYPE) && polygon[3].equals(INT_TYPE);
        }
        boolean hasNormals = vertexProperties.contains(VERTEX_FIELDS.get(NORMAL_FIELD));
        ByteBuffer data = ByteBuffer.wrap(content).order(format.equals(BINARY_LITTLE_ENDIAN)
                ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        data.position(lineStart);
        if (packed && last == 1 && (vertexProperties.equals(VERTEX_FIELDS.subList(0, PackedPoints.XYZ))
                || vertexProperties.equals(VERTEX_FIELDS))
                && elementProperties.get(0).stream().allMatch(p -> p[1].equals(FLOAT_TYPE))) {
            if (vertexCount < 0 || (long) vertexCount * vertexProperties.size() * Float.BYTES > data.remaining()) {
                throw new IOException("Invalid PLY vertex count");
            }
            if (hasNormals) {
                PackedPoints points = new PackedPoints(vertexCount);
                PackedPoints directions = new PackedPoints(vertexCount);
                for (int i = 0; i < vertexCount; i++) {
                    points.set(i, data.getFloat(), data.getFloat(), data.getFloat());
                    directions.set(i, data.getFloat(), data.getFloat(), data.getFloat());
                }
                return packedFans(data, elementCounts.get(last), points, directions);
            }
            float[] xyz = new float[vertexCount * PackedPoints.XYZ];
            data.asFloatBuffer().get(xyz);
            data.position(data.position() + xyz.length * Float.BYTES);
            return packedFans(data, elementCounts.get(last), PackedPoints.view(xyz, 0, PackedPoints.XYZ), null);
        }
        PackedPoints positions = new PackedPoints(vertexCount);
        PackedPoints normals = new PackedPoints(vertexCount);
        List<int[]> faces = new ArrayList<>();

        if (ascii) {
            String[] lines = new String(content, lineStart, content.length - lineStart, StandardCharsets.ISO_8859_1)
                    .split(LINE_BREAK);
            int[] columns = new int[VERTEX_FIELDS.size()];
            for (int field = 0; field < columns.length; field++) {
                columns[field] = vertexProperties.indexOf(VERTEX_FIELDS.get(field));
            }
            int cursor = 0;
            for (int vertex = 0; vertex < vertexCount; vertex++) {
                String[] parts = bodyLine(lines, cursor, vertex, VERTEX_ELEMENT);
                cursor = nextLine(lines, cursor);
                positions.set(vertex, component(parts, columns[0]), component(parts, columns[1]),
                        component(parts, columns[2]));
                normals.set(vertex, component(parts, columns[NORMAL_FIELD]),
                        component(parts, columns[NORMAL_FIELD + 1]),
                        component(parts, columns[NORMAL_FIELD + 2]));
            }
            int faceElement = elementNames.indexOf(FACE_ELEMENT);
            int faceCount = faceElement < 0 ? 0 : elementCounts.get(faceElement);
            for (int face = 0; face < faceCount; face++) {
                String[] parts = bodyLine(lines, cursor, face, FACE_ELEMENT);
                cursor = nextLine(lines, cursor);
                int[] corners = new int[Integer.parseInt(parts[0])];
                for (int corner = 0; corner < corners.length; corner++) {
                    corners[corner] = Integer.parseInt(parts[corner + 1]);
                }
                faces.add(corners);
            }
        } else {
            float[] row = new float[VERTEX_FIELDS.size()];
            try {
                for (int element = 0; element < elementNames.size(); element++) {
                    if (packed && element == last) {
                        return packedFans(data, elementCounts.get(last), positions, hasNormals ? normals : null);
                    }
                    boolean vertexRows = element == vertexElement;
                    boolean faceRows = elementNames.get(element).equals(FACE_ELEMENT);
                    for (int index = 0; index < elementCounts.get(element); index++) {
                        boolean faceListRead = false;
                        for (String[] declaration : elementProperties.get(element)) {
                            if (!declaration[1].equals(LIST)) {
                                double value = readValue(data, declaration[1]);
                                int slot = vertexRows ? VERTEX_FIELDS.indexOf(declaration[2]) : -1;
                                if (slot >= 0) {
                                    row[slot] = (float) value;
                                }
                                continue;
                            }
                            int[] corners = new int[(int) readValue(data, declaration[2])];
                            for (int corner = 0; corner < corners.length; corner++) {
                                corners[corner] = (int) readValue(data, declaration[3]);
                            }
                            if (faceRows && !faceListRead) {
                                faces.add(corners);
                                faceListRead = true;
                            }
                        }
                        if (vertexRows) {
                            positions.set(index, row[0], row[1], row[2]);
                            normals.set(index, row[NORMAL_FIELD], row[NORMAL_FIELD + 1],
                                    row[NORMAL_FIELD + 2]);
                        }
                    }
                }
            } catch (BufferUnderflowException truncated) {
                throw new IOException("PLY body ends before the header's counts are satisfied", truncated);
            }
        }
        if (triangulate) {
            return MeshLoader.triangleFans(positions, hasNormals ? normals : null, faces, null);
        }
        return OffMeshParser.buildMesh(positions, hasNormals ? normals : null, faces);
    }

    /**
     * Decode byte-counted integer polygons in file order without allocating a row per face.
     * @param data first polygon in file byte order
     * @param faces declared polygon count
     * @param positions decoded vertex coordinates
     * @param normals optional authored normals
     * @return packed triangles with lazy connectivity
     * @throws IOException on invalid indices or truncated polygons
     */
    private static MeshTopology packedFans(ByteBuffer data, int faces, PackedPoints positions, PackedPoints normals)
            throws IOException {
        int firstFace = data.position();
        long triangles = 0;
        for (int face = 0; face < faces; face++) {
            int size = data.hasRemaining() ? data.get() & BYTE_MASK : -1;
            if (size < 0 || size * Integer.BYTES > data.remaining()) {
                throw new IOException("Truncated PLY polygon " + face);
            }
            triangles += Math.max(0, size - 2);
            data.position(data.position() + size * Integer.BYTES);
        }
        if (triangles == 0) {
            return new HalfEdgeMesh();
        }
        data.position(firstFace);
        int[] indices = new int[Math.toIntExact(triangles * HalfEdgeMesh.TRIANGLE_CORNERS)];
        int cursor = 0;
        for (int face = 0; face < faces; face++) {
            int size = data.get() & BYTE_MASK;
            int first = 0;
            int previous = 0;
            for (int corner = 0; corner < size; corner++) {
                int vertex = data.getInt();
                if (vertex < 0 || vertex >= positions.size()) {
                    throw new IOException("Invalid PLY vertex index " + vertex);
                }
                if (corner == 0) {
                    first = vertex;
                } else if (corner >= 2) {
                    indices[cursor++] = first;
                    indices[cursor++] = previous;
                    indices[cursor++] = vertex;
                }
                previous = vertex;
            }
        }
        return normals == null ? ArrayMesh.assembled(positions, indices, HalfEdgeMesh.TRIANGLE_CORNERS)
                : ArrayMesh.fromDecoded(positions, normals, indices, HalfEdgeMesh.TRIANGLE_CORNERS);
    }

    /**
     * One scalar of a binary body.
     *
     * @param data the body, positioned at the value
     * @param type PLY type name, {@code float} and {@code float32} spellings alike
     * @return the value widened to double, unsigned types as their unsigned value
     * @throws IOException if the type is not a PLY scalar type
     */
    private static double readValue(ByteBuffer data, String type) throws IOException {
        return switch (type) {
            case "char", "int8" -> data.get();
            case UCHAR_TYPE, "uint8" -> data.get() & BYTE_MASK;
            case "short", "int16" -> data.getShort();
            case "ushort", "uint16" -> data.getShort() & SHORT_MASK;
            case INT_TYPE, "int32" -> data.getInt();
            case "uint", "uint32" -> data.getInt() & INT_MASK;
            case FLOAT_TYPE, "float32" -> data.getFloat();
            case "double", "float64" -> data.getDouble();
            default -> throw new IOException("Unknown PLY property type: " + type);
        };
    }

    /**
     * Split the next non-blank body line into its fields.
     *
     * @param lines the whole document
     * @param cursor line to read from
     * @param index which element of its kind is being read, for the diagnostic
     * @param element element name, for the diagnostic
     * @return the line's fields
     * @throws IOException if the body ends before the header's counts are satisfied
     */
    private static String[] bodyLine(String[] lines, int cursor, int index, String element)
            throws IOException {
        int at = cursor;
        while (at < lines.length && lines[at].trim().isEmpty()) {
            at++;
        }
        if (at >= lines.length) {
            throw new IOException("PLY body ends before " + element + " " + index);
        }
        return lines[at].trim().split(MeshLoader.S);
    }

    /**
     * Where the line after the one {@link #bodyLine} read begins.
     *
     * @param lines the whole document
     * @param cursor line {@link #bodyLine} was called with
     * @return index of the following line
     */
    private static int nextLine(String[] lines, int cursor) {
        int at = cursor;
        while (at < lines.length && lines[at].trim().isEmpty()) {
            at++;
        }
        return at + 1;
    }

    /**
     * One numeric field of a vertex line.
     *
     * @param parts the line's fields
     * @param column column to read, or {@code -1} for a property the document omits
     * @return the value, zero when the column is absent
     */
    private static float component(String[] parts, int column) {
        if (column < 0 || column >= parts.length) {
            return 0f;
        }
        return Float.parseFloat(parts[column]);
    }
}
