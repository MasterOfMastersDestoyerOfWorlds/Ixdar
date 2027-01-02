package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.catalog.MeshNodeCatalog;
import ixdar.nodegraph.syntax.DslStatementForms;
import ixdar.nodegraph.syntax.PythonLexer;
import ixdar.nodegraph.syntax.PythonLexer.TokenType;
import ixdar.nodegraph.syntax.PythonParser;
import ixdar.nodegraph.syntax.PythonParser.NodeReference;
import ixdar.nodegraph.syntax.PythonParser.ParsedNode;

/**
 * The catalog the dsl-modelling skill is generated from carries every statement form, complete,
 * and nodes of every category, so the skill cannot silently lose a part of the language.
 */
class MeshNodeCatalogSkillTest {
    private static final String UNKNOWN = "unknown characters";

    private static final JsonObject CATALOG =
            JsonParser.parseString(MeshNodeCatalog.toJsonFromAnnotationRegistry()).getAsJsonObject();

    @Test
    void everyStatementFormReachesTheCatalogWithEveryField() {
        List<Map<String, String>> forms = DslStatementForms.describe();
        JsonArray written = CATALOG.getAsJsonArray("statementForms");
        assertEquals(forms.size(), written.size());
        Set<String> names = new HashSet<>();
        for (JsonElement element : written) {
            JsonObject form = element.getAsJsonObject();
            for (String key : List.of(DslStatementForms.FORM, DslStatementForms.SYNTAX, DslStatementForms.MEANING,
                    DslStatementForms.EXAMPLE, DslStatementForms.PYTHON)) {
                assertTrue(form.has(key) && !form.get(key).getAsString().isBlank(),
                        form + " has no " + key);
            }
            assertTrue(names.add(form.get(DslStatementForms.FORM).getAsString()), "duplicate form " + form);
        }
        for (Map<String, String> form : forms) {
            assertTrue(names.contains(form.get(DslStatementForms.FORM)), form.get(DslStatementForms.FORM));
        }
    }

    @Test
    void examplesMatchTheParserAndItsDiagnostics() {
        var missing = EnumSet.allOf(TokenType.class);
        for (Map<String, String> form : DslStatementForms.describe()) {
            String example = form.get(DslStatementForms.EXAMPLE);
            String diagnostic = form.get(DslStatementForms.DIAGNOSTIC);
            if (diagnostic != null) {
                String message = assertThrows(RuntimeException.class, () -> PythonParser.parse(example)).getMessage();
                assertTrue(message.startsWith(diagnostic), message);
                continue;
            }
            var lexer = new PythonLexer(example);
            TokenType token;
            do {
                token = lexer.nextToken().type;
                missing.remove(token);
            } while (token != TokenType.EOF);
            if ("argument".equals(form.get(DslStatementForms.CONTEXT))) {
                PythonParser.parse("example = node(" + example + ")");
            } else {
                List<ParsedNode> nodes = PythonParser.parse(example);
                if ("inline call".equals(form.get(DslStatementForms.FORM))) {
                    List<String> ports = nodes.stream().flatMap(node -> node.arguments.values().stream())
                            .filter(NodeReference.class::isInstance).map(value -> ((NodeReference) value).portName).toList();
                    assertTrue(ports.containsAll(List.of("result", "closure", "curve")), ports.toString());
                }
            }
        }
        assertTrue(missing.isEmpty(), "Add working DSL examples for " + missing);
    }

    @Test
    void documentedRejectionsAndListExamplesMatchTheLanguage() {
        var forms = new HashMap<String, String>();
        for (var form : DslStatementForms.describe()) {
            String name = form.get(DslStatementForms.FORM);
            forms.put(name, form.get(DslStatementForms.EXAMPLE));
            if (UNKNOWN.equals(name)) {
                for (String symbol : form.get(DslStatementForms.SYNTAX).split(" ")) {
                    var error = assertThrows(RuntimeException.class, () -> new PythonLexer(symbol).nextToken());
                    assertTrue(error.getMessage().contains("unknown character '" + symbol + "'"));
                }
            }
        }
        assertTrue(forms.containsKey(UNKNOWN));
        for (var entry : Map.of("geometry list", 2, "geometry comprehension", 4).entrySet()) {
            var nodes = PythonParser.parse(forms.get(entry.getKey()));
            var join = nodes.getLast();
            assertEquals("join_geometry", join.type);
            assertEquals(entry.getValue().intValue(), ((List<?>) join.arguments.get("items")).size());
        }
    }

    @Test
    void everyNodeCategoryHasANodeInTheCatalog() {
        Set<String> categories = new HashSet<>();
        for (JsonElement node : CATALOG.getAsJsonArray("nodes")) {
            categories.add(node.getAsJsonObject().get("category").getAsString());
        }
        for (NodeCategory category : NodeCategory.values()) {
            assertTrue(categories.contains(category.displayName), category.displayName + " has no node");
        }
    }
}
