package ixdar.geometry.mesh.data.io;

import java.util.Arrays;
import java.util.List;

/**
 * Renders the JSON of a glTF document as text. Object members are sorted by key, which is what
 * keeps a document byte-stable whatever order the caller builds it in.
 */
public final class GltfJson {

    public static final String MEMBER_SEPARATOR = ",";

    private GltfJson() {
    }

    /**
     * A JSON object whose members are sorted by key.
     *
     * @param keysAndValues alternating member name and already-rendered JSON value
     * @return the object's text
     */
    public static String object(String... keysAndValues) {
        String[] members = new String[keysAndValues.length / 2];
        for (int pair = 0; pair < members.length; pair++) {
            members[pair] = text(keysAndValues[pair * 2]) + ":" + keysAndValues[pair * 2 + 1];
        }
        Arrays.sort(members);
        return "{" + String.join(MEMBER_SEPARATOR, members) + "}";
    }

    /**
     * A JSON object whose members keep the order given, for a document a person reads top down.
     *
     * @param keysAndValues alternating member name and already-rendered JSON value
     * @return the object's text
     */
    public static String inOrder(String... keysAndValues) {
        String[] members = new String[keysAndValues.length / 2];
        for (int pair = 0; pair < members.length; pair++) {
            members[pair] = text(keysAndValues[pair * 2]) + ":" + keysAndValues[pair * 2 + 1];
        }
        return "{" + String.join(MEMBER_SEPARATOR, members) + "}";
    }

    /**
     * Compact JSON text laid out two spaces per level, one member or item per line; arrays of
     * numbers stay on one line.
     *
     * @param json compact JSON, as this class renders it
     * @return the same document, indented
     */
    public static String indented(String json) {
        StringBuilder out = new StringBuilder();
        int depth = 0;
        boolean inString = false;
        int numbersOnlyUntil = -1;
        for (int index = 0; index < json.length(); index++) {
            char character = json.charAt(index);
            if (inString) {
                out.append(character);
                if (character == '\\') {
                    out.append(json.charAt(++index));
                } else if (character == '"') {
                    inString = false;
                }
                continue;
            }
            if (index < numbersOnlyUntil) {
                out.append(character == ',' ? ", " : String.valueOf(character));
                continue;
            }
            if (character == '[') {
                int close = json.indexOf(']', index);
                String inside = close < 0 ? "" : json.substring(index + 1, close);
                if (close > 0 && inside.chars().noneMatch(part -> part == '"' || part == '{' || part == '[')) {
                    numbersOnlyUntil = close + 1;
                    out.append(character);
                    continue;
                }
            }
            switch (character) {
                case '"' -> {
                    inString = true;
                    out.append(character);
                }
                case '{', '[' -> {
                    depth++;
                    out.append(character).append('\n').append("  ".repeat(depth));
                }
                case '}', ']' -> {
                    depth--;
                    out.append('\n').append("  ".repeat(depth)).append(character);
                }
                case ',' -> out.append(",\n").append("  ".repeat(depth));
                case ':' -> out.append(": ");
                default -> out.append(character);
            }
        }
        return out.append('\n').toString();
    }

    /**
     * A JSON array of already-rendered values.
     *
     * @param items the values in order
     * @return the array's text
     */
    public static String array(List<String> items) {
        return "[" + String.join(MEMBER_SEPARATOR, items) + "]";
    }

    /**
     * A JSON string, with quotes, backslashes and control characters escaped, as label names are
     * free text.
     *
     * @param value the text
     * @return the quoted text
     */
    public static String text(String value) {
        StringBuilder quoted = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character == '"' || character == '\\') {
                quoted.append('\\').append(character);
            } else if (character < ' ') {
                quoted.append(String.format("\\u%04x", (int) character));
            } else {
                quoted.append(character);
            }
        }
        return quoted.append('"').toString();
    }

    /**
     * A JSON number.
     *
     * @param value the value
     * @return its text
     */
    public static String number(int value) {
        return Integer.toString(value);
    }

    /**
     * A JSON number with a fraction.
     *
     * @param value the value, finite
     * @return its text
     */
    public static String decimal(float value) {
        return Float.toString(value);
    }

    /**
     * A JSON array of floats, for a colour or a bound.
     *
     * @param values the components
     * @return the array's text
     */
    public static String floats(float... values) {
        String[] items = new String[values.length];
        for (int slot = 0; slot < values.length; slot++) {
            items[slot] = Float.toString(values[slot]);
        }
        return "[" + String.join(MEMBER_SEPARATOR, items) + "]";
    }
}
