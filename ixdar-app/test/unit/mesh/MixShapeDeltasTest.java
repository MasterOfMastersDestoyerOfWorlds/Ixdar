package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.ShapeDeltas;
import ixdar.geometry.mesh.data.io.GltfMeshParser;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.nodes.data.LoadMeshNode;
import ixdar.nodegraph.nodes.modifier.ApplyShapeDeltaNode;
import ixdar.nodegraph.nodes.modifier.MixShapeDeltasNode;
import ixdar.nodegraph.nodes.modifier.ShapeDeltaNode;
import ixdar.nodegraph.nodes.primitives.GridMeshNode;

class MixShapeDeltasTest {
    private static final String IDENTITY = "identity,0,2,0,0;identity,4,0,4,0,0.5";
    private static final String EXPRESSION = "open,4,0,1,2;open,7,0,0,-1";
    private static final String SINGLE = "identity=1";
    private static final String BOTH = "identity=0.5;open=-1";
    private static final String FILE = "example.shape";
    private final GeometryBundle rest = GeometryBundle.ofMesh(GridMeshNode.build(2, 2, 1, 1, false));
    private final MapNodeContext context = new MapNodeContext(new MixShapeDeltasNode())
            .with(MixShapeDeltasNode.GEOMETRY, rest);
    private final String header = context.eval().output(MixShapeDeltasNode.TOPOLOGY, String.class) + ";";

    private GeometryBundle blend(String data, String weights) {
        return context.with(MixShapeDeltasNode.TARGETS, header + data)
                .with(MixShapeDeltasNode.WEIGHTS, weights).eval()
                .output(MixShapeDeltasNode.RESULT, GeometryBundle.class);
    }

    @Test
    void blendsAgainstDenseReferenceWithoutAccumulation() {
        String targets = IDENTITY + ";" + EXPRESSION;
        assertSame(rest, blend(targets, ""));
        assertEquals(2, blend(targets, SINGLE).mesh().vertexPosition(4).y);
        var first = blend(targets, BOTH);
        var again = blend(EXPRESSION + ";" + IDENTITY, "open=-1;identity=0.5");
        for (int vertex = 0; vertex < rest.mesh().vertexCount(); vertex++) {
            Vector3f expected = rest.mesh().vertexPosition(vertex);
            if (vertex == 0) {
                expected.x += 1;
            } else if (vertex == 4) {
                expected.z -= 2;
            } else if (vertex == 7) {
                expected.z += 1;
            }
            assertEquals(expected, first.mesh().vertexPosition(vertex));
            assertEquals(expected, again.mesh().vertexPosition(vertex));
        }
        assertEquals(0, rest.mesh().vertexPosition(4).y);
        assertSame(rest, blend(targets, "identity=0;open=0"));
    }

    @Test
    void combinesSampleAndRegionMasksWithStrength() {
        float[] mask = new float[rest.mesh().vertexCount()];
        mask[4] = 0.5f;
        context.with(MixShapeDeltasNode.MASK, new FloatField(mask)).with(MixShapeDeltasNode.STRENGTH, 0.5f);
        var result = blend(IDENTITY, SINGLE);
        assertEquals(0.5f, result.mesh().vertexPosition(4).y);
        assertEquals(0, context.output(MixShapeDeltasNode.OFFSET, Vector3Field.class).getX(0));
        context.with(MixShapeDeltasNode.MASK, new FloatField(new float[1]));
        assertThrows(IllegalArgumentException.class, () -> blend(IDENTITY, SINGLE));
    }

    @Test
    void validatesAllRowsEvenAtZeroWeightAndRejectsUnknownTargets() {
        for (String invalid : new String[] { "a,-1,0,0,0", "a,9,0,0,0", "a,0,NaN,0,0", "a,0,0,0,0,1.2",
                "a,0,1,0", IDENTITY + ";" + IDENTITY, IDENTITY + ";" + EXPRESSION + ";identity,8,1,0,0" }) {
            assertThrows(IllegalArgumentException.class, () -> blend(invalid, ""), invalid);
        }
        for (String invalid : new String[] { "missing=1", "identity=Infinity", SINGLE + ";" + SINGLE }) {
            assertThrows(IllegalArgumentException.class, () -> blend(IDENTITY, invalid), invalid);
        }
        assertEquals(2, blend(IDENTITY, SINGLE).mesh().vertexPosition(4).y);
    }

