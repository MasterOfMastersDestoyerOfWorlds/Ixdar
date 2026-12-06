package unit.graph;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.function.Executable;

/** The innermost message of a graph run's failure, which the runtime wraps once per level. */
public final class RootCause {

    private RootCause() {
    }

    /**
     * Runs a call that must fail and returns its root cause's message.
     *
     * @param run the call
     * @return the message of the innermost cause
     */
    public static String messageOf(Executable run) {
        Throwable cause = assertThrows(Exception.class, run);
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage();
    }
}
