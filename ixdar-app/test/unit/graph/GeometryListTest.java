package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.nodegraph.analysis.GraphValidator;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.syntax.PythonParser;

/** List joins use one graph statement and preserve source order through group calls. */
class GeometryListTest {
    private static final String CUBE = "c = cube(size=1)\n";
    private static final String JOIN = "result = join_geometry(items=[";

    private static GeometryBundle evaluate(String source) throws Exception {
        return (GeometryBundle) NodeGraphRuntime.fromSource(source).executeGraphResult("result", "geometry");
    }

    @Test
    void independentListPortsCheckElementTypesAndPreserveOrder() {
        InputPort weights = InputPort.list("weights", PortType.FLOAT);
        InputPort labels = InputPort.list("labels", PortType.STRING);
        var names = List.of("left", "right");
        var node = new MeshNode() {
            @Override
            public List<InputPort> inputs() {
                return List.of(weights, labels);
            }

            @Override
            public List<OutputPort> outputs() {
                return List.of();
            }

            @Override
            public void evaluate(NodeContext ctx) {
                assertEquals(List.of(2f, 1f), ctx.getInputList(weights, Float.class));
                assertEquals(names, ctx.getInputList(labels, String.class));
            }
        };
        var ctx = new MapNodeContext(node).with(weights, List.of(2f, 1f)).with(labels, names);
        node.evaluate(ctx);
        assertThrows(IllegalArgumentException.class, () -> ctx.with(weights, 1f));
        assertThrows(IllegalArgumentException.class, () -> ctx.with(labels, List.of("bad", 1)));
    }

    @Test
    void bareParameterAndLocalOutputRemainDistinct() throws Exception {
        for (String inputs : List.of("a=piece, b=piece.mesh", "items=[piece, piece.mesh]")) {
            var joined = evaluate("""
                    def pair(piece: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
                        piece = cube()
                        both = join_geometry(%s)
                        return(geometry=both.geometry)
                    end
                    result = pair(piece=cube().mesh)
                    """.formatted(inputs));
            assertEquals(12, joined.mesh().faceCount());
        }
    }

    @Test
    void emptyAndSingleton() throws Exception {
        assertFalse(evaluate(JOIN + "])").hasVertices());
        assertEquals(8, evaluate(CUBE + JOIN + "c.mesh,])").mesh().vertexCount());
    }

    @Test
    void groupParameterAndInlineCallKeepOrder() throws Exception {
        GeometryBundle joined = evaluate("""
                def sandwich(piece: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
                    return(geometry=join_geometry(items=[
                        piece, transform_geometry(geometry=piece, translation=<5,0,0>).geometry,
                        piece,
                    ]).geometry)
                end
                result = sandwich(piece=cube(size=1).mesh)
                """);
        assertEquals(24, joined.mesh().vertexCount());
        float first = joined.mesh().vertexPosition(0).x;
        assertEquals(first + 5, joined.mesh().vertexPosition(8).x);
        assertEquals(first, joined.mesh().vertexPosition(16).x);
    }

    @Test
    void weldAcrossAllParts() throws Exception {
        GeometryBundle strip = evaluate("""
                tile = mesh_grid(u_tiles=1, v_tiles=1, u_total_size=1, v_total_size=1)
                left = transform_geometry(geometry=tile.mesh, translation=<-1,0,0>)
                right = transform_geometry(geometry=tile.mesh, translation=<1,0,0>)
                result = join_geometry(merge_distance=0.001, items=[left.geometry,tile.mesh,right.geometry])
                """);
        assertEquals(8, strip.mesh().vertexCount());
        assertEquals(3, strip.mesh().faceCount());
    }

    @Test
    void orderedMaterialsAndLabels() throws Exception {
        String scene = """
                block = cube(size=1)
                labelled = label_geometry(geometry=block.mesh, labels="masonry")
                stone = set_material(geometry=labelled.geometry, name="limestone")
                metal = set_material(geometry=block.mesh, name="iron")
                result = join_geometry(items=[metal.geometry,stone.geometry,metal.geometry])
                """;
        assertEquals(List.of(), GraphValidator.validate(PythonParser.parse(scene),
                NodeGraphRuntime.REGISTERED_NODES));
        GeometryBundle joined = evaluate(scene);
        boolean[] masonry = MeshLabels.of(joined).vertexMask("masonry", joined.mesh());
        for (int i = 0; i < 24; i++) assertEquals(i >= 8 && i < 16, masonry[i]);
        var materials = MaterialSet.materialsOf(joined);
        var faces = MaterialSet.faceMaterialOf(joined);
        for (int i = 0; i < 18; i++) {
            assertEquals(i >= 6 && i < 12 ? "limestone" : "iron", materials[faces.get(i)].name);
        }
    }