    @Test
    void checksConnectivityOnCacheHit() {
        blend(IDENTITY, SINGLE);
        var other = new HalfEdgeMesh();
        for (int vertex = 0; vertex < 9; vertex++) {
            other.addVertex(vertex % 3, 0, vertex / 3);
        }
        other.addFace(1, 2, 5, 4);
        other.addFace(0, 1, 4, 3);
        other.addFace(3, 4, 7, 6);
        other.addFace(4, 5, 8, 7);
        context.with(MixShapeDeltasNode.GEOMETRY, GeometryBundle.ofMesh(other));
        assertThrows(IllegalArgumentException.class, () -> blend(IDENTITY, SINGLE));
    }

    @Test
    void readsRelativeFileAndDetectsChangedContents(@TempDir Path directory) throws IOException {
        Path file = directory.resolve(FILE);
        Files.writeString(file, header + IDENTITY);
        context.in(directory).with(MixShapeDeltasNode.PATH, FILE).with(MixShapeDeltasNode.WEIGHTS, SINGLE);
        assertEquals(2, context.eval().output(MixShapeDeltasNode.OFFSET, Vector3Field.class).getX(0));
        Files.writeString(file, header + "identity,0,3,0,0");
        assertEquals(3, context.eval().output(MixShapeDeltasNode.OFFSET, Vector3Field.class).getX(0));
        context.with(MixShapeDeltasNode.PATH, "../bad.shape");
        assertThrows(IllegalArgumentException.class, context::eval);
    }

    @Test
    void derivesReusableKeysAndRetainsRestPositions() {
        var identity = blend(IDENTITY, SINGLE);
        var expression = blend(EXPRESSION, "open=1");
        var first = new MapNodeContext(new ShapeDeltaNode()).with(ShapeDeltaNode.REST, rest)
                .with(ShapeDeltaNode.TARGET, identity).with(ShapeDeltaNode.NAME, "identity").eval();
        var delta = first.output(ShapeDeltaNode.DELTA, ShapeDeltas.class);
        assertEquals(2, delta.indices.get("identity").length);
        var apply = new MapNodeContext(new ApplyShapeDeltaNode());
        apply.setInput(ApplyShapeDeltaNode.GEOMETRY.name, rest);
        apply.setInput(ApplyShapeDeltaNode.DELTA.name, delta);
        for (float weight : new float[] { 0f, 0.5f, 1f, -1f, 0f }) {
            apply.with(ApplyShapeDeltaNode.WEIGHT, weight).eval();
            var posed = apply.output(ApplyShapeDeltaNode.RESULT, GeometryBundle.class);
            if (weight == 0) {
                assertSame(rest, posed);
            }
            for (int i = 0; i < rest.mesh().vertexCount(); i++) {
                var expected = rest.mesh().vertexPosition(i).lerp(identity.mesh().vertexPosition(i), weight);
                assertEquals(expected, posed.mesh().vertexPosition(i));
            }
        }
        var keys = first.output(ShapeDeltaNode.GEOMETRY, GeometryBundle.class);
        assertSame(rest.mesh(), keys.mesh());
        var second = first.with(ShapeDeltaNode.REST, keys).with(ShapeDeltaNode.NAME, "open")
                .with(ShapeDeltaNode.TARGET, expression).eval();
        var both = second.output(ShapeDeltaNode.GEOMETRY, GeometryBundle.class);
        context.with(MixShapeDeltasNode.TARGETS, "").with(MixShapeDeltasNode.GEOMETRY, both)
                .with(MixShapeDeltasNode.WEIGHTS, BOTH).eval();
        assertEquals("identity;open", context.output(MixShapeDeltasNode.NAMES, String.class));
        assertEquals(-2, context.output(MixShapeDeltasNode.OFFSET, Vector3Field.class).getZ(4));
        assertEquals(1, delta.indices.size());
        second.with(ShapeDeltaNode.NAME, "identity");
        assertThrows(IllegalArgumentException.class, second::eval);
        apply.with(ApplyShapeDeltaNode.GEOMETRY, GeometryBundle.ofMesh(GridMeshNode.build(1, 1, 1, 1, false)));
        assertThrows(IllegalArgumentException.class, apply::eval);
    }

