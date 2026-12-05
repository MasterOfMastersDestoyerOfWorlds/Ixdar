package ixdar.nodegraph.nodes.math;

import java.util.List;
import java.util.Map;
import java.util.Random;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.IntField;
import ixdar.nodegraph.field.PointDomain;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * Deterministic random scalar, vector, or per-element field from a seed and a range; each
 * element's value depends only on the seed and its index.
 */
@MeshNodeAnnotation(id = "random_value", category = NodeCategory.MATH_LOGIC)
public class RandomValueNode implements MeshNode {
    public static final String FLOAT = "FLOAT";
    public static final String INT = "INT";
    public static final String VECTOR = "VECTOR";
    public static final String GLOBAL = "GLOBAL";
    public static final String POINT = "POINT";
    public static final String FACE = "FACE";
    public static final ModeConstraint MODE_CONSTRAINT = new ModeConstraint(
            FLOAT,
            List.of(FLOAT, INT, VECTOR),
            Map.of());
    public static final ModeConstraint DOMAIN_CONSTRAINT = new ModeConstraint(
            GLOBAL,
            List.of(GLOBAL, POINT, FACE),
            Map.of());

    public static final long SPLITMIX_INCREMENT = 0x9E3779B97F4A7C15L;
    public static final long SPLITMIX_FIRST_MULTIPLIER = 0xBF58476D1CE4E5B9L;
    public static final long SPLITMIX_SECOND_MULTIPLIER = 0x94D049BB133111EBL;
    public static final int SPLITMIX_FIRST_SHIFT = 30;
    public static final int SPLITMIX_SECOND_SHIFT = 27;
    public static final int SPLITMIX_THIRD_SHIFT = 31;
    public static final int FLOAT_MANTISSA_DISCARD = 40;
    public static final float FLOAT_MANTISSA_SCALE = 1f / (1 << 24);

    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0, 0f, 1000000f);
    public static final InputPort MIN = new InputPort("min", PortType.FLOAT, 0.0f, -1000f, 1000f);
    public static final InputPort MAX = new InputPort("max", PortType.FLOAT, 1.0f, -1000f, 1000f);
    public static final InputPort MODE = new InputPort("mode", PortType.STRING, FLOAT, MODE_CONSTRAINT);
    public static final InputPort DOMAIN = new InputPort("domain", PortType.STRING, GLOBAL, DOMAIN_CONSTRAINT);
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final OutputPort OUT_FLOAT = new OutputPort("float_out", PortType.FLOAT);
    public static final OutputPort OUT_INT = new OutputPort("int_out", PortType.INT);
    public static final OutputPort OUT_VECTOR = new OutputPort("vector", PortType.VECTOR3);

    public static final Map<String, List<String>> OUTPUT_ACTIVATION_BY_MODE = Map.of(
            FLOAT, List.of(OUT_FLOAT.name),
            INT, List.of(OUT_INT.name),
            VECTOR, List.of(OUT_VECTOR.name));

    /** {@inheritDoc}. */
    @Override
    public String description() {
        return "Generates a deterministic random value from a seed. Modes FLOAT, INT, VECTOR select the output type within a min/max range; a POINT or FACE domain over a geometry gives one value per element.";
    }

    /** {@inheritDoc}. */
    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                SEED.name, "Deterministic PRNG seed. Same seed = same output.",
                MIN.name, "Range minimum (per-component for VECTOR).",
                MAX.name, "Range maximum.",
                MODE.name, "Output selector: FLOAT, INT, or VECTOR. Only the matching *_out port is active; the others are null.",
                DOMAIN.name, "GLOBAL (default): one value for the whole graph. POINT: one value per point of `geometry` (curve points, else mesh vertices). FACE: one value per face of its mesh. Each element's value depends only on the seed and its index, so adding points leaves the earlier ones unchanged.",
                GEOMETRY.name, "Geometry whose elements get a value each; required for the POINT and FACE domains.",
                OUT_FLOAT.name, "Active when mode=FLOAT; null otherwise. A float field in a POINT or FACE domain.",
                OUT_INT.name, "Active when mode=INT; null otherwise. An int field in a POINT or FACE domain.",
                OUT_VECTOR.name, "Active when mode=VECTOR; null otherwise. A Vector3 field in a POINT or FACE domain."
        );
    }

    /** {@inheritDoc}. */
    @Override
    public List<InputPort> inputs() {
        return List.of(SEED, MIN, MAX, MODE, DOMAIN, GEOMETRY);
    }

    /** {@inheritDoc}. */
    @Override
    public List<OutputPort> outputs() {
        return List.of(OUT_FLOAT, OUT_INT, OUT_VECTOR);
    }

    /** {@inheritDoc}. */
    @Override
    public void evaluate(NodeContext ctx) {
        Number seedNum = ctx.getInput(SEED.name, Number.class);
        Number minNum = ctx.getInput(MIN.name, Number.class);
        Number maxNum = ctx.getInput(MAX.name, Number.class);
        String modeStr = ctx.getInput(MODE.name, String.class);
        long seed = seedNum == null ? 0L : seedNum.longValue();
        float min = minNum == null ? 0f : minNum.floatValue();
        float max = maxNum == null ? 1f : maxNum.floatValue();
        Mode mode = Mode.parse(modeStr);

        Random rnd = new Random(seed);

        float lo = Math.min(min, max);
        float hi = Math.max(min, max);

        ctx.setOutput(OUT_FLOAT.name, null);
        ctx.setOutput(OUT_INT.name, null);
        ctx.setOutput(OUT_VECTOR.name, null);

        String domain = DOMAIN_CONSTRAINT.normalize(ctx.getInput(DOMAIN.name, String.class));
        if (!GLOBAL.equals(domain)) {
            GeometryBundle geometry = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
            MeshTopology mesh = geometry == null ? null : geometry.mesh();
            int count = POINT.equals(domain) ? PointDomain.points(geometry).size() : mesh == null ? 0 : mesh.faceCount();
            ctx.setOutput(mode == Mode.INT ? OUT_INT.name : mode == Mode.VECTOR ? OUT_VECTOR.name : OUT_FLOAT.name,
                    elementValues(mode, seed, lo, hi, count));
            return;
        }

        switch (mode) {
            case FLOAT -> {
                float f = lo + rnd.nextFloat() * (hi - lo);
                ctx.setOutput(OUT_FLOAT.name, f);
            }
            case INT -> {
                int ilo = (int) Math.floor(lo);
                int ihi = (int) Math.floor(hi);
                if (ihi < ilo) {
                    int t = ilo;
                    ilo = ihi;
                    ihi = t;
                }
                int span = ihi - ilo + 1;
                int k = span > 0 ? ilo + rnd.nextInt(span) : ilo;
                ctx.setOutput(OUT_INT.name, k);
            }
            case VECTOR -> {
                float x = lo + rnd.nextFloat() * (hi - lo);
                float y = lo + rnd.nextFloat() * (hi - lo);
                float z = lo + rnd.nextFloat() * (hi - lo);
                ctx.setOutput(OUT_VECTOR.name, new Vector3Value(x, y, z));
            }
        }
    }

    /**
     * One uniform value in {@code [0, 1)} from the seed and a counter, by splitmix64 (Steele, Lea
     * and Flood, OOPSLA 2014), the seed hashed first so neighbouring seeds' streams are unrelated.
     *
     * @param seed    stream seed
     * @param counter position in the stream: an element index, times the channel count plus the channel
     * @return the value, with 24 random bits
     */
    public static float unitValue(long seed, long counter) {
        long z = seed * SPLITMIX_INCREMENT;
        for (long step : new long[] { 1L, counter + 1 }) {
            z += step * SPLITMIX_INCREMENT;
            z = (z ^ (z >>> SPLITMIX_FIRST_SHIFT)) * SPLITMIX_FIRST_MULTIPLIER;
            z = (z ^ (z >>> SPLITMIX_SECOND_SHIFT)) * SPLITMIX_SECOND_MULTIPLIER;
            z ^= z >>> SPLITMIX_THIRD_SHIFT;
        }
        return (z >>> FLOAT_MANTISSA_DISCARD) * FLOAT_MANTISSA_SCALE;
    }

    /**
     * The per-element field of a mode over {@code count} elements.
     *
     * @param mode  FLOAT, INT or VECTOR
     * @param seed  stream seed
     * @param lo    range minimum
     * @param hi    range maximum, inclusive for INT
     * @param count element count
     * @return a {@link FloatField}, {@link IntField} or {@link Vector3Field}
     */
    public static Object elementValues(Mode mode, long seed, float lo, float hi, int count) {
        int low = (int) Math.floor(lo);
        int span = (int) Math.floor(hi) - low + 1;
        float[] floats = new float[mode == Mode.FLOAT ? count : 0];
        int[] ints = new int[mode == Mode.INT ? count : 0];
        PackedPoints vectors = new PackedPoints(mode == Mode.VECTOR ? count : 0);
        for (int element = 0; element < count; element++) {
            switch (mode) {
                case FLOAT -> floats[element] = lo + unitValue(seed, element) * (hi - lo);
                case INT -> ints[element] = low + (int) (unitValue(seed, element) * span);
                case VECTOR -> vectors.set(element,
                        lo + unitValue(seed, 3L * element) * (hi - lo),
                        lo + unitValue(seed, 3L * element + 1) * (hi - lo),
                        lo + unitValue(seed, 3L * element + 2) * (hi - lo));
            }
        }
        return switch (mode) {
            case FLOAT -> new FloatField(floats);
            case INT -> new IntField(ints);
            case VECTOR -> new Vector3Field(vectors);
        };
    }

    public enum Mode {
        FLOAT,
        INT,
        VECTOR;

        /**
         * Parses the {@code mode} port string via the mode constraint
         * (case-insensitive, falls back to FLOAT on null/unknown input).
         *
         * @param raw raw {@code mode} string from the node context
         * @return matching {@link Mode}
         */
        public static Mode parse(String raw) {
            return Mode.valueOf(MODE_CONSTRAINT.normalize(raw));
        }
    }
}
