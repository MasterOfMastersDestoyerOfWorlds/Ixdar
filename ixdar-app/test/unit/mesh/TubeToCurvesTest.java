package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Arrays;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.TubeToCurvesNode;
import ixdar.nodegraph.field.Vector3Value;

/** Analytic cross sections, end orientation and cache invalidation for the tube sampler. */
public final class TubeToCurvesTest {
    private static final int SIDES = 16;
    private static final int STEPS = 12;
    private static final int STRANDS = 32;
    private static final int SAMPLES = 31;
    private final TubeToCurvesNode node = new TubeToCurvesNode();

    private static HalfEdgeMesh cylinder(boolean caps, boolean split) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int[] bottom = new int[SIDES];
        int[] top = new int[SIDES];
        var rows = GeometryFixtures.geometry("raised_tube.dsl", Map.of("tube.segments", SIDES,
                "tube.rings", STEPS,
                "tube.height", (float) STEPS,
                "raised.translation", new Vector3Value(0f, STEPS / 2f, 0f)))
                .mesh().packedPositions(null);
        for (int vertex = 0; vertex < rows.size(); vertex++) {
            mesh.addVertex(rows.at(vertex));
        }
        for (int j = 0; j < SIDES; j++) {
            bottom[j] = SIDES - 1 - j;
            top[j] = STEPS * SIDES + j;
        }
        for (int layer = 0; layer < STEPS; layer++) {
            for (int j = 0; j < SIDES; j++) {
                int a = layer * SIDES + j;
                int b = layer * SIDES + (j + 1) % SIDES;
                if (split) {
                    mesh.addFace(a, b, b + SIDES);
                    mesh.addFace(a, b + SIDES, a + SIDES);
                } else {
                    mesh.addFace(a, b, b + SIDES, a + SIDES);
                }
            }
        }
        if (caps) {
            mesh.addFace(bottom);
            mesh.addFace(top);
        }
        return mesh;
    }

    private CurveGeometry fibers(HalfEdgeMesh mesh, int seed, boolean reversed) {
        GeometryBundle result = new MapNodeContext(node)
                .with(TubeToCurvesNode.GEOMETRY, GeometryBundle.ofMesh(mesh))
                .with(TubeToCurvesNode.COUNT, STRANDS)
                .with(TubeToCurvesNode.SECTIONS, SAMPLES)
                .with(TubeToCurvesNode.SEED, seed)
                .with(TubeToCurvesNode.REVERSE, reversed)
                .eval().output(TubeToCurvesNode.CURVES, GeometryBundle.class);
        return CurveGeometry.of(result);
    }

    @Test
    void staysInsideCylinderAndSpansItsLength() {
        for (boolean caps : new boolean[] { false, true }) {
            CurveGeometry curves = fibers(cylinder(caps, false), 3, false);
            assertEquals(STRANDS, curves.curveCount());
            for (int i = 0; i < STRANDS; i++) {
                assertFalse(curves.closed[i]);
                assertEquals(SAMPLES, curves.pointCount(i));
                float previous = -1;
                for (int j = 0; j < SAMPLES; j++) {
                    Vector3f p = curves.positions.at(curves.firstPoint(i) + j);
                    assertTrue(p.isFinite() && p.x * p.x + p.z * p.z <= 1);
                    assertTrue(p.y > previous);
                    previous = p.y;
                }
                assertEquals(0, curves.positions.at(curves.firstPoint(i)).y, caps ? 1 : 0);
                assertEquals(STEPS, previous, caps ? 1 : 0);
            }
        }
    }

    @Test
    void reversalPreservesEachSampleAndSeedChangesDistribution() {
        HalfEdgeMesh mesh = cylinder(false, false);
        CurveGeometry forward = fibers(mesh, 0, false);
        CurveGeometry reverse = fibers(mesh, 0, true);
        for (int i = 0; i < STRANDS; i++) {
            int start = forward.firstPoint(i);
            for (int j = 0; j < SAMPLES; j++) {
                assertEquals(forward.positions.at(start + j), reverse.positions.at(start + SAMPLES - 1 - j));
            }
        }
        assertFalse(Arrays.equals(forward.positions.array(), fibers(mesh, 1, false).positions.array()));
        assertArrayEquals(forward.positions.array(), fibers(cylinder(false, true), 0, false).positions.array());
    }

    @Test
    void followsInPlaceEditsAndRejectsBadTopology() {
        HalfEdgeMesh mesh = cylinder(false, false);
        CurveGeometry before = fibers(mesh, 3, false);
        for (int i = 0; i < mesh.vertexCount(); i++) {
            Vector3f p = mesh.vertexPosition(i);
            mesh.setVertexPosition(i, p.x + 5, p.y, p.z);
        }
        CurveGeometry moved = fibers(mesh, 3, false);
        assertEquals(5, moved.positions.at(0).x - before.positions.at(0).x, 0.001);
        assertArrayEquals(new TubeToCurvesTest().fibers(mesh, 3, false).positions.array(), moved.positions.array());
        mesh.addVertex(0, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> fibers(mesh, 3, false));
        HalfEdgeMesh collapsed = cylinder(false, true);
        collapsed.setVertexPosition(1, 1, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> fibers(collapsed, 3, false));
    }
}
