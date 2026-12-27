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
import ixdar.nodegraph.nodes.data.TagGeometryNode;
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
    void orderedMaterialsAndTags() throws Exception {
        String scene = """
                block = cube(size=1)
                tagged = tag_geometry(geometry=block.mesh, tags="masonry")
                stone = set_material(geometry=tagged.geometry, name="limestone")
                metal = set_material(geometry=block.mesh, name="iron")
                result = join_geometry(items=[metal.geometry,stone.geometry,metal.geometry])
                """;
        assertEquals(List.of(), GraphValidator.validate(PythonParser.parse(scene),
                NodeGraphRuntime.REGISTERED_NODES));
        GeometryBundle joined = evaluate(scene);
        boolean[] masonry = TagGeometryNode.getTags(joined).get("masonry");
        for (int i = 0; i < 24; i++) assertEquals(i >= 8 && i < 16, masonry[i]);
        var materials = MaterialSet.materialsOf(joined);
        var faces = MaterialSet.faceMaterialOf(joined);
        for (int i = 0; i < 18; i++) {
            assertEquals(i >= 6 && i < 12 ? "limestone" : "iron", materials[faces.get(i)].name);
        }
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
    void largeListUsesOneJoin() throws Exception {
        String source = CUBE + JOIN + "c.mesh,".repeat(1024) + "])";
        assertEquals(2, PythonParser.parse(source).size());
        assertEquals(8192, evaluate(source).mesh().vertexCount());
    }
}
