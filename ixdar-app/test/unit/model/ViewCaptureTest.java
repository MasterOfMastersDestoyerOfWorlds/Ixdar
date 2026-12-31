package unit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.GltfJson;
import ixdar.graphics.cameras.Camera3D;
import ixdar.graphics.image.PixelImage;
import ixdar.graphics.image.PngWriter;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.scenes.model.ViewCapture;

/**
 * What a saved view (ctrl+P in a model scene) writes: the view text a PNG carries and reads back,
 * the camera's JSON, the part summary built from a face-id image, and the top-level object each
 * face of a graph's output is part of.
 */
class ViewCaptureTest {

    private static final float TOLERANCE = 1e-5f;

    private static final int CUBE_FACES = 6;

    private static final int CUBE_CORNERS = 8;

    private static final String PLAIN_TEXT = "plain";

    private static final String WALL = "wall";

    private static final String ROOF = "roof";

    private static final String FIRST_CUBE = "a";

    private static final String MOVED = "moved";

    private static final String REALIZED = "real";

    private static final String PLACED = "placed";

    private static final String GEOMETRY_PORT = "geometry";

    private static final String JOINED = """
            a = cube(size=1.0)
            b = cube(size=2.0)
            moved = transform_geometry(geometry=b.mesh, translation=<3.0, 0.0, 0.0>)
            both = join_geometry(a=a.mesh, b=moved.geometry)
            """;

    @Test
    void aPngCarriesItsViewTextAndReadsItBack() throws IOException {
        PixelImage image = new PixelImage(3, 2);
        image.set(1, 1, 0xFF336699);
        String view = "{\"camera\":{\"azimuth\":0.5},\"model\":\"abbé.dsl\"}";
        byte[] png = PngWriter.toBytes(image, Map.of(ViewCapture.VIEW_TEXT_KEY, view,
                ViewCapture.COMMENT_TEXT_KEY, PLAIN_TEXT));
        Map<String, String> text = PngWriter.readText(png);
        assertEquals(view, text.get(ViewCapture.VIEW_TEXT_KEY));
        assertEquals(PLAIN_TEXT, text.get(ViewCapture.COMMENT_TEXT_KEY));
        assertEquals(0, PngWriter.readText(PngWriter.toBytes(image)).size());
    }

    @Test
    void theSidecarIsIndentedInTheOrderGivenAndParsesUnchanged() {
        String first = "summary";
        String second = "statements";
        String compact = GltfJson.inOrder(first, GltfJson.text("50% a, {b}: \"c\""),
                second, GltfJson.array(List.of(GltfJson.inOrder(ViewCapture.STATEMENT, GltfJson.text(WALL)))),
                "target", GltfJson.floats(1f, 2f, 3f));
        String indented = GltfJson.indented(compact);
        assertTrue(indented.indexOf(first) < indented.indexOf(second));
        assertTrue(indented.contains("\"target\": [1.0, 2.0, 3.0]"));
        assertTrue(indented.contains("\n    {\n      \"statement\": \"wall\"\n    }"));
        assertEquals(JsonParser.parseString(compact), JsonParser.parseString(indented));
    }

    @Test
    void theCameraJsonHoldsPoseOrbitAndLens() {
        Camera3D camera = new Camera3D(new Vector3f(0, 0, 3f), -90f, 0f);
        camera.setTarget(new Vector3f(1f, 2f, 3f));
        camera.setOrbit(0.7f, 0.3f, 5f);
        camera.roll = 0.1f;
        JsonObject saved = JsonParser.parseString(ViewCapture.cameraJson(camera, true)).getAsJsonObject();
        assertEquals(0.7f, saved.get(ViewCapture.AZIMUTH).getAsFloat(), TOLERANCE);
        assertEquals(0.3f, saved.get(ViewCapture.ELEVATION).getAsFloat(), TOLERANCE);
        assertEquals(5f, saved.get(ViewCapture.DISTANCE).getAsFloat(), TOLERANCE);
        assertEquals(0.1f, saved.get(ViewCapture.ROLL).getAsFloat(), TOLERANCE);
        assertTrue(saved.get(ViewCapture.ORTHOGRAPHIC).getAsBoolean());
        JsonArray target = saved.getAsJsonArray(ViewCapture.ORBIT_TARGET);
        assertEquals(2f, target.get(1).getAsFloat(), TOLERANCE);
        JsonArray position = saved.getAsJsonArray("position");
        Vector3f eye = new Vector3f(position.get(0).getAsFloat(), position.get(1).getAsFloat(),
                position.get(2).getAsFloat());
        assertEquals(5f, eye.distance(1f, 2f, 3f), TOLERANCE * 10);
    }

