package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.nodegraph.syntax.PythonLexer;
import ixdar.nodegraph.syntax.PythonLexer.Token;
import ixdar.nodegraph.syntax.PythonLexer.TokenType;

/**
 * The lexer refuses what the language does not use, naming line, column, character and a hint, and
 * leaves strings and comments alone.
 */
class PythonLexerTest {

    private static final String REMAINDER = "remainder";

    private static final String NO_LISTS = "no lists";

    private static final String BRACES = "braces";

    private static final String QUOTE = "'";

    private static final String NEGATIVE_NUMBER = "-3.5";

    private static final String MINUS_THEN_NEGATIVE = "a - -1";

    private static final String NEGATIVE_FRACTION = "-.5";

    private static List<Token> lex(String source) {
        PythonLexer lexer = new PythonLexer(source);
        List<Token> tokens = new ArrayList<>();
        for (Token token = lexer.nextToken(); token.type != TokenType.EOF; token = lexer.nextToken()) {
            tokens.add(token);
        }
        return tokens;
    }

    private static String refusal(String source) {
        return assertThrows(RuntimeException.class, () -> lex(source)).getMessage();
    }

    @Test
    void eachRefusedCharacterNamesLineColumnCharacterAndHint() {
        String[][] cases = {
            {"%", REMAINDER}, {"[", NO_LISTS}, {"]", NO_LISTS},
            {QUOTE, "double quotes"}, {"{", BRACES}, {"}", BRACES}, {";", "semicolon"}, {"!", null},
        };
        for (String[] refused : cases) {
            String message = refusal("x = 1\n  y = a " + refused[0] + " b");
            assertTrue(message.startsWith("Line 2, column 9: unknown character " + QUOTE + refused[0] + QUOTE), message);
            if (refused[1] != null) assertTrue(message.contains(refused[1]), message);
        }
    }

    @Test
    void operatorsAreTokensWithTheirColumn() {
        List<Token> tokens = lex("x = a + b\n  y = c / d * e");
        assertEquals(TokenType.PLUS, tokens.get(3).type);
        assertEquals(7, tokens.get(3).column);
        assertEquals(TokenType.SLASH, tokens.get(8).type);
        assertEquals(TokenType.STAR, tokens.get(10).type);
        assertEquals(2, tokens.get(8).line);
        assertEquals(9, tokens.get(8).column);
    }

    @Test
    void minusAfterAValueSubtractsWhateverTheSpacing() {
        for (String spelling : new String[] {"a - 1", "a-1", "a -1", "a- 1", "2 -1", "f(x=1)-1", "<1,2,3>-1"}) {
            List<Token> tokens = lex("x = " + spelling);
            List<TokenType> types = tokens.stream().map(token -> token.type).toList();
            assertTrue(types.contains(TokenType.MINUS), spelling);
            assertEquals("1", tokens.get(tokens.size() - 1).value, spelling);
        }
    }

    @Test
    void minusWithNoValueBeforeItOpensANegativeNumber() {
        for (String spelling : new String[] {"x=-1", "x = -1", "(-1", "<-1, -2, -3>", "a, -1", MINUS_THEN_NEGATIVE, "* -2.5",
                NEGATIVE_FRACTION}) {
            List<Token> tokens = lex(spelling);
            assertTrue(tokens.stream().anyMatch(token -> token.type == TokenType.NUMBER && token.value.startsWith("-")),
                    spelling);
        }
        assertEquals("-1", lex(MINUS_THEN_NEGATIVE).get(2).value);
    }

    @Test
    void minusBeforeANameOrBracketStaysAMinusToken() {
        assertEquals(TokenType.MINUS, lex("x = -a").get(2).type);
        assertEquals(TokenType.MINUS, lex("x = -(1)").get(2).type);
        assertEquals(TokenType.MINUS, lex("x = - 1").get(2).type);
    }

    @Test
    void numbersStayNumbers() {
        for (String number : new String[] {NEGATIVE_NUMBER, "0.25", "1e-3", "2E+4", "7", "1.", NEGATIVE_FRACTION, "1.5e3"}) {
            List<Token> tokens = lex("x = " + number);
            assertEquals(3, tokens.size(), number);
            assertEquals(TokenType.NUMBER, tokens.get(2).type, number);
            assertEquals(number, tokens.get(2).value, number);
        }
    }

    @Test
    void arrowAndSeparatedNegativesStillLex() {
        assertEquals(TokenType.ARROW, lex("-> FLOAT").get(0).type);
        List<Token> vector = lex("<1,-2, -3.5>");
        assertEquals("-2", vector.get(3).value);
        assertEquals(NEGATIVE_NUMBER, vector.get(5).value);
    }

    @Test
    void malformedNumbersAreRefusedWithLineAndColumn() {
        String twoPoints = refusal("x = 1.2.3");
        assertTrue(twoPoints.startsWith("Line 1, column 8: malformed number '1.2.3'"), twoPoints);
        assertEquals(5, lex("x = 1-2").size());
        assertEquals(5, lex("x = 3.5-y").size());
    }

    @Test
    void stringsAndCommentsAreUntouched() {
        List<Token> tokens = lex("# a + b [1] 'x' 1-2\nname = \"a + b; {c} 'd' 1-2 [e]\" # trailing / %\n");
        assertEquals(3, tokens.size());
        assertEquals("a + b; {c} 'd' 1-2 [e]", tokens.get(2).value);
    }

    @Test
    void lineNumbersSurviveMultiLineStrings() {
        String message = refusal("a = \"one\ntwo\"\nb = ;");
        assertTrue(message.startsWith("Line 3, column 5: unknown character ';'"), message);
    }
}
