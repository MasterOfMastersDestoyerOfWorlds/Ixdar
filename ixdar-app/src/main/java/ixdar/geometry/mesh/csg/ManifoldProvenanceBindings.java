package ixdar.geometry.mesh.csg;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

import com.cadoodlecad.manifold.ManifoldBindings;

/**
 * FFM downcalls into {@code libmanifoldc} that the vendored {@link ManifoldBindings} leave out:
 * building a solid with extra vertex property channels, stamping it as an original, and reading a
 * {@code MeshGL64} with its run and face tables. Symbols resolve through the loader lookup, so the
 * vendored binding must load the natives first.
 */
public final class ManifoldProvenanceBindings {

    public static final long EIGHT_BYTES = 8;

    public static final long FOUR_BYTES = 4;

    /** Bytes one {@code ManifoldManifold} occupies, for arena-owned solids. */
    public final long solidSize;

    /** Bytes one {@code ManifoldMeshGL64} occupies, for arena-owned exports. */
    public final long meshSize;

    /** {@code manifold_meshgl64}: build a mesh from a vertex property table and a corner table. */
    public final MethodHandle buildMesh;

    /** {@code manifold_meshgl64_merge}: fill a mesh's merge vectors so duplicate vertices weld. */
    public final MethodHandle mergeMesh;

    /** {@code manifold_of_meshgl64}: turn a mesh into a solid the kernel can operate on. */
    public final MethodHandle solidOfMesh;

    /** {@code manifold_meshgl64_num_prop}: property channels per vertex, position included. */
    public final MethodHandle numProp;

    /** {@code manifold_as_original}: copy a solid, stamping the copy with a fresh original id. */
    public final MethodHandle asOriginal;

    /** {@code manifold_original_id}: the id a solid was stamped with, or {@code -1}. */
    public final MethodHandle originalId;

    /** {@code manifold_destruct_manifold}: run a solid's destructor without freeing its storage. */
    public final MethodHandle destructSolid;

    /** {@code manifold_get_meshgl64}: read a solid back as a mesh with its tables. */
    public final MethodHandle getMesh;

    /** {@code manifold_destruct_meshgl64}: run a mesh's destructor. */
    public final MethodHandle destructMesh;

    /** {@code manifold_meshgl64_vert_properties_length}: entries in the vertex table. */
    public final MethodHandle vertexPropertiesLength;

    /** {@code manifold_meshgl64_tri_length}: entries in the corner table. */
    public final MethodHandle triangleLength;

    /** {@code manifold_meshgl64_run_index_length}: entries in the run-offset table. */
    public final MethodHandle runIndexLength;

    /** {@code manifold_meshgl64_run_original_id_length}: entries in the run-origin table. */
    public final MethodHandle runOriginalIdLength;

    /** {@code manifold_meshgl64_face_id_length}: entries in the face table. */
    public final MethodHandle faceIdLength;

    /** {@code manifold_meshgl64_vert_properties}: copy the vertex table out. */
    public final MethodHandle vertexProperties;

    /** {@code manifold_meshgl64_tri_verts}: copy the corner table out. */
    public final MethodHandle triangleCorners;

    /** {@code manifold_meshgl64_run_index}: copy the run-offset table out. */
    public final MethodHandle runIndex;

    /** {@code manifold_meshgl64_run_original_id}: copy the run-origin table out. */
    public final MethodHandle runOriginalId;

    /** {@code manifold_meshgl64_face_id}: copy the face table out. */
    public final MethodHandle faceId;

    /** {@code manifold_meshgl64_merge_length}: entries in each of the two merge vectors. */
    public final MethodHandle mergeLength;

    /** {@code manifold_meshgl64_merge_from_vert}: copy the split-off vertices out. */
    public final MethodHandle mergeFromVertex;

    /** {@code manifold_meshgl64_merge_to_vert}: copy the vertices they weld onto out. */
    public final MethodHandle mergeToVertex;

    /** Bytes one {@code ManifoldManifoldVec} occupies, for arena-owned solid lists. */
    public final long listSize;

    /** {@code manifold_manifold_vec}: a list of the given number of empty solids. */
    public final MethodHandle newList;

    /** {@code manifold_manifold_vec_set}: copy a solid into a list slot. */
    public final MethodHandle setInList;

