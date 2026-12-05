package com.exodius_software.stepdoc.core.render;

import static java.util.stream.Collectors.joining;

import java.util.ArrayList;
import java.util.List;

import com.exodius_software.stepdoc.core.model.ParameterTypeDefinition;
import com.exodius_software.stepdoc.core.model.Problem;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepDefinition;
import com.exodius_software.stepdoc.core.model.StepParameter;
import com.exodius_software.stepdoc.core.usage.StepUsage;
import com.exodius_software.stepdoc.core.util.EnumNames;
import com.exodius_software.stepdoc.core.util.Json;

/**
 * The whole catalog as data, for other tools. Unlike the documents, it is not laid out: it
 * holds every step in source order, every parameter type and every problem, whatever the
 * options ({@code title}, {@code groupBy}, {@code showSourceLocation} and {@code showProblems}
 * shape documents, not data). Enum values use the same names as the settings
 * ({@code cucumber-expression}, {@code data-table}). A step carries {@code deprecated} only
 * when it is deprecated, and {@code usage} only when the
 * feature files were read and its expression could be matched. {@code formatVersion} changes when a field
 * is removed or changes meaning, so that a consumer can tell.
 */
final class JsonRenderer implements CatalogRenderer {

    static final int FORMAT_VERSION = 1;
    private static final String INDENT = "  ";

    @Override
    public String render(StepCatalog catalog, StepUsage usage, RenderOptions options) {
        List<String> steps = new ArrayList<>();
        catalog.steps().forEach(step -> steps.add(step(step, usage)));
        List<String> types = new ArrayList<>();
        catalog.parameterTypes().forEach(type -> types.add(parameterType(type)));
        List<String> problems = new ArrayList<>();
        catalog.problems().forEach(problem -> problems.add(problem(problem)));
        return object(List.of(
                member("formatVersion", String.valueOf(FORMAT_VERSION)),
                member("steps", array(steps)),
                member("parameterTypes", array(types)),
                member("problems", array(problems)))) + "\n";
    }

    private static String step(StepDefinition step, StepUsage usage) {
        List<String> parameters = new ArrayList<>();
        step.parameters().forEach(parameter -> parameters.add(parameter(parameter)));
        List<String> members = new ArrayList<>(List.of(
                member("keyword", Json.quote(step.keyword())),
                member("kind", Json.quote(EnumNames.idOf(step.kind()))),
                member("expression", Json.quote(step.expression())),
                member("syntax", Json.quote(EnumNames.idOf(step.syntax()))),
                member("description", Json.quote(step.description())),
                member("parameters", array(parameters)),
                member("declaringClass", Json.quote(step.declaringClass())),
                member("methodName", Json.quote(step.methodName())),
                member("location", location(step.location()))));
        step.deprecation().ifPresent(deprecation -> members.add(member("deprecated", object(List.of(
                member("reason", Json.quote(deprecation.reason())),
                member("since", Json.quote(deprecation.since())),
                member("forRemoval", String.valueOf(deprecation.forRemoval())))))));
        usage.usesOf(step).ifPresent(uses -> members.add(member("usage", usage(uses))));
        return object(members);
    }

    /** {@code {"count": 3, "features": [{"file": "cart.feature", "lines": [4, 12]}]}} */
    private static String usage(List<SourceLocation> uses) {
        List<String> features = CatalogLayout.byFeature(uses).stream()
                .map(feature -> "{\"file\": " + Json.quote(feature.file()) + ", \"lines\": "
                        + feature.lines().stream().map(String::valueOf).collect(joining(", ", "[", "]")) + "}")
                .toList();
        return object(List.of(member("count", String.valueOf(uses.size())), member("features", array(features))));
    }

    private static String parameter(StepParameter parameter) {
        List<String> examples = parameter.examples().stream().map(Json::quote).toList();
        return object(List.of(
                member("name", Json.quote(parameter.name())),
                member("javaType", Json.quote(parameter.javaType())),
                member("source", Json.quote(EnumNames.idOf(parameter.source()))),
                member("expressionType", Json.quote(parameter.expressionType())),
                member("description", Json.quote(parameter.description())),
                member("examples", array(examples))));
    }

    private static String parameterType(ParameterTypeDefinition type) {
        return object(List.of(
                member("name", Json.quote(type.name())),
                member("regex", Json.quote(type.regex())),
                member("description", Json.quote(type.description())),
                member("location", location(type.location()))));
    }

    private static String problem(Problem problem) {
        return object(List.of(
                member("message", Json.quote(problem.message())),
                member("location", location(problem.location()))));
    }

    private static String location(SourceLocation location) {
        return "{\"file\": " + Json.quote(location.file()) + ", \"line\": " + location.line() + "}";
    }

    private static String member(String name, String json) {
        return Json.quote(name) + ": " + json;
    }

    /** An object with one member per line, nested values indented below their member. */
    private static String object(List<String> members) {
        return block("{", members, "}");
    }

    private static String array(List<String> values) {
        return values.isEmpty() ? "[]" : block("[", values, "]");
    }

    private static String block(String open, List<String> items, String close) {
        StringBuilder json = new StringBuilder(open).append('\n');
        for (int i = 0; i < items.size(); i++) {
            json.append(INDENT).append(items.get(i).replace("\n", "\n" + INDENT));
            json.append(i < items.size() - 1 ? ",\n" : "\n");
        }
        return json.append(close).toString();
    }
}
