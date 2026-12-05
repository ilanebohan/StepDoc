package com.exodius_software.stepdoc.core.render;

import static com.exodius_software.stepdoc.core.render.TestSteps.catalog;
import static com.exodius_software.stepdoc.core.render.TestSteps.deprecated;
import static com.exodius_software.stepdoc.core.render.TestSteps.expressionParameter;
import static com.exodius_software.stepdoc.core.render.TestSteps.step;
import static com.exodius_software.stepdoc.core.render.TestSteps.usage;
import static com.exodius_software.stepdoc.core.render.TestSteps.uses;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.exodius_software.stepdoc.core.model.ParameterTypeDefinition;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepDefinition;
import com.exodius_software.stepdoc.core.model.StepKind;
import com.exodius_software.stepdoc.core.usage.StepUsage;

class HtmlRendererTest {

    private final CatalogRenderer renderer = OutputFormat.HTML.renderer();

    @Test
    void escapesEverythingComingFromTheSources() {
        String html = renderer.render(catalog(
                step(StepKind.WHEN, "I search for \"<script>alert(1)</script>\"",
                        "Finds <img src=x onerror=alert(1)> books", "shop.SearchSteps", 7,
                        expressionParameter("query", "String", "string", "a 'quoted' & raw value", "<b>"))),
                new RenderOptions("Shop <steps>", GroupBy.CLASS, true, true, true, ""));

        assertThat(html)
                .doesNotContain("<script>alert", "<img", "<b>", "<steps>")
                .contains("<title>Shop &lt;steps&gt;</title>")
                .contains("<code class=\"expression\">I search for &quot;&lt;script&gt;alert(1)&lt;/script&gt;&quot;</code>")
                .contains("<p>Finds &lt;img src=x onerror=alert(1)&gt; books</p>")
                .contains("a &#39;quoted&#39; &amp; raw value");
    }

    @Test
    void rendersParametersWithTypeDescriptionAndExamples() {
        String html = renderer.render(catalog(
                step(StepKind.WHEN, "I add {int} books", "", "shop.CartSteps", 3,
                        expressionParameter("quantity", "int", "int", "number of copies", "1", "12"))),
                RenderOptions.defaults());

        assertThat(html).contains("<li><span class=\"name\">quantity</span> <code>{int}</code> number of copies "
                + "<span class=\"examples\">e.g. <code>1</code>, <code>12</code></span></li>");
    }

    @Test
    void appendsCustomCssWithoutLettingItCloseTheStyleElement() {
        RenderOptions options = new RenderOptions("Steps", GroupBy.CLASS, true, true, true,
                "h1 { color: teal; }</style><script>alert(1)</script>");

        String html = renderer.render(catalog(step(StepKind.WHEN, "I add a book", "shop.CartSteps", 1)), options);

        assertThat(html).contains("h1 { color: teal; }<\\/style><script>alert(1)<\\/script>\n</style>");
        assertThat(html.indexOf("</style>")).isEqualTo(html.lastIndexOf("</style>"));
    }

    @Test
    void leavesOutTheSourceColumnWhenDisabled() {
        RenderOptions options = new RenderOptions("Steps", GroupBy.CLASS, false, true, true, "");

        String html = renderer.render(catalog(step(StepKind.WHEN, "I add a book", "shop.CartSteps", 1)), options);

        assertThat(html).doesNotContain("<th>Source</th>", "CartSteps.java");
    }

    @Test
    void showsWhatADeclaredParameterTypeMatchesAndEscapesIt() {
        StepDefinition step = step(StepKind.WHEN, "I pick a {color} cover", "", "shop.CartSteps", 4,
                expressionParameter("color", "String", "color", ""));
        ParameterTypeDefinition color = new ParameterTypeDefinition("color", "<b>|blue", "Color of a cover.",
                new SourceLocation("steps/Types.java", 9));

        String html = renderer.render(new StepCatalog(List.of(step), List.of(color), List.of()),
                RenderOptions.defaults());

        assertThat(html)
                .contains("<code>{color}</code> <span class=\"matching\">matching <code>&lt;b&gt;|blue</code></span>")
                .contains("<h2>Parameter types</h2>")
                .contains("<td><code>{color}</code></td><td><code>&lt;b&gt;|blue</code></td>"
                        + "<td><p>Color of a cover.</p></td><td class=\"source\">steps/Types.java:9</td>")
                .doesNotContain("<b>");
    }

    @Test
    void showsNoFilterWhenThereIsNothingToDocument() {
        String html = renderer.render(catalog(), RenderOptions.defaults());

        assertThat(html).contains("No step definitions found.").doesNotContain("id=\"filter\"");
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

        String html = renderer.render(catalog(used, unused, unknown), usage, RenderOptions.defaults());

        assertThat(html)
                .contains("<p class=\"summary\">3 steps in 1 section. 1 of 3 steps is not used by any feature file.</p>")
                .contains("<th>Used</th>")
                .contains("<td><details class=\"usage\"><summary>3 uses</summary><ul>"
                        + "<li><code>cart.feature</code> lines 3, 9</li>"
                        + "<li><code>odd|&lt;name&gt;.feature</code> line 2</li></ul></details></td>")
                .contains("<td><span class=\"unused\">Not used</span></td>")
                .doesNotContain("<name>");
        assertThat(renderer.render(catalog(used), RenderOptions.defaults())).doesNotContain("<th>Used</th>");
    }

    @Test
    void marksADeprecatedStepWithABadgeAndStrikesItsText() {
        StepDefinition removed = deprecated(step(StepKind.GIVEN, "an empty cart", "Empties the cart.",
                "shop.CartSteps", 3), "use <reset> instead", "0.3", true);
        StepDefinition tagged = deprecated(step(StepKind.GIVEN, "a full cart", "shop.CartSteps", 4), "", "", false);

        String html = renderer.render(catalog(removed, tagged), RenderOptions.defaults());

        assertThat(html)
                .contains("<tr class=\"deprecated\"><td>")
                .contains("<td><p class=\"deprecation\"><span class=\"badge-deprecated\">Deprecated</span>"
                        + " (since 0.3, removal planned): use &lt;reset&gt; instead</p><p>Empties the cart.</p></td>")
                .contains("<td><p class=\"deprecation\"><span class=\"badge-deprecated\">Deprecated</span></p></td>")
                .contains(".deprecated .expression { text-decoration: line-through; }");
    }
}
