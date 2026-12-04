package com.exodius_software.stepdoc.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.exodius_software.stepdoc.core.DocumentationGenerator.OutputSettings;
import com.exodius_software.stepdoc.core.render.GroupBy;
import com.exodius_software.stepdoc.core.render.OutputFormat;
import com.exodius_software.stepdoc.core.render.RenderOptions;
import com.exodius_software.stepdoc.core.usage.StepUsage;

class DocumentationGeneratorTest {

    @TempDir
    Path workspace;

    @Test
    void writesOneFilePerRequestedFormatIntoACreatedDirectory() throws IOException {
        Path sources = Files.createDirectories(workspace.resolve("src"));
        Files.writeString(sources.resolve("CartSteps.java"), """
                import io.cucumber.java.en.When;
                class CartSteps { @When("I add a book") void add() {} }
                """);
        Path output = workspace.resolve("target/stepdoc");

        DocumentationGenerator.Result result = new DocumentationGenerator().generate(new SourceSettings(List.of(sources), StandardCharsets.UTF_8),
                List.of(), new OutputSettings(output, "catalog", Set.of(OutputFormat.HTML, OutputFormat.MARKDOWN)),
                RenderOptions.defaults());

        assertThat(result.writtenFiles())
                .containsExactly(output.resolve("catalog.md"), output.resolve("catalog.html"));
        assertThat(Files.readString(output.resolve("catalog.md"))).contains("`I add a book`");
        assertThat(Files.readString(output.resolve("catalog.html"))).contains("I add a book");
        assertThat(result.catalog().steps()).hasSize(1);
    }

    @Test
    void writesOnlyTheSelectedFormat() throws IOException {
        Path sources = Files.createDirectories(workspace.resolve("src"));
        Path output = workspace.resolve("out");

        new DocumentationGenerator().generate(new SourceSettings(List.of(sources), StandardCharsets.UTF_8),
                List.of(), new OutputSettings(output, "steps", Set.of(OutputFormat.HTML)), RenderOptions.defaults());

        try (var files = Files.list(output)) {
            assertThat(files).containsExactly(output.resolve("steps.html"));
        }
    }

    @Test
    void showsWhereTheFeatureFilesUseEachStep() throws IOException {
        Path sources = Files.createDirectories(workspace.resolve("src"));
        Files.writeString(sources.resolve("CartSteps.java"), """
                import io.cucumber.java.en.*;
                class CartSteps {
                    @Given("an empty cart") void emptyCart() {}
                    @Then("the cart is empty") void cartIsEmpty() {}
                }
                """);
        Path features = Files.createDirectories(workspace.resolve("features"));
        Files.writeString(features.resolve("cart.feature"), """
                Feature: Cart
                  Scenario: Empty
                    Given an empty cart
                """);
        Path output = workspace.resolve("out");
        SourceSettings settings = new SourceSettings(List.of(sources), StandardCharsets.UTF_8);
        OutputSettings markdown = new OutputSettings(output, "steps", Set.of(OutputFormat.MARKDOWN));

        DocumentationGenerator.Result result = new DocumentationGenerator().generate(settings, List.of(features),
                markdown, RenderOptions.defaults());

        assertThat(result.usage().unusedSteps()).extracting(step -> step.expression()).containsExactly("the cart is empty");
        assertThat(Files.readString(output.resolve("steps.md")))
                .contains("1 of 2 steps is not used by any feature file.")
                .contains("| 1 use: `cart.feature` |")
                .contains("| Not used |");

        RenderOptions withoutUsage = new RenderOptions("Steps", GroupBy.CLASS, false, true, false, "");
        DocumentationGenerator.Result hidden = new DocumentationGenerator().generate(settings, List.of(features),
                markdown, withoutUsage);

        assertThat(hidden.usage()).isSameAs(StepUsage.NOT_REQUESTED);
        assertThat(Files.readString(output.resolve("steps.md"))).doesNotContain("Used").doesNotContain("feature file");
    }
}
