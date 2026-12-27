package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/** Vary each flight dimension and check the repeated treads and paired railing bays. */
class PenroseStairsTest {
    private static final float EPSILON = 0.00002f;
    private static final String LOW = "back1";
    private static final String HIGH = "seam";
    private static final double EYE_X = (1.8680705 + 49 * Math.cos(0.72) * Math.cos(1.04)) / 0.821;
    private static final double EYE_Y = (-4.1191373 + 49 * Math.sin(0.72)) / 1.125;
    private static final double EYE_Z = (1.5 + 49 * Math.cos(0.72) * Math.sin(1.04)) / 0.927;
    private static final String VECTOR = "vector";
    private static final String FOOT = "foot";
    private static final String ROTATION = "rotation";
    private static final String TRANSLATION = "translation";
    private static final String GEOMETRY = "geometry";
    private static final Path CASTLE = Path.of("src/main/resources/dsl/penrose/penrose_castle.dsl");

    @Test
    void highLandingAndBothPoursCloseInProjection() throws Exception {
        for (double scale : new double[] {0.9, 1, 1.1}) {
            String source = """
                    from _path import stairPath, projectedTarget
                    factor = %s
                    center = stairPath(riseScale=factor)
                    inner = stairPath(lane=1, riseScale=factor)
                    outer = stairPath(lane=-1, riseScale=factor)
                    low = vector_math(operation=SUBTRACT, a=center.back1, b=<center.firstRun / 2, 0, 0>)
                    high = vector_math(operation=ADD, a=center.seam, b=<1.3, 0, 0>)
                    forward = projectedTarget(foot=inner.back1, shift=center.depthGap)
                    reverse = projectedTarget(foot=outer.seam, shift=-center.depthGap)
                    """.formatted(scale);
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(source, CASTLE);
            String[][] pairs = {
                {"low", VECTOR, "high", VECTOR},
                {"inner", LOW, "forward", FOOT},
                {"outer", HIGH, "reverse", FOOT}
            };
            for (int i = 0; i < pairs.length; i++) {
                String[] pair = pairs[i];
                Vector3Value a = (Vector3Value) graph.executeGraphResult(pair[0], pair[1]);
                Vector3Value b = (Vector3Value) graph.executeGraphResult(pair[2], pair[3]);
                double height = i == 0 ? 0 : 0.86;
                if (i == 0) assertEquals(3 * scale, b.y() - a.y(), EPSILON);
                double ratio = (b.z() - EYE_Z) / (a.z() - EYE_Z);
                assertEquals(b.x(), EYE_X + ratio * (a.x() - EYE_X), EPSILON);
                assertEquals(b.y() + height, EYE_Y + ratio * (a.y() + height - EYE_Y), EPSILON);
            }
        }
    }

    @Test
    void waterReachesTheNextBroomInEachDirection() throws Exception {
        String[] stations = {LOW, "back2", "back3", "back4", "bell", "east1", "east2", "east3", "east4",
                "nearRight", "front1", "front2", "front3", "front4", "nearLeft", "west1", "west2", "west3",
                "west4", HIGH};
        for (int direction : new int[] {-1, 1}) {
            String lane = direction == 1 ? "upstream" : "downstream";
            String source = "from _brooms import " + lane + "\nrow = " + lane + "()\n";
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(source, CASTLE);
            graph.executeGraphResult(graph.lastId(), GEOMETRY);
            for (int i = 0; i < stations.length; i++) {
                String path = "row/" + stations[i];
                String next = stations[Math.floorMod(i + direction, stations.length)];
                var stream = graph.node(path + "/stream");
                var pour = graph.node(path + "/pour");
                var lip = pour.getInput(TRANSLATION, Vector3Value.class);
                var splash = graph.node("row/" + next + "/splash").getInput(TRANSLATION, Vector3Value.class);
                double length = stream.getInput("scale", Vector3Value.class).x();
                double tilt = stream.getInput(ROTATION, Vector3Value.class).z();
                double yaw = pour.getInput(ROTATION, Vector3Value.class).y();
                double reach = length * Math.cos(tilt);
                double x = lip.x() + reach * Math.cos(yaw);
                double y = lip.y() + length * Math.sin(tilt);
                double z = lip.z() - reach * Math.sin(yaw);
                String message = lane + " " + path + " to " + next;
                if (i + direction < 0 || i + direction == stations.length) {
                    double ratio = (z - EYE_Z) / (splash.z() - EYE_Z);
                    assertEquals(EYE_X + ratio * (splash.x() - EYE_X), x, EPSILON, message);
                    assertEquals(EYE_Y + ratio * (splash.y() - EYE_Y), y, EPSILON, message);
                } else {
                    assertEquals(splash.x(), x, EPSILON, message);
                    assertEquals(splash.y(), y, EPSILON, message);
                    assertEquals(splash.z(), z, EPSILON, message);
                }
            }
        }
    }

    @Test
    void flightDimensions() throws Exception {
        for (String variation : new String[] {"", "rise=0.4", "run=0.6", "width=7"}) {
            float rise = variation.startsWith("rise") ? 0.4f : 0.300618f;
            float run = variation.startsWith("run") ? 0.6f : 0.476f;
            float width = variation.startsWith("width") ? 7 : 5.77f;
            String source = "from _stairs import descent\nflight = descent(" + variation + ")\n";
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(source, CASTLE);
            GeometryBundle result = (GeometryBundle) graph.executeGraphResult(graph.lastId(), GEOMETRY);
            var mesh = result.mesh();
            var materials = MaterialSet.materialsOf(result);
            var faces = MaterialSet.faceMaterialOf(result);
            String[] rail = {"wall", "ink", "slate", "sand"};
            for (int side = 0; side < 8; side++) {
                for (int face = 0; face < 48; face++) {
                    int id = 12 * 12 + side * 60 + face;
                    assertEquals(rail[face / 12], materials[faces.get(id)].name, "rail face " + id);
                }
            }
            int ends = 12 * 16;
            int baySize = (mesh.vertexCount() - ends) / 4;
            for (int step = 0; step < 12; step++) {
                var block = mesh.vertexPosition(step * 16);
                var slab = mesh.vertexPosition(step * 16 + 8);
                assertEquals(step * run, block.x, EPSILON);
                assertEquals(-width / 2, block.z, EPSILON);
                assertEquals(-step * rise - 0.11075f, slab.y, EPSILON);
            }
            for (int bay = 0; bay < 4; bay++) {
                var left = mesh.vertexPosition(ends + bay * baySize);
                var right = mesh.vertexPosition(ends + bay * baySize + baySize / 2);
                assertEquals(width - 0.13f, right.z - left.z, EPSILON);
                assertEquals(3 * bay * run, left.x - mesh.vertexPosition(ends).x, EPSILON);
                assertEquals(-3 * bay * rise, left.y - mesh.vertexPosition(ends).y, EPSILON);
            }
        }
    }
}
