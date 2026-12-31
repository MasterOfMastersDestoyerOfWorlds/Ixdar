package ixdar.geometry.mesh.data.io;

import static ixdar.geometry.mesh.data.io.GltfJson.array;
import static ixdar.geometry.mesh.data.io.GltfJson.floats;
import static ixdar.geometry.mesh.data.io.GltfJson.number;
import static ixdar.geometry.mesh.data.io.GltfJson.object;
import static ixdar.geometry.mesh.data.io.GltfJson.text;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.platform.Platforms;

/**
 * Writes a bundle as binary glTF 2.0, the inverse of {@link GltfMeshParser} including its weld.
 * Sorted JSON keys and a fixed accessor order make the bytes depend on the geometry alone. Labels
 * become {@code _LABEL_<name>} attributes and one material per primitive.
 */
public final class GltfMeshWriter {

    public static final String ASSET_GENERATOR = "ixdar GltfMeshWriter";

    public static final String ASSET_VERSION = "2.0";

    public static final int GLB_CONTAINER_VERSION = 2;

    public static final int GLB_CHUNK_ALIGNMENT_BYTES = 4;

    public static final int TARGET_ARRAY_BUFFER = 34962;

    public static final int TARGET_ELEMENT_ARRAY_BUFFER = 34963;

    public static final int SPARSE_WORDS_PER_MEMBER = 2;

    private GltfMeshWriter() {
    }

