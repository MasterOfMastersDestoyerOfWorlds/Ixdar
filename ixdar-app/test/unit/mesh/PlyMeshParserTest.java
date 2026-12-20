package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.io.PlyMeshParser;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;

/**
 * {@link PlyMeshParser} reads ASCII, binary little-endian and binary big-endian PLY of one
 * counter-clockwise unit square in the XY plane (two triangles, plus a trailing byte per vertex the
 * parser must skip): a file with normals keeps them, a file without gets them computed from the faces.
 */
class PlyMeshParserTest {

    private static final float EPSILON = 1e-6f;

    private static final int SQUARE_VERTICES = 4;

    private static final int SQUARE_TRIANGLES = 2;

    private static final float[][] SQUARE = { { 0, 0, 0 }, { 1, 0, 0 }, { 1, 1, 0 }, { 0, 1, 0 } };

    private static final int[][] SQUARE_FACES = { { 0, 1, 2 }, { 0, 2, 3 } };

    private static final float STORED_NORMAL_Z = -1f;

    private static final float COMPUTED_NORMAL_Z = 1f;

    private static final int SKIPPED_BYTE = 200;

    private static final int FLOATS_WITH_NORMALS = 6;

    @Test
    void asciiWithNormalsKeepsThem() throws IOException {
        assertSquare(square(PlyMeshParser.ASCII, true, true), STORED_NORMAL_Z);
    }

    @Test
    void asciiWithoutNormalsComputesThem() throws IOException {
        assertSquare(square(PlyMeshParser.ASCII, false, true), COMPUTED_NORMAL_Z);
    }

    @Test
    void binaryLittleEndianWithNormalsKeepsThem() throws IOException {
        assertSquare(square(PlyMeshParser.BINARY_LITTLE_ENDIAN, true, true), STORED_NORMAL_Z);
    }

    @Test
    void binaryLittleEndianWithoutNormalsComputesThem() throws IOException {
        assertSquare(square(PlyMeshParser.BINARY_LITTLE_ENDIAN, false, true), COMPUTED_NORMAL_Z);
    }

    @Test
    void binaryBigEndianWithNormalsKeepsThem() throws IOException {
        assertSquare(square(PlyMeshParser.BINARY_BIG_ENDIAN, true, true), STORED_NORMAL_Z);
    }

    @Test
    void binaryBigEndianWithoutNormalsComputesThem() throws IOException {
        assertSquare(square(PlyMeshParser.BINARY_BIG_ENDIAN, false, true), COMPUTED_NORMAL_Z);
    }

    @Test
    void truncatedBinaryBodyIsRejected() {
        byte[] whole = square(PlyMeshParser.BINARY_LITTLE_ENDIAN, false, true);
        byte[] truncated = Arrays.copyOf(whole, whole.length - 2);

        assertThrows(IOException.class, () -> PlyMeshParser.load(truncated));
    }

    @Test
    void binaryFansPreserveQuadOrderAndNormals() throws IOException {
        for (String format : new String[] { PlyMeshParser.BINARY_LITTLE_ENDIAN, PlyMeshParser.BINARY_BIG_ENDIAN }) {
            for (boolean stored : new boolean[] { false, true }) {
                byte[] bytes = square(format, stored, false);
                MeshTopology mesh = assertInstanceOf(ArrayMesh.class, PlyMeshParser.load(bytes, true));
                assertEquals(SQUARE_TRIANGLES, mesh.faceCount());
                for (int face = 0; face < SQUARE_TRIANGLES; face++) {
                    for (int corner = 0; corner < SQUARE_FACES[face].length; corner++) {
                        assertEquals(SQUARE_FACES[face][corner], mesh.faceVertexAt(face, corner));
                    }
                }
                assertEquals(stored ? STORED_NORMAL_Z : COMPUTED_NORMAL_Z,
                        mesh.vertexNormal(0, new Vector3f()).z, EPSILON);
                assertEquals(1, PlyMeshParser.load(bytes).faceCount());
                assertThrows(IOException.class, () -> PlyMeshParser.load(Arrays.copyOf(bytes, bytes.length - 1), true));
                Arrays.fill(bytes, bytes.length - Integer.BYTES, bytes.length, (byte) -1);
                assertThrows(IOException.class, () -> PlyMeshParser.load(bytes, true));
            }
        }
    }

