package ixdar.geometry.mesh.data.io;

import static ixdar.geometry.mesh.data.io.GltfJson.number;
import static ixdar.geometry.mesh.data.io.GltfJson.object;
import static ixdar.geometry.mesh.data.io.GltfJson.text;

import java.util.ArrayList;
import java.util.List;

/**
 * The accessors and buffer views of a glTF document with one binary buffer, laid out back to back
 * in the order they are added. Accessor {@code n} reads buffer view {@code n}, a sparse one the
 * view holding its indices and values, so the two lists stay in step.
 */
public final class GltfLayout {

    public static final int NO_TARGET = 0;

    public static final int DENSE = 0;

    public static final String ACCESSOR_TYPE = "type";

    public static final String BYTE_LENGTH = "byteLength";

    public static final String TYPE_SCALAR = "SCALAR";

    public static final String TYPE_VEC2 = "VEC2";

    public static final String TYPE_VEC3 = "VEC3";

    /** Rendered accessors, in the order they were added. */
    public final List<String> accessors = new ArrayList<>();

    /** Rendered buffer views, parallel to {@link #accessors}. */
    public final List<String> views = new ArrayList<>();

    /** Bytes the views cover so far, which is where the next one starts. */
    public int byteOffset;

    /**
     * Add an accessor over a new buffer view of its own. A sparse accessor is zero except at
     * {@code sparseMembers} elements, which are one; its view holds their element numbers then the
     * ones, eight bytes a member, and it has no dense data.
     *
     * @param count elements the accessor holds
     * @param componentType glTF component type constant
     * @param type {@link #TYPE_SCALAR}, {@link #TYPE_VEC2} or {@link #TYPE_VEC3}
     * @param byteLength bytes the view takes
     * @param target buffer target hint, or {@link #NO_TARGET}
     * @param sparseMembers how many elements a sparse float accessor sets, or {@link #DENSE}
     * @param extraMembers further accessor members as alternating name and rendered value, such as
     *     the bounds of a position accessor
     * @return the accessor's index
     */
    public int addAccessor(int count, int componentType, String type, int byteLength, int target,
            int sparseMembers, String... extraMembers) {
        int index = accessors.size();
        List<String> members = new ArrayList<>(List.of(extraMembers));
        members.addAll(List.of(GltfMeshParser.COMPONENT_TYPE, number(componentType),
                GltfMeshParser.COUNT, number(count), ACCESSOR_TYPE, text(type)));
        if (sparseMembers == DENSE) {
            members.addAll(List.of(GltfMeshParser.BUFFER_VIEW, number(index)));
        } else {
            members.addAll(List.of("sparse", object(
                    GltfMeshParser.COUNT, number(sparseMembers),
                    "indices", object(GltfMeshParser.BUFFER_VIEW, number(index),
                            GltfMeshParser.COMPONENT_TYPE,
                            number(GltfMeshParser.COMPONENT_UNSIGNED_INT)),
                    "values", object(GltfMeshParser.BUFFER_VIEW, number(index),
                            GltfMeshParser.BYTE_OFFSET,
                            number(sparseMembers * GltfMeshParser.BYTES_PER_WORD)))));
        }
        accessors.add(object(members.toArray(new String[0])));
        List<String> view = new ArrayList<>(List.of(GltfMeshParser.BUFFER, number(0),
                BYTE_LENGTH, number(byteLength),
                GltfMeshParser.BYTE_OFFSET, number(byteOffset)));
        if (target != NO_TARGET) {
            view.addAll(List.of("target", number(target)));
        }
        views.add(object(view.toArray(new String[0])));
        byteOffset += byteLength;
        return index;
    }

    /**
     * Add a buffer view no accessor reads, as an embedded image's; add these after every
     * accessor, so accessor {@code n} still reads view {@code n}. The view starts four-byte aligned.
     *
     * @param byteLength bytes the view's content takes, before the padding that aligns the next
     * @return the view's index
     */
    public int addRawView(int byteLength) {
        views.add(object(GltfMeshParser.BUFFER, number(0), BYTE_LENGTH, number(byteLength),
                GltfMeshParser.BYTE_OFFSET, number(byteOffset)));
        byteOffset += paddedLength(byteLength);
        return views.size() - 1;
    }

    /**
     * A length rounded up to whole four-byte words, as glTF aligns buffer views.
     *
     * @param byteLength bytes of content
     * @return the length with its padding
     */
    public static int paddedLength(int byteLength) {
        return (byteLength + GltfMeshParser.BYTES_PER_WORD - 1) / GltfMeshParser.BYTES_PER_WORD
                * GltfMeshParser.BYTES_PER_WORD;
    }
}
