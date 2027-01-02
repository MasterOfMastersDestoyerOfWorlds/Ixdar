package ixdar.nodegraph.api;

import java.util.List;

public final class InputPort {
    public final boolean list;
    public final List<InputPort> alternatives;
    public final String name;
    public final PortType type;
    public final Object defaultValue;
    public final ModeConstraint modes;
    public final Float minValue;
    public final Float maxValue;

    /** Requires an oriented manifold surface. */
    public final boolean needsManifoldMesh;

    /** Accepts validated indexed geometry as well as a half-edge mesh. */
    public final boolean acceptsIndexedManifold;

    /**
     * Validates the port declaration: name is non-blank, type is non-null, mode constraints
     * apply only to {@link PortType#STRING} ports and require a valid default, and the
     * default value is type-compatible with {@code type}.
     *
     * @param name         port name (non-blank)
     * @param type         port type
     * @param defaultValue default value, must be type-compatible with {@code type} (may be null)
     * @param modes        allowed canonical modes / aliases, or null for an unconstrained port
     * @param minValue     advisory lower bound, or null for unbounded
     * @param maxValue     advisory upper bound, or null for unbounded
     * @throws IllegalArgumentException when the declaration violates any of the rules above
     */
    public InputPort(String name, PortType type, Object defaultValue, ModeConstraint modes,
            Float minValue, Float maxValue) {
        this(name, type, defaultValue, modes, minValue, maxValue, false, false, null);
    }

    /**
     * Convenience constructor for a plain port with no mode constraint and no numeric bounds.
     *
     * @param name port name (non-blank)
     * @param type port type
     * @param defaultValue default value, must be type-compatible with {@code type} (may be null)
     */
    public InputPort(String name, PortType type, Object defaultValue) {
        this(name, type, defaultValue, null, null, null);
    }

    /**
     * Convenience constructor for a {@link PortType#STRING} port carrying a {@link ModeConstraint}.
     *
     * @param name port name (non-blank)
     * @param type port type (must be {@link PortType#STRING} when {@code modes} is non-null)
     * @param defaultValue default value, required to be a valid mode string when {@code modes} is non-null
     * @param modes allowed canonical modes / aliases, or null for an unconstrained port
     */
    public InputPort(String name, PortType type, Object defaultValue, ModeConstraint modes) {
        this(name, type, defaultValue, modes, null, null);
    }

    /**
     * Convenience constructor for a numeric port with advisory min/max bounds.
     *
     * @param name port name (non-blank)
     * @param type port type
     * @param defaultValue default value, must be type-compatible with {@code type} (may be null)
     * @param minValue advisory lower bound, or null for unbounded
     * @param maxValue advisory upper bound, or null for unbounded
     */
    public InputPort(String name, PortType type, Object defaultValue, Float minValue, Float maxValue) {
        this(name, type, defaultValue, null, minValue, maxValue);
    }

    /**
     * The one validating constructor every other declaration delegates to.
     *
     * @param name              port name (non-blank)
     * @param type              port type
     * @param defaultValue      default value, type-compatible with {@code type} (may be null)
     * @param modes             allowed canonical modes / aliases, or null for an unconstrained port
     * @param minValue          advisory lower bound, or null for unbounded
     * @param maxValue          advisory upper bound, or null for unbounded
     * @param needsManifoldMesh whether the port requires manifold connectivity
     * @param acceptsIndexedManifold whether validated indexed surfaces are supported
     * @param alternatives excluded inputs for lists, null for scalars
     */
    private InputPort(String name, PortType type, Object defaultValue, ModeConstraint modes,
            Float minValue, Float maxValue, boolean needsManifoldMesh, boolean acceptsIndexedManifold,
            List<InputPort> alternatives) {
        this.list = alternatives != null;
        this.alternatives = list ? alternatives : List.of();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Input port name must not be blank");
        }
        if (type == null) {
            throw new IllegalArgumentException("Input port type must not be null");
        }
        if (modes != null && type != PortType.STRING) {
            throw new IllegalArgumentException("ModeConstraint only applies to STRING ports: " + name);
        }
        if (modes != null) {
            if (defaultValue == null) {
                throw new IllegalArgumentException("Mode port '" + name + "' requires a non-null default String");
            }
            modes.validateDefault(defaultValue);
        }
        type.validate(name, defaultValue);
        this.name = name;
        this.type = type;
        this.defaultValue = defaultValue;
        this.modes = modes;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.needsManifoldMesh = needsManifoldMesh;
        this.acceptsIndexedManifold = acceptsIndexedManifold;
    }

    /**
     * Declare an ordered list of values of one type, optionally replacing other inputs.
     *
     * @param name argument name
     * @param type element type
     * @param alternatives scalar inputs mutually exclusive with this list
     * @return the list declaration
     */
    public static InputPort list(String name, PortType type, InputPort... alternatives) {
        return new InputPort(name, type, null, null, null, null, false, false, List.of(alternatives));
    }

    /**
     * Validate a scalar or the individual elements of a list.
     *
     * @param value supplied input
     * @throws IllegalArgumentException when the value has the wrong shape or type
     */
    public void validate(Object value) {
        if (!list || value == null) {
            type.validate(name, value);
            return;
        }
        if (!(value instanceof List<?> values)) {
            throw new IllegalArgumentException(name + " requires a list");
        }
        for (int i = 0; i < values.size(); i++) {
            Object item = values.get(i);
            if (item == null || !type.accepts(item)) {
                throw new IllegalArgumentException(name + "[" + i + "] requires " + type);
            }
        }
    }

    /**
     * A geometry input, without a default, whose mesh must have a half-edge form.
     *
     * @param name port name (non-blank)
     * @return a {@link PortType#GEOMETRY_BUNDLE} port with {@link #needsManifoldMesh} set
     */
    public static InputPort manifoldGeometry(String name) {
        return new InputPort(name, PortType.GEOMETRY_BUNDLE, null, null, null, null, true, false, null);
    }

    /**
     * A read-only port requiring manifold connectivity in either representation.
     *
     * @param name port name
     * @return geometry port with manifold validation
     */
    public static InputPort manifoldSurface(String name) {
        return new InputPort(name, PortType.GEOMETRY_BUNDLE, null, null, null, null, true, true, null);
    }
}
