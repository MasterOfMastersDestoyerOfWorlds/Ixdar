package ixdar.glsl;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One GLSL file of a material, its {@code surface} function or a library file it includes. One
 * reading anything but position, normal and label is refused, so an export can bake the material
 * once for every camera and frame.
 */
public final class SurfaceFile {

    public static final String LABEL_CONSTANT = "LABEL_";

    public static final String PERMUTATION = "PERMUTATION";

    private static final String CAMERA = "the camera";

    private static final String TIME = "the time";

    private static final Map<String, String> REFUSED_NAMES = Map.ofEntries(
            Map.entry("view", CAMERA), Map.entry("projection", CAMERA),
            Map.entry("ViewPosition", CAMERA), Map.entry("camera", CAMERA),
            Map.entry("cameraPosition", CAMERA), Map.entry("time", TIME),
            Map.entry("iTime", TIME), Map.entry("u_time", TIME));

    private static final String PIXEL_SIZE = "the size of a pixel, so the camera";

    private static final String OWN_INPUT = "an input of its own";

    private static final Map<String, String> REFUSED_WORDS = Map.of(
            "dFdx", PIXEL_SIZE, "dFdy", PIXEL_SIZE, "fwidth", PIXEL_SIZE,
            "uniform", OWN_INPUT, "varying", OWN_INPUT);

    private static final Pattern COMMENT = Pattern.compile("//[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);

    private static final Pattern INCLUDE = Pattern.compile("[ \\t]*#[ \\t]*include\\b(.*)");

    private static final Pattern INCLUDED_NAME =
            Pattern.compile("\\s*\"((?!/)(?!.*\\.\\.)[\\w./ -]+)\"\\s*");

    private static final Pattern WORD_OR_PARENTHESIS = Pattern.compile("[A-Za-z_]\\w*|[()]");

    private static final Pattern DECLARED_NAME =
            Pattern.compile("\\b(?:float|int|uint|bool|[biu]?vec[234]|mat[234]|Surface)\\s+(\\w+)");

    private static final String OPENERS = "{[(";

    private static final String CLOSERS = "}])";

    private static final String LINE_BREAK = "\n";

    /** What messages call it: the path it was asked for by, or the material's for inline text. */
    public final String name;

    /** Its absolute path, {@code null} for text that is in no file on disk. */
    public final String path;

    /** The GLSL as written. */
    public final String text;

    /** The GLSL to compile: {@link #text}, its comments and include lines blank so lines hold. */
    public final String body;

    /** The file each {@code #include} names, by line. */
    public final TreeMap<Integer, String> includes = new TreeMap<>();

    /** The x of every {@code LABEL_x} it tells apart. */
    public final TreeSet<String> labelNames = new TreeSet<>();

    /** Whether it reads {@link #PERMUTATION}, the table of the material's seed. */
    public final boolean readsPermutation;

    /**
     * A bracket without its partner or a missing last semicolon, as {@code file:line: message};
     * empty when it has neither.
     */
    public final String unfinished;

    /**
     * Take a file's text, refusing what could not be baked.
     *
     * @param name what messages call it
     * @param path its absolute path, or {@code null}
     * @param text the GLSL
     * @throws IllegalArgumentException naming the file and line, when it reads the camera, the time
     *                                  or an input of its own, or an include is not one quoted path
     */
    public SurfaceFile(String name, String path, String text) {
        this.name = name;
        this.path = path;
        this.text = text;
        String[] lines = withoutComments(text).split(LINE_BREAK, -1);
        for (int line = 0; line < lines.length; line++) {
            lines[line] = lines[line].stripTrailing();
            Matcher include = INCLUDE.matcher(lines[line]);
            if (!include.matches()) {
                continue;
            }
            Matcher named = INCLUDED_NAME.matcher(include.group(1));
            if (!named.matches()) {
                throw new IllegalArgumentException(name + ":" + (line + 1) + ": write an include as"
                        + " #include \"lib/glsl/noise.glsl\", a path forward from this file's folder or one above");
            }
            includes.put(line + 1, named.group(1));
            lines[line] = "";
        }
        String code = String.join(LINE_BREAK, lines);
        body = code;

        Set<String> declared = new HashSet<>();
        for (Matcher found = DECLARED_NAME.matcher(code); found.find();) {
            declared.add(found.group(1));
        }
        boolean permutes = false;
        int depth = 0;
        for (Matcher token = WORD_OR_PARENTHESIS.matcher(code); token.find();) {
            String word = token.group();
            depth += word.equals("(") ? 1 : word.equals(")") ? -1 : 0;
            permutes |= word.equals(PERMUTATION);
            if (word.startsWith(LABEL_CONSTANT)) {
                labelNames.add(word.substring(LABEL_CONSTANT.length()));
            }
            boolean member = token.start() > 0 && code.charAt(token.start() - 1) == '.';
            String reads = word.startsWith("gl_") ? "where the point is on screen, so the camera"
                    : word.equals("in") && depth == 0 ? OWN_INPUT
                    : REFUSED_WORDS.getOrDefault(word,
                            member || declared.contains(word) ? null : REFUSED_NAMES.get(word));
            if (reads != null) {
                int line = code.substring(0, token.start()).split(LINE_BREAK, -1).length;
                throw new IllegalArgumentException(name + ":" + line + ": '" + word + "' reads " + reads
                        + "; a material sees only position, normal and label");
            }
        }
        readsPermutation = permutes;

        Deque<Integer> open = new ArrayDeque<>();
        int wrong = -1;
        for (int at = 0; at < code.length() && wrong < 0; at++) {
            int closer = CLOSERS.indexOf(code.charAt(at));
            if (OPENERS.indexOf(code.charAt(at)) >= 0) {
                open.push(at);
            } else if (closer >= 0 && (open.isEmpty() || code.charAt(open.peek()) != OPENERS.charAt(closer))) {
                wrong = open.isEmpty() ? at : open.peek();
            } else if (closer >= 0) {
                open.pop();
            }
        }
        wrong = wrong < 0 && !open.isEmpty() ? open.peek() : wrong;
        String ending = code.stripTrailing();
        String lastLine = ending.substring(ending.lastIndexOf(LINE_BREAK) + 1).trim();
        if (wrong >= 0) {
            unfinished = name + ":" + code.substring(0, wrong).split(LINE_BREAK, -1).length + ": '"
                    + code.charAt(wrong)
                    + (CLOSERS.indexOf(code.charAt(wrong)) >= 0 ? "' closes nothing" : "' is never closed");
        } else if (lastLine.isEmpty() || lastLine.startsWith("#") || lastLine.endsWith("}") || lastLine.endsWith(";")) {
            unfinished = "";
        } else {
            unfinished = name + ":" + ending.split(LINE_BREAK, -1).length + ": ; is missing at the end";
        }
    }

    /**
     * Blank comments without moving the source positions used by either GLSL debugger.
     * @param text original shader text
     * @return source with comments replaced by spaces except at line breaks
     */
    public static String withoutComments(String text) {
        StringBuilder blanked = new StringBuilder(text);
        for (Matcher comment = COMMENT.matcher(text); comment.find();) {
            for (int at = comment.start(); at < comment.end(); at++) {
                blanked.setCharAt(at, text.charAt(at) == '\n' ? '\n' : ' ');
            }
        }
        return blanked.toString();
    }

    /**
     * Whether two files are the one file, however each was named.
     *
     * @param other the other file
     * @return true for the same path, or the same name for two without one
     */
    public boolean isSameFile(SurfaceFile other) {
        return path == null ? other.path == null && name.equals(other.name) : path.equals(other.path);
    }
}