    @Test
    void extraVertexPropertiesKeepBinaryFansAligned() throws IOException {
        MeshTopology mesh = PlyMeshParser.load(square(PlyMeshParser.BINARY_BIG_ENDIAN, true, true), true);
        assertEquals(STORED_NORMAL_Z, mesh.vertexNormal(0, new Vector3f()).z, EPSILON);
        assertEquals(SQUARE_TRIANGLES, mesh.faceCount());
    }

    private static void assertSquare(byte[] file, float expectedNormalZ) throws IOException {
        MeshTopology mesh = PlyMeshParser.load(file);

        assertEquals(SQUARE_VERTICES, mesh.vertexCount(), "every vertex is read");
        assertEquals(SQUARE_TRIANGLES, mesh.faceCount(), "both triangles are read");
        for (int vertex = 0; vertex < SQUARE_VERTICES; vertex++) {
            Vector3f normal = mesh.vertexNormal(mesh.vertexIdAt(vertex), new Vector3f());
            assertEquals(expectedNormalZ, normal.z, EPSILON, "normal z of vertex " + vertex);
        }
    }

    private static byte[] square(String format, boolean withNormals, boolean coloredTriangles) {
        StringBuilder header = new StringBuilder("ply\nformat " + format + " 1.0\n")
                .append("comment hand-authored square\nelement vertex " + SQUARE_VERTICES
                        + "\nproperty float x\nproperty float y\nproperty float z\n");
        if (withNormals) {
            header.append("property float nx\nproperty float ny\nproperty float nz\n");
        }
        if (coloredTriangles) {
            header.append("property uchar red\n");
        }
        header.append("element face " + (coloredTriangles ? SQUARE_TRIANGLES : 1)
                + "\nproperty list uchar int vertex_indices\nend_header\n");
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.writeBytes(header.toString().getBytes(StandardCharsets.US_ASCII));
        if (format.equals(PlyMeshParser.ASCII)) {
            StringBuilder body = new StringBuilder();
            for (float[] point : SQUARE) {
                body.append(point[0]).append(' ').append(point[1]).append(' ').append(point[2]);
                body.append(withNormals ? " 0 0 " + STORED_NORMAL_Z : "").append(' ').append(SKIPPED_BYTE)
                        .append('\n');
            }
            for (int[] face : SQUARE_FACES) {
                body.append(face.length).append(' ').append(face[0]).append(' ').append(face[1]).append(' ')
                        .append(face[2]).append('\n');
            }
            file.writeBytes(body.toString().getBytes(StandardCharsets.US_ASCII));
            return file.toByteArray();
        }
        ByteOrder order = format.equals(PlyMeshParser.BINARY_LITTLE_ENDIAN) ? ByteOrder.LITTLE_ENDIAN
                : ByteOrder.BIG_ENDIAN;
        ByteBuffer body = ByteBuffer.allocate(SQUARE_VERTICES * (FLOATS_WITH_NORMALS * Float.BYTES + 1)
                + SQUARE_TRIANGLES * (1 + SQUARE_FACES[0].length * Integer.BYTES)).order(order);
        for (float[] point : SQUARE) {
            body.putFloat(point[0]).putFloat(point[1]).putFloat(point[2]);
            if (withNormals) {
                body.putFloat(0f).putFloat(0f).putFloat(STORED_NORMAL_Z);
            }
            if (coloredTriangles) {
                body.put((byte) SKIPPED_BYTE);
            }
        }
        if (coloredTriangles) {
            for (int[] face : SQUARE_FACES) {
                body.put((byte) face.length).putInt(face[0]).putInt(face[1]).putInt(face[2]);
            }
        } else {
            body.put((byte) SQUARE_VERTICES).putInt(0).putInt(1).putInt(2).putInt(3);
        }
        file.write(body.array(), 0, body.position());
        return file.toByteArray();
    }
}