    @Test
    void importsDenseAndSparseGlbTargetsBeforeWelding(@TempDir Path folder) throws IOException {
        String json = """
                {"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],
                 "nodes":[{"mesh":0,"translation":[7,0,0],"scale":[2,3,1]}],
                 "meshes":[{"extras":{"targetNames":["lift","slide"]},"primitives":[
                   {"attributes":{"POSITION":0},"targets":[{"POSITION":1},{"POSITION":2}]}]}],
                 "buffers":[{"byteLength":160}],
                 "bufferViews":[{"buffer":0,"byteLength":72},{"buffer":0,"byteOffset":72,"byteLength":72},
                   {"buffer":0,"byteOffset":144,"byteLength":1},{"buffer":0,"byteOffset":148,"byteLength":12}],
                 "accessors":[{"bufferView":0,"count":6,"componentType":5126,"type":"VEC3","min":[0,0,0],"max":[1,1,0]},
                   {"bufferView":1,"count":6,"componentType":5126,"type":"VEC3","min":[0,0,0],"max":[0,1,0]},
                   {"count":6,"componentType":5126,"type":"VEC3","min":[0,0,0],"max":[1,0,0],"sparse":{
                     "count":1,"indices":{"bufferView":2,"componentType":5121},"values":{"bufferView":3}}}]}
                """;
        byte[] bytes = (json + " ".repeat((4 - json.length() % 4) % 4)).getBytes(StandardCharsets.UTF_8);
        ByteBuffer glb = ByteBuffer.allocate(28 + bytes.length + 160).order(ByteOrder.LITTLE_ENDIAN);
        glb.putInt(GltfMeshParser.GLB_MAGIC).putInt(2).putInt(glb.capacity());
        glb.putInt(bytes.length).putInt(GltfMeshParser.GLB_CHUNK_JSON).put(bytes);
        glb.putInt(160).putInt(GltfMeshParser.GLB_CHUNK_BIN);
        int start = glb.position();
        glb.asFloatBuffer().put(new float[] {0,0,0, 1,0,0, 1,1,0, 0,0,0, 1,1,0, 0,1,0});
        glb.putFloat(start + 76, 1f);
        glb.put(start + 144, (byte) 3);
        glb.putFloat(start + 148, 1f);
        Path file = folder.resolve("keys.glb");
        Files.write(file, glb.array());
        var base = new MapNodeContext(new LoadMeshNode()).in(folder).with(LoadMeshNode.PATH, "keys.glb")
                .eval().output(LoadMeshNode.GEOMETRY, GeometryBundle.class);
        assertEquals(5, base.mesh().vertexCount());
        var mix = new MapNodeContext(new MixShapeDeltasNode()).with(MixShapeDeltasNode.GEOMETRY, base)
                .with(MixShapeDeltasNode.WEIGHTS, "lift=0.5;slide=1").eval();
        assertEquals("lift;slide", mix.output(MixShapeDeltasNode.NAMES, String.class));
        var result = mix.output(MixShapeDeltasNode.RESULT, GeometryBundle.class);
        assertEquals(new Vector3f(7, 1.5f, 0), result.mesh().vertexPosition(0));
        assertEquals(new Vector3f(9, 0, 0), result.mesh().vertexPosition(3));
        glb.put(start + 144, (byte) 6);
        Files.write(file, glb.array());
        assertThrows(IOException.class, () -> GltfMeshParser.load(file.toString()));
    }
}
