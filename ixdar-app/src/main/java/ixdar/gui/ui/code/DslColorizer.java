package ixdar.gui.ui.code;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.text.ColorText;
import ixdar.nodegraph.syntax.PythonLexer;
import ixdar.nodegraph.syntax.PythonLexer.TokenType;

/** DSL tokens drawn with their exact source spelling, including escapes and spacing. */
public final class DslColorizer {
    public static final Set<String> KEYWORDS = Set.of("def", "return", "in", "for", "if", "else", "import", "from");

    private DslColorizer() {
    }

    /**
     * Tokenize one source fragment. Incomplete edits remain visible verbatim.
     * @param source source line or fragment
     * @param palette current scene colours
     * @return ordered spans covering every character
     */
    public static List<ColorText<?>> colorize(String source, Palette palette) {
        List<ColorText<?>> spans = new ArrayList<>();
        PythonLexer lexer = new PythonLexer(source);
        int offset = 0;
        while (offset < source.length()) {
            PythonLexer.Token token;
            try {
                token = lexer.nextToken();
            } catch (RuntimeException incomplete) {
                spans.add(new ColorText<String>(source.substring(offset), palette.text));
                break;
            }
            int start = token.column - 1;
            if (start > offset) {
                spans.add(new ColorText<String>(source.substring(offset, start), palette.mutedText));
            }
            if (token.type == TokenType.EOF) {
                break;
            }
            offset = lexer.position();
            int next = offset;
            while (next < source.length() && Character.isWhitespace(source.charAt(next))) {
                next++;
            }
            Color color = switch (token.type) {
                case IDENTIFIER -> KEYWORDS.contains(token.value) ? palette.accent
                        : next < source.length() && source.charAt(next) == '(' ? palette.success : palette.text;
                case NUMBER -> palette.headingText;
                case STRING -> palette.linkText;
                default -> palette.mutedText;
            };
            spans.add(new ColorText<String>(source.substring(start, offset), color));
        }
        return spans;
    }
}
