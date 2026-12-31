package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Releasing mesh outputs after their last reader: at the top level and inside a group call only
 * the meshes the host reads stay alive, and the geometry a field node names is an ordinary input,
 * released after the field node runs; a field node without one fails.
 */
class ValueReleaseTest {

    private static final String GEOMETRY = "geometry";

    private static final String POSITION = "position";

    private static final String FIRST_JOIN = "w1";

    private static final String SECOND_JOIN = "w2";

    private static final String LAST_JOIN = "w3";

    private static final String OUT = "out";

    private static final String CALL = "c";

    private static final String FIELD = "p";

    private static final String BODY_FIELD = "c/p";

    private static final String BODY_SECOND_JOIN = "c/w2";

    private static final String BODY_FIRST_JOIN = "c/w1";

    private static final String HOST_MESH_ONLY = "only the host's mesh is alive";

    private static final String DOMAIN_RELEASED = "the geometry the field node read is released";

    private static final String GRID = "g = mesh_grid(u_tiles=3, v_tiles=3, u_total_size=1.0, v_total_size=1.0)\n";

    private static final String INDENTED_GRID = "    " + GRID;

    private static final String TOP_LEVEL_CHAIN = GRID
            + "w1 = join_geometry(a=g.mesh, b=g.mesh)\n"
            + "w2 = join_geometry(a=w1.geometry, b=g.mesh)\n"
            + "w3 = join_geometry(a=w2.geometry, b=g.mesh)\n";

    private static final String GROUPED_CHAIN = "def chain() -> GEOMETRY_BUNDLE:\n"
            + INDENTED_GRID
            + "    w1 = join_geometry(a=g.mesh, b=g.mesh)\n"
            + "    w2 = join_geometry(a=w1.geometry, b=g.mesh)\n"
            + "    w3 = join_geometry(a=w2.geometry, b=g.mesh)\n"
            + "end\n"
            + "c = chain()\n"
            + "out = transform_geometry(geometry=c.geometry)\n";

    private static final String DOMAIN_AFTER_JOINS = TOP_LEVEL_CHAIN + "p = input_position(geometry=w3.geometry)\n";

    private static final String DOMAIN_INSIDE_GROUP = "def probe() -> GEOMETRY_BUNDLE:\n"
            + INDENTED_GRID
            + "    w1 = join_geometry(a=g.mesh, b=g.mesh)\n"
            + "    w2 = join_geometry(a=w1.geometry, b=g.mesh)\n"
            + "    p = input_position(geometry=w1.geometry)\n"
            + "    out = transform_geometry(geometry=w2.geometry)\n"
            + "end\n"
            + "c = probe()\n";

    /**
     * A join chain at the top level keeps one mesh, the one the host reads: every partial join and
     * the grid they copied are released after their last reader, and the result is unchanged.
     */
    @Test
    void topLevelChainKeepsOnlyTheMeshTheHostReads() throws Exception {
        NodeGraphRuntime released = releasedRun(TOP_LEVEL_CHAIN, LAST_JOIN, LAST_JOIN, GEOMETRY);
        assertEquals(1, liveMeshes(released).size(), HOST_MESH_ONLY);
        assertTrue(released.node(FIRST_JOIN).isReleased(GEOMETRY), "the first partial join is released");
        assertTrue(released.node(SECOND_JOIN).isReleased(GEOMETRY), "the second partial join is released");
    }

    /**
     * The same chain inside a group call keeps one mesh: the body's partial joins, the group's
     * copy of its result and the grid are released once the statement reading the call has run.
     */
    @Test
    void chainInsideGroupKeepsOnlyTheMeshTheHostReads() throws Exception {
        NodeGraphRuntime released = releasedRun(GROUPED_CHAIN, OUT, OUT, GEOMETRY);
        assertTrue(released.node(CALL).isReleased(GEOMETRY), "the group call's copy is released");
        assertTrue(released.node(BODY_SECOND_JOIN).isReleased(GEOMETRY), "a body join is released");
        assertEquals(1, liveMeshes(released).size(), HOST_MESH_ONLY);
    }