    @Test
    void thePartSummaryRanksPartsByPixelsAndPutsUnclaimedPixelsLast() {
        List<String> parts = List.of(GltfJson.object(ViewCapture.STATEMENT, GltfJson.text(WALL)),
                GltfJson.object(ViewCapture.STATEMENT, GltfJson.text(ROOF)),
                GltfJson.object(ViewCapture.STATEMENT, GltfJson.text("unseen")));
        int[] partOfFace = { 0, 0, 1, -1 };
        int[] faceIndexByPixel = { -1, 0, 1, 2, 2, 2, 3, -1, -1, -1 };
        JsonArray summary = JsonParser.parseString(ViewCapture.partSummary(ViewCapture.STATEMENT, parts, partOfFace,
                faceIndexByPixel))
                .getAsJsonArray();
        String[] expectedNames = { ROOF, WALL, ViewCapture.UNATTRIBUTED };
        int[] expectedPixels = { 3, 2, 1 };
        assertEquals(expectedNames.length, summary.size());
        for (int rank = 0; rank < expectedNames.length; rank++) {
            JsonObject part = summary.get(rank).getAsJsonObject();
            assertEquals(expectedNames[rank], part.get(ViewCapture.STATEMENT).getAsString());
            assertEquals(expectedPixels[rank], part.get(ViewCapture.PIXELS).getAsInt());
            assertEquals(expectedPixels[rank] / (float) faceIndexByPixel.length,
                    part.get(ViewCapture.SHARE).getAsFloat(), TOLERANCE);
        }
    }

    /**
     * Each face names its top-level object: joins keep their parts' names, a placed copy is the copy,
     * a pass-through (realize) keeps the name.
     *
     * @throws Exception if a graph fails
     */
    @Test
    void everyFaceNamesTheTopLevelObjectItIsPartOf() throws Exception {
        String instanced = """
                corners = cube(size=4.0)
                brick = cube(size=0.5)
                placed = instance_on_points(points=corners.mesh, instance=brick.mesh)
                real = realize_instances(geometry=placed.instances)
                """;
        String chained = JOINED + """
                c = cube(size=3.0)
                again = join_geometry(a=both.geometry, b=c.mesh)
                shown = transform_geometry(geometry=again.geometry, translation=<0.0, 1.0, 0.0>)
                """;
        String[] sources = { JOINED, instanced, chained };
        String[][] outputs = { { "both", GEOMETRY_PORT }, { REALIZED, "mesh" }, { "shown", GEOMETRY_PORT } };
        List<Map<String, Integer>> expected = List.of(Map.of(FIRST_CUBE, CUBE_FACES, MOVED, CUBE_FACES),
                Map.of(PLACED, CUBE_CORNERS * CUBE_FACES),
                Map.of(FIRST_CUBE, CUBE_FACES, MOVED, CUBE_FACES, "c", CUBE_FACES));
        for (int graph = 0; graph < sources.length; graph++) {
            NodeGraphRuntime run = NodeGraphRuntime.fromSource(sources[graph]);
            GeometryBundle result = (GeometryBundle) run.executeGraphResult(outputs[graph][0], outputs[graph][1]);
            int[] objectOfFace = ViewCapture.objectByActiveFace(result, run.root.declared);
            Map<String, Integer> facesByObject = new HashMap<>();
            for (int object : objectOfFace) {
                facesByObject.merge(object < 0 ? ViewCapture.UNATTRIBUTED
                        : run.root.declared.get(object).nodeAssignmentId(), 1, Integer::sum);
            }
            assertEquals(expected.get(graph), facesByObject);
        }
    }
}