    @Test
    void rejectListsOutsideTheDeclaredPort() {
        assertThrows(RuntimeException.class, () -> PythonParser.parse("result = cube(items=[])"));
        assertThrows(RuntimeException.class, () -> PythonParser.parse("result = join_geometry(a=[])"));
        assertThrows(RuntimeException.class, () -> PythonParser.parse(CUBE + "result = join_geometry(items=c.mesh)"));
        assertThrows(RuntimeException.class, () -> PythonParser.parse(JOIN + "], items=[])"));
        assertThrows(RuntimeException.class, () -> PythonParser.parse(CUBE + JOIN + "], items=c.mesh)"));
    }

    @Test
    void rejectMixedFormsAndWrongTypes() {
        assertThrows(RuntimeException.class, () -> PythonParser.parse(CUBE + JOIN + "], a=c.mesh)"));
        assertThrows(RuntimeException.class, () -> PythonParser.parse(CUBE + "result = join_geometry(b=c.mesh, items=[])"));
        assertThrows(RuntimeException.class, () -> PythonParser.parse(JOIN + "1])"));
        String wrong = "x = float_math(a=1,b=2)\n" + JOIN + "x.result])";
        assertTrue(GraphValidator.validate(PythonParser.parse(wrong), NodeGraphRuntime.REGISTERED_NODES)
                .get(0).contains("items[0]"));
        assertThrows(Exception.class, () -> evaluate(wrong));
    }

    @Test
    void reusableMaterialRespectsLabelsAndSelection() throws Exception {
        GeometryBundle pair = evaluate("""
                def coat(rail: GEOMETRY_BUNDLE, finish: MATERIAL) -> GEOMETRY_BUNDLE:
                    painted = set_material(geometry=rail, material=finish, label="rail")
                    return(geometry=painted.geometry)
                end
                stock = cube()
                rail = label_geometry(geometry=stock.mesh, labels="rail")
                moved = transform_geometry(geometry=rail.geometry, translation=<2,0,0>)
                frame = join_geometry(items=[stock.mesh, moved.geometry])
                stone = set_material(geometry=frame.geometry, name="stone")
                iron = set_material(name="wrought", metallic=0.8, base_color=<0.3,0.4,0.5>)
                mixed = coat(rail=stone.geometry, finish=iron.material)
                result = set_material(geometry=mixed.geometry, material=iron.material, selection=false)
                """);
        var faces = MaterialSet.faceMaterialOf(pair);
        var finishes = MaterialSet.materialsOf(pair);
        assertEquals(2, finishes.length);
        assertEquals(0.8f, finishes[1].metallicFactor);
        assertEquals(0.3f, finishes[1].baseColorFactor[0]);
        for (int face = 0; face < 12; face++) assertEquals(face / 6, faces.get(face));
    }

    @Test
    void materialRejectsMeshInput() {
        assertThrows(IllegalArgumentException.class, () -> evaluate(CUBE
                + "result = set_material(geometry=c.mesh, material=c.mesh)"));
    }

    @Test
    void comprehensionUsesLocalIndicesAndPreservesOrder() throws Exception {
        GeometryBundle row = evaluate("""
                pairs = 2
                result = join_geometry(items=[
                    transform_geometry(geometry=cube(size=1).mesh, translation=<i * 3, 0, 0>).geometry
                    for i in range(2 * pairs)
                ])
                """);
        assertEquals(32, row.mesh().vertexCount());
        assertEquals(9, row.mesh().vertexPosition(24).x - row.mesh().vertexPosition(0).x);
        String none = JOIN + "cube(size=i).mesh for i in range(0)])";
        assertEquals(1, PythonParser.parse(none).size());
        assertFalse(evaluate(none).hasVertices());
    }

    @Test
    void rejectUnboundedAndConflictingLoops() {
        String start = JOIN + "cube(size=i).mesh for i in range(";
        for (String count : List.of("-1", "1.5", "4097", "unknown")) {
            assertThrows(RuntimeException.class, () -> PythonParser.parse(start + count + ")])"));
        }
        assertThrows(RuntimeException.class, () -> PythonParser.parse("i = 7\n" + start + "2)])"));
    }

    @Test
    void largeListUsesOneJoin() throws Exception {
        String source = CUBE + JOIN + "c.mesh,".repeat(1024) + "])";
        assertEquals(2, PythonParser.parse(source).size());
        assertEquals(8192, evaluate(source).mesh().vertexCount());
    }
}