    /**
     * A field node's geometry is an ordinary input: the join it names is read by it and released
     * once it has run, so no mesh is alive at the end.
     */
    @Test
    void aFieldNodesGeometryIsReleasedAfterItRuns() throws Exception {
        NodeGraphRuntime released = releasedRun(DOMAIN_AFTER_JOINS, FIELD, FIELD, POSITION);
        Vector3Field positions = (Vector3Field) released.getNodeOutput(FIELD, POSITION);
        GeometryBundle lastJoin = (GeometryBundle) NodeGraphRuntime.fromSource(TOP_LEVEL_CHAIN)
                .executeGraphResult(LAST_JOIN, GEOMETRY);
        assertTrue(released.node(LAST_JOIN).isReleased(GEOMETRY), DOMAIN_RELEASED);
        assertEquals(lastJoin.mesh().vertexCount(), positions.length(), "the field is over the join it names");
        assertEquals(0, liveMeshes(released).size(), "no mesh is alive once the last reader ran");
    }

    /**
     * Inside a group call, the body statement a field node names is released after the field
     * node and its other readers have run.
     */
    @Test
    void aFieldNodesGeometryInsideAGroupIsReleasedAfterItRuns() throws Exception {
        NodeGraphRuntime released = releasedRun(DOMAIN_INSIDE_GROUP, CALL, BODY_FIELD, POSITION);
        assertTrue(released.node(BODY_FIRST_JOIN).isReleased(GEOMETRY), DOMAIN_RELEASED);
    }

    @Test
    void defaultOutputFindsTheFinalCurveBeforeAnEarlierMesh() throws Exception {
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource(GRID + "ring = circle_curve(radius=1.0)\n");
        Object displayed = graph.executeGraphResult(graph.lastId(), GEOMETRY);
        assertTrue(displayed instanceof GeometryBundle);
        assertEquals(graph.getNodeOutput("ring", "curve"), displayed);
    }

    /** A field node without a geometry fails, naming the missing argument, instead of guessing a mesh. */
    @Test
    void aFieldNodeWithoutGeometryFails() {
        NodeGraphRuntime run = NodeGraphRuntime.fromSource(GRID + "p = input_position()\n");
        String message = RootCause.messageOf(() -> run.executeGraphResult(FIELD, POSITION));
        assertTrue(message.contains("geometry="), message);
    }

    /**
     * Runs a program once keeping everything and once releasing after the last reader with one
     * output kept, and checks the kept output's value is the same.
     *
     * @param source   the program
     * @param lastNode the top-level statement the run reads its result from
     * @param path     the statement whose output the host reads
     * @param port     the output the host reads
     * @return the releasing run
     */
    private static NodeGraphRuntime releasedRun(String source, String lastNode, String path, String port)
            throws Exception {
        NodeGraphRuntime reference = NodeGraphRuntime.fromSource(source);
        reference.executeGraphResult(lastNode, port);
        NodeGraphRuntime released = NodeGraphRuntime.fromSource(source);
        released.releaseAfterLastReader(List.of(path + NodeGraphRuntime.PORT_SEPARATOR + port));
        released.executeGraphResult(lastNode, port);
        List<String> described = new ArrayList<>();
        for (NodeGraphRuntime run : List.of(reference, released)) {
            Object value = run.getNodeOutput(path, port);
            if (value instanceof GeometryBundle bundle) {
                described.add(bundle.mesh().vertexCount() + " vertices, " + bundle.mesh().faceCount() + " faces");
                continue;
            }
            Vector3Field field = (Vector3Field) value;
            double sum = 0;
            for (int element = 0; element < field.length(); element++) {
                sum += field.getX(element) + field.getY(element) + field.getZ(element);
            }
            described.add(field.length() + " vectors summing to " + sum);
        }
        assertEquals(described.get(0), described.get(1), "releasing does not change the kept output");
        return released;
    }

    private static Set<MeshTopology> liveMeshes(NodeGraphRuntime runtime) {
        Set<MeshTopology> meshes = Collections.newSetFromMap(new IdentityHashMap<>());
        for (GraphNodeContext record : runtime.treeRecords()) {
            for (Map<String, Object> bag : List.of(record.getOutputsSnapshot(), record.getInputsSnapshot())) {
                for (Object value : bag.values()) {
                    if (value instanceof GeometryBundle bundle && bundle.mesh() != null) {
                        meshes.add(bundle.mesh());
                    }
                }
            }
        }
        return meshes;
    }
}
