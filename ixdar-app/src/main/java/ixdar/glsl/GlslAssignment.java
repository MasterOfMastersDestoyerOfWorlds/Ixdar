package ixdar.glsl;

/**
 * A source span that sets or returns a value in a fragment shader, material or included library.
 */
public final class GlslAssignment {

    public static final String RETURNED = "return";

    private static final String LINE_BREAK = "\n";

    /** The material file, or null for a standalone fragment shader. */
    public final SurfaceFile file;

    /** The function it is in; empty for one outside every function. */
    public final String function;

    /** First line of the statement, from 1. */
    public final int line;

    /** Last line of the statement, from 1. */
    public final int lastLine;

    /** What it sets, such as {@code s.roughness}, or {@link #RETURNED}. */
    public final String target;

    /** GLSL type of what it sets; empty when the file does not tell. */
    public final String type;

    /** Whether it returns the finished material from {@code surface}, which the model itself shows. */
    public final boolean finished;

    /** Why its value cannot be drawn; empty when it can. */
    public final String refusal;

    public final boolean normal;

    final String body;
    final int start;
    final int end;
    final boolean declares;
    final String returnedExpression;
    final String statement;

    GlslAssignment(String body, SurfaceFile file, String function, int start, int end, String target,
            String type, boolean declares, boolean array, String returnedExpression) {
        this.body = body;
        this.file = file;
        this.function = function;
        this.start = start;
        this.end = end;
        this.target = target;
        this.type = type;
        this.declares = declares;
        this.returnedExpression = returnedExpression;
        statement = body.substring(start, end);
        line = body.substring(0, start).split(LINE_BREAK, -1).length;
        lastLine = line + statement.split(LINE_BREAK, -1).length - 1;
        finished = returnedExpression != null && function.equals("surface");
        normal = target.equals("normal") || target.endsWith(".normal");
        refusal = ShaderBranchInjector.refusal(this, array);
    }
}
