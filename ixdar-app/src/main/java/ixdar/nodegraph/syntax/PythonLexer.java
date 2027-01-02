package ixdar.nodegraph.syntax;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public class PythonLexer {

    private static final String MODULO_HINT = "there is no remainder operator; use float_math with operation=\"MODULO\"";


    private static final String NO_BRACES_HINT = "braces are not part of the language";

    private static final String NUMBER_SHAPE_HINT =
            "a number is an optional -, digits, at most one . and an exponent";

    private static final Set<TokenType> TOKENS_THAT_END_A_VALUE = EnumSet.of(TokenType.NUMBER, TokenType.IDENTIFIER,
            TokenType.STRING, TokenType.RPAREN, TokenType.RANGLE);

    private static final Map<Character, String> HINTS = Map.of(
            '%', MODULO_HINT,
            '\'', "strings use double quotes",
            '{', NO_BRACES_HINT,
            '}', NO_BRACES_HINT,
            ';', "statements end at the line break, not at a semicolon");

    private final String input;
    private int pos = 0;
    private int line = 1;
    private int lineStart = 0;
    private int tokenColumn = 1;
    private TokenType previous = null;

    /**
     * Build a lexer over the given source string; position starts at 0, line at 1.
     *
     * @param input full source text to tokenize
     */
    public PythonLexer(String input) {
        this.input = input;
    }

    /**
     * The lexer's position, for {@link #reset} to return to after reading ahead.
     *
     * @return an opaque snapshot of the position, line, column and previous token
     */
    public int[] mark() {
        return new int[] { pos, line, lineStart, tokenColumn, previous == null ? -1 : previous.ordinal() };
    }

    /**
     * Returns to a position {@link #mark} took.
     *
     * @param mark the snapshot to return to
     */
    public void reset(int[] mark) {
        pos = mark[0];
        line = mark[1];
        lineStart = mark[2];
        tokenColumn = mark[3];
        previous = mark[4] < 0 ? null : TokenType.values()[mark[4]];
    }

    /**
     * Skip whitespace and comments, then return the next token, {@code EOF} at the end. A {@code -}
     * after a value is MINUS; elsewhere, before a digit, it opens a negative number. An unknown
     * character or malformed number throws with line, column and a hint.
     *
     * @return next {@link Token} (never {@code null})
     * @throws RuntimeException on an unknown character or a malformed number
     */
    public Token nextToken() {
        skipWhitespace();
        tokenColumn = pos - lineStart + 1;
        if (pos >= input.length())
            return token(TokenType.EOF, "", line);

        int tokenLine = line;
        char c = input.charAt(pos);

        if (Character.isLetter(c) || c == '_')
            return readIdentifier(tokenLine);
        if (c == '-' && pos + 1 < input.length() && input.charAt(pos + 1) == '>') {
            pos += 2;
            return token(TokenType.ARROW, "->", tokenLine);
        }
        boolean minusOpensNumber = c == '-' && (previous == null || !TOKENS_THAT_END_A_VALUE.contains(previous))
                && pos + 1 < input.length() && (Character.isDigit(input.charAt(pos + 1))
                        || input.charAt(pos + 1) == '.' && pos + 2 < input.length()
                                && Character.isDigit(input.charAt(pos + 2)));
        if (Character.isDigit(c) || minusOpensNumber)
            return readNumber(tokenLine);
        if (c == '"') {
            return readString(tokenLine);
        }

        int symbolColumn = pos - lineStart + 1;
        pos++;
        switch (c) {
        case '=':
            return token(TokenType.EQUALS, "=", tokenLine);
        case '(':
            return token(TokenType.LPAREN, "(", tokenLine);
        case ')':
            return token(TokenType.RPAREN, ")", tokenLine);
        case ',':
            return token(TokenType.COMMA, ",", tokenLine);
        case '.':
            return token(TokenType.DOT, ".", tokenLine);
        case '[':
            return token(TokenType.LBRACKET, "[", tokenLine);
        case ']':
            return token(TokenType.RBRACKET, "]", tokenLine);
        case '<':
            return token(TokenType.LANGLE, "<", tokenLine);
        case '>':
            return token(TokenType.RANGLE, ">", tokenLine);
        case ':':
            return token(TokenType.COLON, ":", tokenLine);
        case '*':
            return token(TokenType.STAR, "*", tokenLine);
        case '+':
            return token(TokenType.PLUS, "+", tokenLine);
        case '-':
            return token(TokenType.MINUS, "-", tokenLine);
        case '/':
            return token(TokenType.SLASH, "/", tokenLine);
        default:
            String hint = HINTS.get(c);
            throw new RuntimeException("Line " + tokenLine + ", column " + symbolColumn + ": unknown character '" + c
                    + "'" + (hint == null ? "" : ", hint: " + hint));
        }
    }

    /**
     * Preserve source spelling when a token's value was decoded.
     * @return exclusive input offset of the last token
     */
    public int position() {
        return pos;
    }

    private Token token(TokenType type, String value, int tokenLine) {
        previous = type;
        return new Token(type, value, tokenLine, tokenColumn);
    }

    private void skipWhitespace() {
        while (pos < input.length()) {
            char c = input.charAt(pos);
            if (Character.isWhitespace(c)) {
                pos++;
                if (c == '\n') {
                    line++;
                    lineStart = pos;
                }
                continue;
            }
            if (c == '#') {
                while (pos < input.length() && input.charAt(pos) != '\n' && input.charAt(pos) != '\r') {
                    pos++;
                }
                continue;
            }
            break;
        }
    }

    private Token readIdentifier(int tokenLine) {
        int start = pos;
        while (pos < input.length() && (Character.isLetterOrDigit(input.charAt(pos)) || input.charAt(pos) == '_')) {
            pos++;
        }
        return token(TokenType.IDENTIFIER, input.substring(start, pos), tokenLine);
    }

    /**
     * Read a number: an optional {@code -}, digits, at most one {@code .} and an optional exponent.
     * A second {@code .} straight after the number is refused with its line and column.
     *
     * @param tokenLine line the number starts on
     * @return the NUMBER token
     * @throws RuntimeException on a malformed number
     */
    private Token readNumber(int tokenLine) {
        int start = pos;
        if (input.charAt(pos) == '-') pos++;
        skipDigits();
        if (pos < input.length() && input.charAt(pos) == '.') {
            pos++;
            skipDigits();
        }
        int exponent = pos;
        if (pos < input.length() && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
            exponent++;
            if (exponent < input.length() && (input.charAt(exponent) == '-' || input.charAt(exponent) == '+'))
                exponent++;
            if (exponent < input.length() && Character.isDigit(input.charAt(exponent))) {
                pos = exponent;
                skipDigits();
            }
        }
        if (pos < input.length() && input.charAt(pos) == '.') {
            int end = pos;
            while (end < input.length() && "0123456789.".indexOf(input.charAt(end)) >= 0) end++;
            throw new RuntimeException("Line " + tokenLine + ", column " + (pos - lineStart + 1)
                    + ": malformed number '" + input.substring(start, end) + "': '" + input.charAt(pos)
                    + "' cannot follow a number, hint: " + NUMBER_SHAPE_HINT);
        }
        return token(TokenType.NUMBER, input.substring(start, pos), tokenLine);
    }

    private void skipDigits() {
        while (pos < input.length() && Character.isDigit(input.charAt(pos))) pos++;
    }

    private Token readString(int tokenLine) {
        pos++; // opening "
        StringBuilder sb = new StringBuilder();
        while (pos < input.length()) {
            char c = input.charAt(pos);
            if (c == '"') {
                pos++;
                return token(TokenType.STRING, sb.toString(), tokenLine);
            }
            if (c == '\\' && pos + 1 < input.length()) {
                pos++;
                char c2 = input.charAt(pos++);
                sb.append(switch (c2) {
                    case 'n' -> '\n';
                    case 'r' -> '\r';
                    case 't' -> '\t';
                    case '\\' -> '\\';
                    case '"' -> '"';
                    default -> c2;
                });
                continue;
            }
            sb.append(c);
            pos++;
            if (c == '\n') {
                line++;
                lineStart = pos;
            }
        }
        throw new RuntimeException("Line " + tokenLine + ": Unterminated string literal");
    }
    public enum TokenType {
        IDENTIFIER, NUMBER, STRING, EQUALS, LPAREN, RPAREN, COMMA, DOT, LANGLE, RANGLE, LBRACKET, RBRACKET,
        COLON, ARROW, STAR, PLUS, MINUS, SLASH, EOF
    }

    public static class Token {
        public final TokenType type;
        public final String value;
        public final int line;
        public final int column;

        /**
         * Build an immutable token record.
         *
         * @param type token kind
         * @param value source text of the token
         * @param line 1-based line number where the token started
         * @param column 1-based column where the token started
         */
        public Token(TokenType type, String value, int line, int column) {
            this.type = type;
            this.value = value;
            this.line = line;
            this.column = column;
        }
    }

}