    /** {@code manifold_destruct_manifold_vec}: run a list's destructor without freeing its storage. */
    public final MethodHandle destructList;

    /** {@code manifold_batch_boolean}: one boolean over a whole list of solids. */
    public final MethodHandle batchBoolean;

    /**
     * Resolve the symbols against the natives the vendored binding loaded.
     *
     * @param loaded the vendored binding, already constructed so the natives are in this loader
     * @throws Throwable if a symbol is missing or a size query fails
     */
    public ManifoldProvenanceBindings(ManifoldBindings loaded) throws Throwable {
        solidSize = loaded.manifoldSize();
        meshSize = loaded.meshGL64Size();
        Linker linker = Linker.nativeLinker();
        SymbolLookup lookup = SymbolLookup.loaderLookup();
        FunctionDescriptor pointerOfTwo = FunctionDescriptor.of(ValueLayout.ADDRESS,
                ValueLayout.ADDRESS, ValueLayout.ADDRESS);
        FunctionDescriptor longOfOne = FunctionDescriptor.of(ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS);
        FunctionDescriptor voidOfOne = FunctionDescriptor.ofVoid(ValueLayout.ADDRESS);
        buildMesh = bind(linker, lookup, "manifold_meshgl64", FunctionDescriptor.of(
                ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS,
                ValueLayout.JAVA_LONG));
        mergeMesh = bind(linker, lookup, "manifold_meshgl64_merge", pointerOfTwo);
        solidOfMesh = bind(linker, lookup, "manifold_of_meshgl64", pointerOfTwo);
        numProp = bind(linker, lookup, "manifold_meshgl64_num_prop", longOfOne);
        asOriginal = bind(linker, lookup, "manifold_as_original", pointerOfTwo);
        originalId = bind(linker, lookup, "manifold_original_id",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
        destructSolid = bind(linker, lookup, "manifold_destruct_manifold", voidOfOne);
        getMesh = bind(linker, lookup, "manifold_get_meshgl64", pointerOfTwo);
        destructMesh = bind(linker, lookup, "manifold_destruct_meshgl64", voidOfOne);
        vertexPropertiesLength = bind(linker, lookup, "manifold_meshgl64_vert_properties_length",
                longOfOne);
        triangleLength = bind(linker, lookup, "manifold_meshgl64_tri_length", longOfOne);
        runIndexLength = bind(linker, lookup, "manifold_meshgl64_run_index_length", longOfOne);
        runOriginalIdLength = bind(linker, lookup, "manifold_meshgl64_run_original_id_length",
                longOfOne);
        faceIdLength = bind(linker, lookup, "manifold_meshgl64_face_id_length", longOfOne);
        vertexProperties = bind(linker, lookup, "manifold_meshgl64_vert_properties", pointerOfTwo);
        triangleCorners = bind(linker, lookup, "manifold_meshgl64_tri_verts", pointerOfTwo);
        runIndex = bind(linker, lookup, "manifold_meshgl64_run_index", pointerOfTwo);
        runOriginalId = bind(linker, lookup, "manifold_meshgl64_run_original_id", pointerOfTwo);
        faceId = bind(linker, lookup, "manifold_meshgl64_face_id", pointerOfTwo);
        mergeLength = bind(linker, lookup, "manifold_meshgl64_merge_length", longOfOne);
        mergeFromVertex = bind(linker, lookup, "manifold_meshgl64_merge_from_vert", pointerOfTwo);
        mergeToVertex = bind(linker, lookup, "manifold_meshgl64_merge_to_vert", pointerOfTwo);
        listSize = loaded.vecSize();
        newList = bind(linker, lookup, "manifold_manifold_vec", FunctionDescriptor.of(ValueLayout.ADDRESS,
                ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
        setInList = bind(linker, lookup, "manifold_manifold_vec_set", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS,
                ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));
        destructList = bind(linker, lookup, "manifold_destruct_manifold_vec", voidOfOne);
        batchBoolean = bind(linker, lookup, "manifold_batch_boolean", FunctionDescriptor.of(ValueLayout.ADDRESS,
                ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
    }

    /**
     * The union of several solids in one batch boolean, the solids left unchanged.
     *
     * @param solids the solids
     * @param arena  arena owning the result; release it with {@link #destructSolid(MemorySegment)}
     * @return the union
     * @throws Throwable if a native call fails
     */
    public MemorySegment union(MemorySegment[] solids, Arena arena) throws Throwable {
        MemorySegment list = (MemorySegment) newList.invoke(arena.allocate(listSize), (long) solids.length);
        try {
            for (int slot = 0; slot < solids.length; slot++) {
                setInList.invoke(list, (long) slot, solids[slot]);
            }
            return (MemorySegment) batchBoolean.invoke(arena.allocate(solidSize), list, ManifoldBindings.OPTYPE_UNION);
        } finally {
            destructList.invoke(list);
        }
    }

    /**
     * Resolve one C symbol into a downcall handle.
     *
     * @param linker the native linker
     * @param lookup symbol lookup over the loaded natives
     * @param symbol C function name
     * @param descriptor the function's signature
     * @return the downcall handle
     */
    private static MethodHandle bind(Linker linker, SymbolLookup lookup, String symbol,
            FunctionDescriptor descriptor) {
        MemorySegment address = lookup.find(symbol).orElseThrow(
                () -> new IllegalStateException("libmanifoldc lacks " + symbol));
        return linker.downcallHandle(address, descriptor);
    }

    /**
     * Build a solid whose vertex channels past the position the kernel interpolates at every vertex
     * a boolean creates. Merge vectors are filled in first, so two vertices sharing a position but
     * differing in a later channel weld instead of reading as a crack.
     *
     * @param vertexProperties interleaved property table, {@code propertiesPerVertex} per vertex
     * @param triangleCorners triangle corners as vertex indices, three per triangle
     * @param propertiesPerVertex channels per vertex, the first three being the position
     * @param arena arena that owns the solid; release it with {@link #destructSolid(MemorySegment)}
     * @return the solid
     * @throws Throwable if a native call fails
     */
    public MemorySegment importProperties(double[] vertexProperties, long[] triangleCorners,
            int propertiesPerVertex, Arena arena) throws Throwable {
        MemorySegment properties = arena.allocate((long) vertexProperties.length * EIGHT_BYTES);
        MemorySegment.copy(vertexProperties, 0, properties, ValueLayout.JAVA_DOUBLE, 0,
                vertexProperties.length);
        MemorySegment corners = arena.allocate((long) triangleCorners.length * EIGHT_BYTES);
        MemorySegment.copy(triangleCorners, 0, corners, ValueLayout.JAVA_LONG, 0,
                triangleCorners.length);
        MemorySegment mesh = (MemorySegment) buildMesh.invoke(arena.allocate(meshSize), properties,
                (long) (vertexProperties.length / propertiesPerVertex), (long) propertiesPerVertex,
                corners, (long) (triangleCorners.length / ManifoldMeshExport.THREE));
        try {
            MemorySegment merged = (MemorySegment) mergeMesh.invoke(arena.allocate(meshSize), mesh);
            try {
                return (MemorySegment) solidOfMesh.invoke(arena.allocate(solidSize), merged);
            } finally {
                destructMesh.invoke(merged);
            }
        } finally {
            destructMesh.invoke(mesh);
        }
    }

    /**
     * Copy a solid, stamping the copy with a fresh original id so the boolean's run table can name
     * it, and initialising the face ids the kernel carries through the boolean.
     *
     * @param solid the solid to stamp
     * @param arena arena that owns the copy; release it with {@link #destructSolid(MemorySegment)}
     * @return the stamped copy
     * @throws Throwable if the native call fails
     */
    public MemorySegment asOriginal(MemorySegment solid, Arena arena) throws Throwable {
        return (MemorySegment) asOriginal.invoke(arena.allocate(solidSize), solid);
    }

    /**
     * The original id a solid was stamped with by {@link #asOriginal}.
     *
     * @param solid a stamped solid
     * @return its original id, or {@code -1} when the solid is not an original
     * @throws Throwable if the native call fails
     */
    public int originalId(MemorySegment solid) throws Throwable {
        return (int) originalId.invoke(solid);
    }

    /**
     * Run the destructor of an arena-owned solid, before its arena closes.
     *
     * @param solid solid created by {@link #asOriginal}
     * @throws Throwable if the native call fails
     */
    public void destructSolid(MemorySegment solid) throws Throwable {
        destructSolid.invoke(solid);
    }

    /**
     * Read a solid back as a {@code MeshGL64} with its run and face tables.
     *
     * @param solid the solid to read
     * @return the geometry and tables, copied into Java arrays
     * @throws Throwable if a native call fails
     */
    public ManifoldMeshExport export(MemorySegment solid) throws Throwable {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment mesh = (MemorySegment) getMesh.invoke(arena.allocate(meshSize), solid);
            try {
                double[] properties = readDoubles(arena, mesh, vertexPropertiesLength,
                        vertexProperties);
                int channels = (int) (long) numProp.invoke(mesh);
                long[] corners = readLongs(arena, mesh, triangleLength, triangleCorners);
                long[] runs = readLongs(arena, mesh, runIndexLength, runIndex);
                int[] originals = readInts(arena, mesh, runOriginalIdLength, runOriginalId);
                long[] faces = readLongs(arena, mesh, faceIdLength, faceId);
                long[] mergeFrom = readLongs(arena, mesh, mergeLength, mergeFromVertex);
                long[] mergeTo = readLongs(arena, mesh, mergeLength, mergeToVertex);
                return new ManifoldMeshExport(properties, channels, corners, runs, originals,
                        faces, mergeFrom, mergeTo);
            } finally {
                destructMesh.invoke(mesh);
            }
        }
    }

    /**
     * Copy one {@code double} table out of a mesh.
     *
     * @param arena arena for the native scratch buffer
     * @param mesh the mesh being read
     * @param lengthQuery handle returning the table's entry count
     * @param tableCopy handle copying the table into a caller buffer
     * @return the table as a Java array
     * @throws Throwable if a native call fails
     */
    private static double[] readDoubles(Arena arena, MemorySegment mesh, MethodHandle lengthQuery,
            MethodHandle tableCopy) throws Throwable {
        long length = (long) lengthQuery.invoke(mesh);
        double[] values = new double[(int) length];
        if (length == 0) {
            return values;
        }
        MemorySegment buffer = arena.allocate(length * EIGHT_BYTES);
        tableCopy.invoke(buffer, mesh);
        MemorySegment.copy(buffer, ValueLayout.JAVA_DOUBLE, 0, values, 0, (int) length);
        return values;
    }

    /**
     * Copy one {@code uint64_t} table out of a mesh.
     *
     * @param arena arena for the native scratch buffer
     * @param mesh the mesh being read
     * @param lengthQuery handle returning the table's entry count
     * @param tableCopy handle copying the table into a caller buffer
     * @return the table as a Java array
     * @throws Throwable if a native call fails
     */
    private static long[] readLongs(Arena arena, MemorySegment mesh, MethodHandle lengthQuery,
            MethodHandle tableCopy) throws Throwable {
        long length = (long) lengthQuery.invoke(mesh);
        long[] values = new long[(int) length];
        if (length == 0) {
            return values;
        }
        MemorySegment buffer = arena.allocate(length * EIGHT_BYTES);
        tableCopy.invoke(buffer, mesh);
        MemorySegment.copy(buffer, ValueLayout.JAVA_LONG, 0, values, 0, (int) length);
        return values;
    }

    /**
     * Copy one {@code uint32_t} table out of a mesh.
     *
     * @param arena arena for the native scratch buffer
     * @param mesh the mesh being read
     * @param lengthQuery handle returning the table's entry count
     * @param tableCopy handle copying the table into a caller buffer
     * @return the table as a Java array
     * @throws Throwable if a native call fails
     */
    private static int[] readInts(Arena arena, MemorySegment mesh, MethodHandle lengthQuery,
            MethodHandle tableCopy) throws Throwable {
        long length = (long) lengthQuery.invoke(mesh);
        int[] values = new int[(int) length];
        if (length == 0) {
            return values;
        }
        MemorySegment buffer = arena.allocate(length * FOUR_BYTES);
        tableCopy.invoke(buffer, mesh);
        MemorySegment.copy(buffer, ValueLayout.JAVA_INT, 0, values, 0, (int) length);
        return values;
    }
}
