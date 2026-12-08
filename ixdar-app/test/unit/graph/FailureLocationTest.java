package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * A failure a node reports and the run carries on past names the statement that raised it: its
 * assignment id, its node id, the def calls it ran inside and its source line.
 */
class FailureLocationTest {

    private static final String SOURCE = """
            def outline() -> VECTOR3:
                pos = input_position()
            end
            a = outline()
            b = outline()
            top = input_position()
            """;

    @Test
    void everyDeferredFailureNamesItsStatementCallChainAndLine() {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(SOURCE);
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> runtime.executeGraphResult("top", "vector"));
        List<String> lines = List.of(failure.getMessage().split("\n"));
        assertEquals("3 failure(s) in the graph:", lines.get(0));
        for (String start : List.of("top = input_position (line 6): ",
                "in a (outline), pos = input_position (line 2): ",
                "in b (outline), pos = input_position (line 2): ")) {
            assertTrue(lines.stream().anyMatch(text -> text.startsWith(start + "a field node needs geometry=")),
                    start + " missing from " + lines);
        }
    }
}
