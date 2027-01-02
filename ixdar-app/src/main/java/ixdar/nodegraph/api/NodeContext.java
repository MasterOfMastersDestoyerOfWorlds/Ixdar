package ixdar.nodegraph.api;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

public interface NodeContext {
    /**
     * Temporary storage shared by successive node evaluations in the same run. Never keep it
     * in an output or use it across a nested evaluation. Standalone nodes get fresh storage.
     *
     * @param <T> kind of storage
     * @param type key identifying this workspace
     * @param create factory for an empty workspace
     * @return reusable storage whose contents must be reset before use
     */
    default <T> T evaluationWorkspace(Class<T> type, Supplier<T> create) {
        return create.get();
    }

    /**
     * Read a typed input value by port name, cast to the requested type.
     *
     * @param <T>  requested input type; the held value must be assignable to it
     * @param name input port name as declared by the node's
     *             {@link MeshNode#inputs()}
     * @param type expected runtime type of the stored value
     * @return the input value (or its declared default), cast to {@code T};
     *         {@code null} if unset and no default
     */
    <T> T getInput(String name, Class<T> type);

    /**
     * Read the elements of a declared list in source order.
     *
     * @param <T> element type
     * @param port list input
     * @param type runtime class of each element
     * @return ordered elements, or null when omitted
     * @throws IllegalArgumentException if the port is scalar
     */
    default <T> List<T> getInputList(InputPort port, Class<T> type) {
        if (!port.list) throw new IllegalArgumentException(port.name + " is not a list input");
        List<?> values = getInput(port.name, List.class);
        return values == null ? null : values.stream().map(type::cast).toList();
    }

    /**
     * Read back a previously published output by port name, cast to the requested
     * type.
     *
     * @param <T>  requested output type; the held value must be assignable to it
     * @param name output port name as declared by the node's
     *             {@link MeshNode#outputs()}
     * @param type expected runtime type of the stored value
     * @return the output value, cast to {@code T}; {@code null} if not yet set
     */
    <T> T getOutput(String name, Class<T> type);

    /**
     * Publish a value on the named output port. The value's type is validated
     * against the port's declared type.
     *
     * @param name  output port name as declared by the node's
     *              {@link MeshNode#outputs()}
     * @param value value to publish; must satisfy the port's type contract
     */
    void setOutput(String name, Object value);

    /**
     * Raw input value (scalar or field) without type erasure; {@code null} if
     * unset.
     *
     * @param name input port name as declared by the node's
     *             {@link MeshNode#inputs()}
     * @return the stored input value (or default), without casting; {@code null} if
     *         unset and no default
     */
    default Object getInputValue(String name) {
        return null;
    }

    /**
     * The DSL assignment identifier used to label generated faces automatically, or
     * {@code null} for contexts without an author-written assignment.
     *
     * @return the author-written variable name bound to this node's output, or
     *         {@code null} if unavailable
     */
    default String nodeAssignmentId() {
        return null;
    }

    /**
     * Records a failure the node carries on past with its input passed through, so a graph run
     * fails once at its end naming every such failure; a context that cannot defer throws here.
     *
     * @param failure what failed, naming the statement and the offending input
     * @throws IllegalArgumentException when this context does not defer failures
     */
    default void reportFailure(String failure) {
        throw new IllegalArgumentException(failure);
    }

    /**
     * A value the graph's host bound for scene-bound input nodes, such as the model a scene
     * loaded for {@code scene_model()}.
     *
     * @param name binding name, e.g. {@code "model"}
     * @return the bound value, or {@code null} when the host bound nothing under that name
     */
    default Object graphInput(String name) {
        return null;
    }

    /**
     * The folder of the DSL file the running graph was read from, which file paths resolve
     * against.
     *
     * @return the folder, or {@code null} for a graph built from text
     */
    default Path sourceFolder() {
        return null;
    }
}
