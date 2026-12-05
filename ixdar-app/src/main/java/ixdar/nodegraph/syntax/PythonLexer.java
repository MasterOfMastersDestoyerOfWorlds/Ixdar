package ixdar.nodegraph.syntax;

import java.util.Map;

public class PythonLexer {

    private static final String ARITHMETIC_HINT =
            "arithmetic is not part of the language; compute with float_math or vector_math";

    private static final String NO_LISTS_HINT = "there are no lists; use a vector <x, y, z> or separate ports";

    private static final String NO_BRACES_HINT = "braces are not part of the language";

    private static final String NEGATIVE_NUMBER_HINT = ARITHMETIC_HINT + ", and write a negative number as -3.5";

    private static final Map<Character, String> HINTS = Map.of(
            '+', ARITHMETIC_HINT,
            '-', NEGATIVE_NUMBER_HINT,
            '/', ARITHMETIC_HINT,
            '%', ARITHMETIC_HINT,
            '[', NO_LISTS_HINT,
            ']', NO_LISTS_HINT,
            '\'', "strings use double quotes",
            '{', NO_BRACES_HINT,
            '}', NO_BRACES_HINT,
            ';', "statements end at the line break, not at a semicolon");

    private final String input;
    private int pos = 0;
    private int line = 1;
    private int lineStart = 0;

    /**
     * Build a lexer over the given source string; position starts at 0, line at 1.
     *
     * @param input full source text to tokenize
     */
    public PythonLexer(String input) {
        this.input = input;
    }

    /**
     * Skip whitespace and {@code #} comments, then consume and return the next
     * token; returns an {@code EOF} token at end of input. A character the language
     * does not use, and a malformed number, throw with the line, column and a hint.
     *
     * @return next {@link Token} (never {@code null})
     * @throws RuntimeException on an unknown character or a malformed number
     */
    public Token nextToken() {
        skipWhitespace();
        if (pos >= input.length())
            return new Token(TokenType.EOF, "", line);

        int tokenLine = line;
        char c = input.charAt(pos);

        if (Character.isLetter(c) || c == '_')
            return readIdentifier(tokenLine);
        if (c == '-' && pos + 1 < input.length() && input.charAt(pos + 1) == '>') {
            pos += 2;
            return new Token(TokenType.ARROW, "->", tokenLine);
        }
        if (Character.isDigit(c) || c == '-')
            return readNumber(tokenLine);
        if (c == '"') {
            return readString(tokenLine);
        }

        int symbolColumn = pos - lineStart + 1;
        pos++;
        switch (c) {
        case '=':
            return new Token(TokenType.EQUALS, "=", tokenLine);
        case '(':
            return new Token(TokenType.LPAREN, "(", tokenLine);
        case ')':
            return new Token(TokenType.RPAREN, ")", tokenLine);
        case ',':
            return new Token(TokenType.COMMA, ",", tokenLine);
        case '.':
            return new Token(TokenType.DOT, ".", tokenLine);
        case '<':
            return new Token(TokenType.LANGLE, "<", tokenLine);
        case '>':
            return new Token(TokenType.RANGLE, ">", tokenLine);
        case ':':
            return new Token(TokenType.COLON, ":", tokenLine);
        case '*':
            return new Token(TokenType.STAR, "*", tokenLine);
        default:
            String hint = HINTS.get(c);
            throw new RuntimeException("Line " + tokenLine + ", column " + symbolColumn + ": unknown character '" + c
                    + "'" + (hint == null ? "" : ", hint: " + hint));
        }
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
        return new Token(TokenType.IDENTIFIER, input.substring(start, pos), tokenLine);
    }

    /**
     * Read a number: an optional {@code -}, digits, at most one {@code .} and an optional exponent.
     * A {@code -} or second {@code .} straight after the number, or a {@code -} with no digit after
     * it, is refused with its line and column.
     *
     * @param tokenLine line the number starts on
     * @return the NUMBER token
     * @throws RuntimeException on a malformed number
     */
    private Token readNumber(int tokenLine) {
        int start = pos;
        if (input.charAt(pos) == '-') pos++;
        int digitsStart = pos;
        skipDigits();
        if (pos < input.length() && input.charAt(pos) == '.') {
            pos++;
            skipDigits();
        }
        boolean hasDigit = false;
        for (int i = digitsStart; i < pos; i++) hasDigit |= Character.isDigit(input.charAt(i));
        if (!hasDigit) {
            throw new RuntimeException("Line " + tokenLine + ", column " + (start - lineStart + 1)
                    + ": unknown character '-', hint: " + NEGATIVE_NUMBER_HINT);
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
        if (pos < input.length() && (input.charAt(pos) == '-' || input.charAt(pos) == '.')) {
            int end = pos;
            while (end < input.length() && "0123456789.-".indexOf(input.charAt(end)) >= 0) end++;
            throw new RuntimeException("Line " + tokenLine + ", column " + (pos - lineStart + 1)
                    + ": malformed number '" + input.substring(start, end) + "': '" + input.charAt(pos)
                    + "' cannot follow a number, hint: a number is an optional -, digits, at most one . and an"
                    + " exponent; " + NEGATIVE_NUMBER_HINT);
        }
        return new Token(TokenType.NUMBER, input.substring(start, pos), tokenLine);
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
                return new Token(TokenType.STRING, sb.toString(), tokenLine);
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
        IDENTIFIER, NUMBER, STRING, EQUALS, LPAREN, RPAREN, COMMA, DOT, LANGLE, RANGLE,
        COLON, ARROW, STAR, EOF
    }

    public static class Token {
        public final TokenType type;
        public final String value;
        public final int line;

        /**
         * Build an immutable token record.
         *
         * @param type token kind
         * @param value source text of the token
         * @param line 1-based line number where the token started
         */
        public Token(TokenType type, String value, int line) {
            this.type = type;
            this.value = value;
            this.line = line;
        }
    }

}
