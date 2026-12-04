package com.exodius_software.stepdoc.core.render;

import static com.exodius_software.stepdoc.core.render.TestSteps.catalog;
import static com.exodius_software.stepdoc.core.render.TestSteps.catalogWithProblem;
import static com.exodius_software.stepdoc.core.render.TestSteps.dataTable;
import static com.exodius_software.stepdoc.core.render.TestSteps.expressionParameter;
import static com.exodius_software.stepdoc.core.render.TestSteps.step;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.exodius_software.stepdoc.core.model.ParameterTypeDefinition;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepKind;
import com.exodius_software.stepdoc.core.util.Json;

class JsonRendererTest {

    private final CatalogRenderer renderer = OutputFormat.JSON.renderer();

    @Test
    void writesEveryFieldOfTheCatalog() {
        StepCatalog catalog = new StepCatalog(
                List.of(step(StepKind.WHEN, "I add {int} books", "Adds books.", "shop.CartSteps", 3,
                        expressionParameter("quantity", "int", "int", "number of copies", "1", "12"))),
                List.of(new ParameterTypeDefinition("color", "red|blue", "Color of a cover.",
                        new SourceLocation("steps/Types.java", 9))),
                List.of());

        String json = renderer.render(catalog, RenderOptions.defaults());

        assertThat(json).isEqualTo("""
                {
                  "formatVersion": 1,
                  "steps": [
                    {
                      "keyword": "When",
                      "kind": "when",
                      "expression": "I add {int} books",
                      "syntax": "cucumber-expression",
                      "description": "Adds books.",
                      "parameters": [
                        {
                          "name": "quantity",
                          "javaType": "int",
                          "source": "expression",
                          "expressionType": "int",
                          "description": "number of copies",
                          "examples": [
                            "1",
                            "12"
                          ]
                        }
                      ],
                      "declaringClass": "shop.CartSteps",
                      "methodName": "step3",
                      "location": {"file": "steps/CartSteps.java", "line": 3}
                    }
                  ],
                  "parameterTypes": [
                    {
                      "name": "color",
                      "regex": "red|blue",
                      "description": "Color of a cover.",
                      "location": {"file": "steps/Types.java", "line": 9}
                    }
                  ],
                  "problems": []
                }
                """);
    }

    @Test
    void staysValidJsonWhateverTheSourcesContain() {
        String hostile = "a \"quoted\" \\ back\nslash\t<script>\u0001";
        StepCatalog catalog = catalogWithProblem("steps/Broken.java", 2, hostile,
                step(StepKind.GIVEN, hostile, hostile, "shop.CartSteps", 1, dataTable(hostile)));

        Object parsed = Json.parse(renderer.render(catalog, RenderOptions.defaults()));

        Map<?, ?> step = (Map<?, ?>) ((List<?>) ((Map<?, ?>) parsed).get("steps")).get(0);
        assertThat(step.get("expression")).isEqualTo(hostile);
        assertThat(step.get("description")).isEqualTo(hostile);
        Map<?, ?> problem = (Map<?, ?>) ((List<?>) ((Map<?, ?>) parsed).get("problems")).get(0);
        assertThat(problem.get("message")).isEqualTo(hostile);
    }

    @Test
    void ignoresTheLayoutOptionsSinceItIsDataNotADocument() {
        StepCatalog catalog = catalogWithProblem("steps/Broken.java", 2, "Cannot read the step text.",
                step(StepKind.WHEN, "I add a book", "shop.CartSteps", 1));

        String hidden = renderer.render(catalog, new RenderOptions("Other title", GroupBy.KEYWORD, false, false, ""));

        assertThat(hidden).isEqualTo(renderer.render(catalog, RenderOptions.defaults()))
                .contains("\"file\": \"steps/CartSteps.java\"", "Cannot read the step text.");
    }

    @Test
    void writesEmptyListsForAnEmptyCatalog() {
        assertThat(renderer.render(catalog(), RenderOptions.defaults()))
                .isEqualTo("{\n  \"formatVersion\": 1,\n  \"steps\": [],\n  \"parameterTypes\": [],\n  \"problems\": []\n}\n");
    }
}
