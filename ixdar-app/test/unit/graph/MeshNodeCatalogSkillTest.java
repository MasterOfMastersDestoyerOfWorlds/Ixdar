package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

/**
 * The catalog the dsl-modelling skill is generated from carries every statement form, complete,
 * and nodes of every category, so the skill cannot silently lose a part of the language.
 */
class MeshNodeCatalogSkillTest {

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