    /**
     * Write {@code bundle} as a {@code .glb}, creating the parent directories, and log each material
     * whose GLSL the file does not carry.
     *
     * @param bundle geometry to write
     * @param file destination path
     * @return the flattened export that was written, for the caller's own report
     * @throws IOException if the bundle holds no triangles or the file cannot be written
     */
    public static MeshExport write(GeometryBundle bundle, Path file) throws IOException {
        MeshExport geometry = new MeshExport(bundle);
        geometry.build();
        byte[] bytes = glb(geometry);
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Platforms.files().local().createDirectories(parent);
        }
        Platforms.files().local().write(file, bytes);
        if (geometry.labels != null) {
            geometry.labels.unbakedFunctions.forEach((material, function) -> Platforms.get().log(
                    "[export] " + file.getFileName() + ": material '" + material + "' is missing what " + function
                            + " draws; the file holds its set_material numbers and noise maps instead"));
        }
        return geometry;
    }

    /**
     * Serialize a flattened export as a GLB container: header, JSON chunk, binary chunk.
     *
     * @param geometry a built {@link MeshExport}
     * @return the file's bytes
     * @throws IOException if the export holds no triangles or a position is not finite
     */
    public static byte[] glb(MeshExport geometry) throws IOException {
        if (geometry.triangleCount() == 0) {
            throw new IOException("glTF export needs at least one triangle");
        }
        int vertexCount = geometry.vertexCount();
        int vectorFloats = vertexCount * MeshExport.FLOATS_PER_VERTEX;
        boolean hasUv = geometry.vertexUv != null;
        LabelExport labels = geometry.labels;
        int labelCount = labels == null ? 0 : labels.names.length;
        int[][] primitiveIndices = labels == null ? new int[][] { geometry.triangleIndices }
                : labels.primitiveIndices;
        int labelWords = 0;
        for (int label = 0; label < labelCount; label++) {
            labelWords += labels.sparseVertices[label] == null ? vertexCount
                    : SPARSE_WORDS_PER_MEMBER * labels.sparseVertices[label].length;
        }
        List<String> materials = labels == null ? List.of() : labels.materialsJson();
        int imageBytes = labels == null ? 0 : labels.imageBytes();
        int binaryWords = 2 * vectorFloats + labelWords + geometry.triangleIndices.length
                + (hasUv ? vertexCount * MeshExport.UV_COMPONENTS : 0)
                + (geometry.weldKey == null ? 0 : vertexCount)
                + imageBytes / GltfMeshParser.BYTES_PER_WORD;
        ByteBuffer buffer = ByteBuffer.allocate(binaryWords * GltfMeshParser.BYTES_PER_WORD)
                .order(ByteOrder.LITTLE_ENDIAN);
        FloatBuffer floats = buffer.asFloatBuffer();
        floats.put(geometry.positions.array(), 0, vectorFloats);
        floats.put(geometry.normals.array(), 0, vectorFloats);
        for (int vertex = 0; vertex < vertexCount && hasUv; vertex++) {
            int offset = vertex * MeshExport.UV_COMPONENTS;
            floats.put(geometry.vertexUv[offset]);
            floats.put((float) (1.0 - geometry.vertexUv[offset + 1]));
        }
        if (geometry.weldKey != null) {
            floats.put(geometry.weldKey, 0, vertexCount);
        }
        buffer.position(floats.position() * GltfMeshParser.BYTES_PER_WORD);
        for (int label = 0; label < labelCount; label++) {
            int[] members = labels.sparseVertices[label];
            for (int vertex = 0; vertex < vertexCount && members == null; vertex++) {
                buffer.putFloat(labels.memberOfVertex[label][vertex] ? 1f : 0f);
            }
            for (int member = 0; members != null && member < members.length; member++) {
                buffer.putInt(members[member]);
            }
            for (int member = 0; members != null && member < members.length; member++) {
                buffer.putFloat(1f);
            }
        }
        for (int[] indices : primitiveIndices) {
            for (int index : indices) {
                buffer.putInt(index);
            }
        }
        if (labels != null) {
            labels.putImages(buffer);
        }
        byte[] binary = buffer.array();

        GltfLayout layout = new GltfLayout();
        List<String> attributes = new ArrayList<>();
        int vectorBytes = vectorFloats * GltfMeshParser.BYTES_PER_WORD;
        int scalarBytes = vertexCount * GltfMeshParser.BYTES_PER_WORD;
        attributes.add(GltfMeshParser.POSITION);
        attributes.add(number(layout.addAccessor(vertexCount, GltfMeshParser.COMPONENT_FLOAT,
                GltfLayout.TYPE_VEC3, vectorBytes, TARGET_ARRAY_BUFFER, GltfLayout.DENSE,
                "max", bound(geometry, true), "min", bound(geometry, false))));
        attributes.add(GltfMeshParser.NORMAL);
        attributes.add(number(layout.addAccessor(vertexCount, GltfMeshParser.COMPONENT_FLOAT,
                GltfLayout.TYPE_VEC3, vectorBytes, TARGET_ARRAY_BUFFER, GltfLayout.DENSE)));
        if (hasUv) {
            attributes.add(GltfMeshParser.TEXCOORD);
            attributes.add(number(layout.addAccessor(vertexCount, GltfMeshParser.COMPONENT_FLOAT,
                    GltfLayout.TYPE_VEC2, 2 * scalarBytes, TARGET_ARRAY_BUFFER, GltfLayout.DENSE)));
        }
        if (geometry.weldKey != null) {
            attributes.add(GltfMeshParser.WELD_KEY);
            attributes.add(number(layout.addAccessor(vertexCount, GltfMeshParser.COMPONENT_FLOAT,
                    GltfLayout.TYPE_SCALAR, scalarBytes, TARGET_ARRAY_BUFFER, GltfLayout.DENSE)));
        }
        for (int label = 0; label < labelCount; label++) {
            int[] members = labels.sparseVertices[label];
            attributes.add(LabelExport.ATTRIBUTE_PREFIX + labels.names[label]);
            attributes.add(number(members == null
                    ? layout.addAccessor(vertexCount, GltfMeshParser.COMPONENT_FLOAT,
                            GltfLayout.TYPE_SCALAR, scalarBytes, TARGET_ARRAY_BUFFER,
                            GltfLayout.DENSE)
                    : layout.addAccessor(vertexCount, GltfMeshParser.COMPONENT_FLOAT,
                            GltfLayout.TYPE_SCALAR, SPARSE_WORDS_PER_MEMBER * members.length
                                    * GltfMeshParser.BYTES_PER_WORD, GltfLayout.NO_TARGET,
                            members.length)));
        }
        List<String> primitives = new ArrayList<>();
        String attributeObject = object(attributes.toArray(new String[0]));
        for (int slot = 0; slot < primitiveIndices.length; slot++) {
            int indexAccessor = layout.addAccessor(primitiveIndices[slot].length,
                    GltfMeshParser.COMPONENT_UNSIGNED_INT, GltfLayout.TYPE_SCALAR,
                    primitiveIndices[slot].length * GltfMeshParser.BYTES_PER_WORD,
                    TARGET_ELEMENT_ARRAY_BUFFER, GltfLayout.DENSE);
            List<String> members = new ArrayList<>(List.of(
                    GltfMeshParser.ATTRIBUTES, attributeObject,
                    GltfMeshParser.INDICES, number(indexAccessor),
                    "mode", number(GltfMeshParser.MODE_TRIANGLES)));
            if (labels != null) {
                members.addAll(List.of("material", number(slot)));
            }
            primitives.add(object(members.toArray(new String[0])));
        }
        List<String> meshMembers = new ArrayList<>(List.of(
                GltfMeshParser.PRIMITIVES, array(primitives)));
        if (labels != null) {
            meshMembers.addAll(List.of("extras", labels.extrasJson()));
        }
        List<String> imageMembers = labels == null ? List.of() : labels.imageMembers(layout);
        List<String> documentMembers = new ArrayList<>(List.of(
                "accessors", array(layout.accessors),
                "asset", object("generator", text(ASSET_GENERATOR), "version", text(ASSET_VERSION)),
                GltfMeshParser.BUFFER_VIEW + "s", array(layout.views),
                "buffers", array(List.of(object(GltfLayout.BYTE_LENGTH, number(binary.length)))),
                "materials", array(materials),
                "meshes", array(List.of(object(meshMembers.toArray(new String[0])))),
                GltfMeshParser.NODES, array(List.of(object(GltfMeshParser.MESH, number(0)))),
                "scene", number(0),
                "scenes", array(List.of(object(GltfMeshParser.NODES, array(List.of(number(0))))))));
        documentMembers.addAll(imageMembers);
        String document = object(documentMembers.toArray(new String[0]));
        byte[] json = document.getBytes(StandardCharsets.UTF_8);

        int jsonPadding = (GLB_CHUNK_ALIGNMENT_BYTES - json.length % GLB_CHUNK_ALIGNMENT_BYTES)
                % GLB_CHUNK_ALIGNMENT_BYTES;
        int total = GltfMeshParser.GLB_HEADER_BYTES + 2 * GltfMeshParser.GLB_CHUNK_HEADER_BYTES
                + json.length + jsonPadding + binary.length;
        ByteBuffer container = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        container.putInt(GltfMeshParser.GLB_MAGIC);
        container.putInt(GLB_CONTAINER_VERSION);
        container.putInt(total);
        container.putInt(json.length + jsonPadding);
        container.putInt(GltfMeshParser.GLB_CHUNK_JSON);
        container.put(json);
        for (int pad = 0; pad < jsonPadding; pad++) {
            container.put((byte) ' ');
        }
        container.putInt(binary.length);
        container.putInt(GltfMeshParser.GLB_CHUNK_BIN);
        container.put(binary);
        return container.array();
    }

    /**
     * The per-component extreme of the exported positions, which the POSITION accessor must carry.
     *
     * @param geometry a built {@link MeshExport}
     * @param maximum {@code true} for the maximum, {@code false} for the minimum
     * @return the bound as a JSON array
     * @throws IOException if a position is not finite
     */
    private static String bound(MeshExport geometry, boolean maximum) throws IOException {
        float[] components = new float[MeshExport.FLOATS_PER_VERTEX];
        for (int axis = 0; axis < MeshExport.FLOATS_PER_VERTEX; axis++) {
            float extreme = geometry.positions.get(0, axis);
            for (int vertex = 0; vertex < geometry.vertexCount(); vertex++) {
                float value = geometry.positions.get(vertex, axis);
                if (!Float.isFinite(value)) {
                    throw new IOException("glTF cannot hold a non-finite position, at vertex "
                            + vertex);
                }
                extreme = maximum ? Math.max(extreme, value) : Math.min(extreme, value);
            }
            components[axis] = extreme;
        }
        return floats(components);
    }
}
