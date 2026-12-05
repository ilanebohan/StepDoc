package com.exodius_software.stepdoc.core.render;

import static com.exodius_software.stepdoc.core.render.TestSteps.catalog;
import static com.exodius_software.stepdoc.core.render.TestSteps.deprecated;
import static com.exodius_software.stepdoc.core.render.TestSteps.catalogWithProblem;
import static com.exodius_software.stepdoc.core.render.TestSteps.expressionParameter;
import static com.exodius_software.stepdoc.core.render.TestSteps.step;
import static com.exodius_software.stepdoc.core.render.TestSteps.usage;
import static com.exodius_software.stepdoc.core.render.TestSteps.uses;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.exodius_software.stepdoc.core.model.ExpressionSyntax;
import com.exodius_software.stepdoc.core.model.ParameterTypeDefinition;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepDefinition;
import com.exodius_software.stepdoc.core.model.StepKind;
import com.exodius_software.stepdoc.core.model.StepParameter;
import com.exodius_software.stepdoc.core.usage.StepUsage;

class MarkdownRendererTest {

    private final CatalogRenderer renderer = OutputFormat.MARKDOWN.renderer();

    @Test
    void rendersEachSectionAsATableWithEscapedCells() {
        String markdown = renderer.render(catalog(
                step(StepKind.WHEN, "I add {int} copies of {string}",
                        "Adds copies | bundles.\n\nUses <b>cart</b>.", "shop.CartSteps", 12,
                        expressionParameter("quantity", "int", "int", "number of copies", "1", "12"),
                        expressionParameter("title", "String", "string", ""))),
                RenderOptions.defaults());

        assertThat(markdown).isEqualTo("""
                # Step catalog

                1 step in 1 section.

                ## CartSteps

                `shop.CartSteps`

                | Keyword | Step | Description | Parameters | Source |
                | --- | --- | --- | --- | --- |
                | When | `I add {int} copies of {string}` | Adds copies \\| bundles.<br><br>Uses &lt;b&gt;cart&lt;/b&gt;. \
                | **quantity** `{int}` number of copies (e.g. `1`, `12`)<br>**title** `{string}` \
                | `steps/CartSteps.java:12` |
                """);
    }

    @Test
    void escapesPipesAndBackticksInsideCodeSpans() {
        String markdown = renderer.render(
                catalog(step(StepKind.THEN, "the label reads `a|b`", "shop.CartSteps", 1)),
                RenderOptions.defaults());

        assertThat(markdown).contains("| `` the label reads `a\\|b` `` |");
    }

    @Test
    void showsNoEmptyTypeForARegexGroupTheMethodDoesNotDeclare() {
        StepParameter missingArgument = new StepParameter("", "", StepParameter.Source.EXPRESSION, "", "", List.of());
        StepDefinition regexStep = new StepDefinition("When", StepKind.WHEN, "^I pay (\\d+)$",
                ExpressionSyntax.REGULAR_EXPRESSION, "Pays", List.of(missingArgument), "shop.PaymentSteps", "pay",
                new SourceLocation("steps/PaymentSteps.java", 1));

        assertThat(renderer.render(catalog(regexStep), RenderOptions.defaults()))
                .contains("| When | `^I pay (\\d+)$` | Pays |  | `steps/PaymentSteps.java:1` |");
    }

    @Test
    void leavesOutTheSourceColumnWhenDisabled() {
        RenderOptions options = new RenderOptions("Steps", GroupBy.CLASS, false, true, true, "");

        String markdown = renderer.render(catalog(step(StepKind.WHEN, "I add a book", "shop.CartSteps", 3)), options);

        assertThat(markdown)
                .contains("| Keyword | Step | Description | Parameters |\n")
                .contains("| When | `I add a book` |  |  |\n")
                .doesNotContain("CartSteps.java");
    }

    @Test
    void listsProblemsOnlyWhenEnabled() {
        var catalog = catalogWithProblem("steps/Broken.java", 4, "File could not be parsed");
        RenderOptions hidden = new RenderOptions("Steps", GroupBy.CLASS, true, false, true, "");

        assertThat(renderer.render(catalog, RenderOptions.defaults()))
                .contains("## Problems\n\n- `steps/Broken.java:4` File could not be parsed\n");
        assertThat(renderer.render(catalog, hidden)).doesNotContain("Problems");
    }

    @Test
    void showsWhatADeclaredParameterTypeMatches() {
        StepDefinition step = step(StepKind.WHEN, "I pick a {color} cover", "Picks a cover", "shop.CartSteps", 4,
                expressionParameter("color", "String", "color", "cover color"));
        ParameterTypeDefinition color = new ParameterTypeDefinition("color", "red|blue", "Color of a cover.",
                new SourceLocation("steps/Types.java", 9));

        String markdown = renderer.render(new StepCatalog(List.of(step), List.of(color), List.of()),
                RenderOptions.defaults());

        assertThat(markdown)
                .contains("| **color** `{color}` matching `red\\|blue` cover color |")
                .endsWith("""

                        ## Parameter types

                        | Name | Matches | Description | Source |
                        | --- | --- | --- | --- |
                        | `{color}` | `red\\|blue` | Color of a cover. | `steps/Types.java:9` |
                        """);
    }

    @Test
    void saysSoWhenThereIsNothingToDocument() {
        assertThat(renderer.render(catalog(), RenderOptions.defaults()))
                .isEqualTo("# Step catalog\n\nNo step definitions found.\n");
    }

    @Test
    void showsWhereEachStepIsUsedWhenTheFeatureFilesWereRead() {
        StepDefinition used = step(StepKind.GIVEN, "an empty cart", "shop.CartSteps", 3);
        StepDefinition unused = step(StepKind.THEN, "the cart is empty", "shop.CartSteps", 8);
        StepDefinition unknown = step(StepKind.WHEN, "I add {int books", "shop.CartSteps", 5);
        StepUsage usage = usage(
                uses(used, new SourceLocation("cart.feature", 3), new SourceLocation("cart.feature", 9),
                        new SourceLocation("odd|<name>.feature", 2)),
                uses(unused));

        String markdown = renderer.render(catalog(used, unused, unknown), usage, RenderOptions.defaults());

        assertThat(markdown)
                .contains("3 steps in 1 section. 1 of 3 steps is not used by any feature file.\n")
                .contains("| Keyword | Step | Description | Parameters | Used | Source |\n")
                .contains("| `an empty cart` |  |  | 3 uses: `cart.feature` (2), `odd\\|<name>.feature` |")
                .contains("| `the cart is empty` |  |  | Not used |")
                .contains("| `I add {int books` |  |  |  |");
        assertThat(renderer.render(catalog(used), RenderOptions.defaults())).doesNotContain("Used");
    }

    @Test
    void marksADeprecatedStepWithWhatItsAnnotationSays() {
        StepDefinition removed = deprecated(step(StepKind.GIVEN, "an empty cart", "Empties the cart.",
                "shop.CartSteps", 3), "use <reset> instead", "0.3", true);
        StepDefinition tagged = deprecated(step(StepKind.GIVEN, "a full cart", "shop.CartSteps", 4), "", "", false);

        String markdown = renderer.render(catalog(removed, tagged), RenderOptions.defaults());

        assertThat(markdown)
                .contains("| `an empty cart` | **Deprecated** (since 0.3, removal planned): use &lt;reset&gt; instead<br>"
                        + "Empties the cart. |")
                .contains("| `a full cart` | **Deprecated** |");
    }
}
