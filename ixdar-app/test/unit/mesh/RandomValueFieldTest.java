package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.IntField;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.nodes.math.RandomValueNode;

/**
 * {@code random_value} with a POINT or FACE domain: a field with one value per element, a pure
 * function of the seed and the index, and the unchanged single value without a domain.
 */
class RandomValueFieldTest {

    private static final int POINTS = 200;

    private static final float EPSILON = 1e-6f;

    private static MapNodeContext pointRandom(String mode, int seed, int points) {
        PackedPoints line = new PackedPoints(points);
        for (int point = 0; point < points; point++) {
            line.set(point, point, 0f, 0f);
        }
        return new MapNodeContext(new RandomValueNode())
                .with(RandomValueNode.MODE, mode)
                .with(RandomValueNode.SEED, seed)
                .with(RandomValueNode.MIN, 0f)
                .with(RandomValueNode.MAX, RandomValueNode.FLOAT.equals(mode) ? 1f : 3f)
                .with(RandomValueNode.DOMAIN, RandomValueNode.POINT)
                .with(RandomValueNode.GEOMETRY, GeometryBundle.empty().withSlot(CurveGeometry.SLOT,
                        CurveGeometry.singlePolyline(line, false)))
                .eval();
    }

    private static float[] floats(int seed, int points) {
        return pointRandom(RandomValueNode.FLOAT, seed, points).output(RandomValueNode.OUT_FLOAT, FloatField.class)
                .data();
    }

    @Test
    void everyPointGetsItsOwnValueInRange() {
        FloatField values = pointRandom(RandomValueNode.FLOAT, 7, POINTS).output(RandomValueNode.OUT_FLOAT,
                FloatField.class);

        assertEquals(POINTS, values.length(), "one value per point");
        assertTrue(IntStream.range(0, POINTS).mapToObj(values::get).allMatch(value -> value >= 0f && value < 1f),
                "in [0, 1)");
        long distinct = IntStream.range(0, POINTS).mapToObj(values::get).distinct().count();
        assertTrue(distinct > POINTS * 9 / 10, "values vary from point to point, got " + distinct);
    }

    @Test
    void sameSeedGivesTheSameFieldAndAnotherSeedAnotherOne() {
        float[] first = floats(7, POINTS);

        assertArrayEquals(first, floats(7, POINTS), 0f, "deterministic");
        float[] other = floats(8, POINTS);
        long same = IntStream.range(0, POINTS).filter(point -> first[point] == other[point]).count();
        assertTrue(same < POINTS / 10, "another seed gives another field, " + same + " equal values");
        long shifted = IntStream.range(0, POINTS - 1).filter(point -> first[point + 1] == other[point]).count();
        assertTrue(shifted < POINTS / 10, "seed 8 is not seed 7 moved one point along, " + shifted + " shifted matches");
    }

    @Test
    void anElementsValueDoesNotDependOnHowManyElementsThereAre() {
        float[] few = floats(3, POINTS / 2);

        assertArrayEquals(few, Arrays.copyOf(floats(3, POINTS), few.length), 0f, "points keep their values when points are added");
    }

    @Test
    void intAndVectorModesGiveIntAndVectorFields() {
        MapNodeContext ints = pointRandom(RandomValueNode.INT, 0, POINTS);
        IntField chosen = ints.output(RandomValueNode.OUT_INT, IntField.class);
        assertEquals(List.of(0, 1, 2, 3), IntStream.range(0, POINTS).map(chosen::get).boxed().distinct().sorted()
                .toList(), "all four integers occur and no others");
        assertNull(ints.output(RandomValueNode.OUT_FLOAT, Object.class), "the other modes' ports stay empty");

        Vector3Field vectors = pointRandom(RandomValueNode.VECTOR, 0, POINTS).output(RandomValueNode.OUT_VECTOR,
                Vector3Field.class);
        assertEquals(POINTS, vectors.length(), "one vector per point");
        assertFalse(vectors.getX(0) == vectors.getY(0) && vectors.getY(0) == vectors.getZ(0),
                "the three components are drawn independently");
    }

    @Test
    void faceDomainHasOneValuePerFace() {
        HalfEdgeMesh strip = new HalfEdgeMesh();
        int a = strip.addVertex(0f, 0f, 0f);
        int b = strip.addVertex(1f, 0f, 0f);
        int c = strip.addVertex(1f, 1f, 0f);
        int d = strip.addVertex(0f, 1f, 0f);
        int e = strip.addVertex(2f, 0f, 0f);
        strip.addFace(a, b, c, d);
        strip.addFace(b, e, c);

        FloatField perFace = new MapNodeContext(new RandomValueNode())
                .with(RandomValueNode.DOMAIN, RandomValueNode.FACE)
                .with(RandomValueNode.GEOMETRY, GeometryBundle.ofMesh(strip))
                .eval().output(RandomValueNode.OUT_FLOAT, FloatField.class);
        assertEquals(2, perFace.length(), "one value per face");
    }

    @Test
    void withoutADomainTheSingleValueIsUnchanged() {
        Object single = new MapNodeContext(new RandomValueNode())
                .with(RandomValueNode.SEED, 5)
                .eval().output(RandomValueNode.OUT_FLOAT, Object.class);

        assertNotNull(single);
        assertEquals(new Random(5).nextFloat(), ((Number) single).floatValue(), EPSILON, "as before the domains");
    }
}
