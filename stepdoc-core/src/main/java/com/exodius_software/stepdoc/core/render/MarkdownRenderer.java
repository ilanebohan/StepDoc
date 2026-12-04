package com.exodius_software.stepdoc.core.render;

import static java.util.stream.Collectors.joining;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.exodius_software.stepdoc.core.model.Deprecation;
import com.exodius_software.stepdoc.core.model.ParameterTypeDefinition;
import com.exodius_software.stepdoc.core.model.Problem;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepDefinition;
import com.exodius_software.stepdoc.core.model.StepParameter;
import com.exodius_software.stepdoc.core.render.CatalogLayout.Section;
import com.exodius_software.stepdoc.core.usage.StepUsage;

/**
 * GitHub Flavored Markdown, also understood by GitLab. Each section is a table;
 * multi-line content uses {@code <br>} since a table cell cannot hold a real line break.
 */
final class MarkdownRenderer implements CatalogRenderer {

    private static final String LINE_BREAK = "<br>";

    @Override
    public String render(StepCatalog catalog, StepUsage usage, RenderOptions options) {
        List<Section> sections = CatalogLayout.sections(catalog, options.groupBy());
        StringBuilder markdown = new StringBuilder();
        markdown.append("# ").append(singleLine(options.title())).append("\n\n");
        markdown.append(CatalogLayout.summary(catalog, sections));
        String usageSummary = CatalogLayout.usageSummary(catalog, usage);
        if (!usageSummary.isEmpty()) {
            markdown.append(" ").append(usageSummary);
        }
        markdown.append("\n");
        Map<String, ParameterTypeDefinition> types = CatalogLayout.parameterTypesByName(catalog);
        for (Section section : sections) {
            appendSection(markdown, section, usage, options, types);
        }
        if (!types.isEmpty()) {
            appendParameterTypes(markdown, types.values(), options);
        }
        if (options.showProblems() && !catalog.problems().isEmpty()) {
            appendProblems(markdown, catalog.problems());
        }
        return markdown.toString();
    }

    private static void appendSection(StringBuilder markdown, Section section, StepUsage usage,
                                      RenderOptions options, Map<String, ParameterTypeDefinition> types) {
        markdown.append("\n## ").append(singleLine(section.title())).append("\n\n");
        if (!section.subtitle().isEmpty()) {
            markdown.append(codeSpan(section.subtitle())).append("\n\n");
        }
        List<String> headers = new ArrayList<>(List.of("Keyword", "Step", "Description", "Parameters"));
        boolean showsUsage = CatalogLayout.showsUsage(usage);
        if (showsUsage) {
            headers.add("Used");
        }
        if (options.showSourceLocation()) {
            headers.add("Source");
        }
        markdown.append(row(headers));
        markdown.append(row(headers.stream().map(header -> "---").toList()));
        for (StepDefinition step : section.steps()) {
            List<String> cells = new ArrayList<>(List.of(
                    step.keyword(),
                    codeSpan(step.expression()),
                    description(step),
                    step.parameters().stream()
                            .map(parameter -> parameter(step, parameter, types))
                            .collect(joining(LINE_BREAK))));
            if (showsUsage) {
                cells.add(usage.usesOf(step).map(MarkdownRenderer::uses).orElse(""));
            }
            if (options.showSourceLocation()) {
                cells.add(codeSpan(step.location().toString()));
            }
            markdown.append(row(cells));
        }
    }

    /** {@code **Deprecated** (since 0.3): use the reset step<br>Empties the cart.} */
    private static String description(StepDefinition step) {
        if (step.deprecation().isEmpty()) {
            return text(step.description());
        }
        Deprecation deprecation = step.deprecation().get();
        StringBuilder cell = new StringBuilder("**Deprecated**");
        String details = CatalogLayout.deprecationDetails(deprecation);
        if (!details.isEmpty()) {
            cell.append(" (").append(details).append(")");
        }
        if (!deprecation.reason().isEmpty()) {
            cell.append(": ").append(text(deprecation.reason()));
        }
        if (!step.description().isEmpty()) {
            cell.append(LINE_BREAK).append(text(step.description()));
        }
        return cell.toString();
    }

    /** {@code 3 uses: `cart.feature` (2), `checkout.feature`}, or {@code Not used}. */
    private static String uses(List<SourceLocation> uses) {
        if (uses.isEmpty()) {
            return CatalogLayout.usageLabel(uses);
        }
        return CatalogLayout.usageLabel(uses) + ": " + CatalogLayout.byFeature(uses).stream()
                .map(feature -> codeSpan(feature.file())
                        + (feature.lines().size() == 1 ? "" : " (" + feature.lines().size() + ")"))
                .collect(joining(", "));
    }

    /** {@code **quantity** `{int}` number of copies (e.g. `1`, `12`)} */
    private static String parameter(StepDefinition step, StepParameter parameter,
                                    Map<String, ParameterTypeDefinition> types) {
        List<String> parts = new ArrayList<>();
        if (!parameter.name().isEmpty()) {
            parts.add("**" + text(parameter.name()) + "**");
        }
        String type = CatalogLayout.typeLabel(step, parameter);
        if (!type.isEmpty()) {
            parts.add(codeSpan(type));
        }
        CatalogLayout.declaredTypeOf(parameter, types)
                .ifPresent(declared -> parts.add("matching " + codeSpan(declared.regex())));
        if (!parameter.description().isEmpty()) {
            parts.add(text(parameter.description()));
        }
        if (!parameter.examples().isEmpty()) {
            String examples = parameter.examples().stream().map(MarkdownRenderer::codeSpan).collect(joining(", "));
            parts.add("(e.g. " + examples + ")");
        }
        return String.join(" ", parts);
    }

    private static void appendParameterTypes(StringBuilder markdown, Collection<ParameterTypeDefinition> types,
                                             RenderOptions options) {
        List<String> headers = new ArrayList<>(List.of("Name", "Matches", "Description"));
        if (options.showSourceLocation()) {
            headers.add("Source");
        }
        markdown.append("\n## Parameter types\n\n");
        markdown.append(row(headers));
        markdown.append(row(headers.stream().map(header -> "---").toList()));
        for (ParameterTypeDefinition type : types) {
            List<String> cells = new ArrayList<>(List.of(
                    codeSpan("{" + type.name() + "}"), codeSpan(type.regex()), text(type.description())));
            if (options.showSourceLocation()) {
                cells.add(codeSpan(type.location().toString()));
            }
            markdown.append(row(cells));
        }
    }

    private static void appendProblems(StringBuilder markdown, List<Problem> problems) {
        markdown.append("\n## Problems\n\n");
        for (Problem problem : problems) {
            markdown.append("- ").append(codeSpan(problem.location().toString()))
                    .append(" ").append(text(problem.message())).append("\n");
        }
    }

    private static String row(List<String> cells) {
        return "| " + String.join(" | ", cells) + " |\n";
    }

    /** Plain text in a table cell: no pipe ending the cell, no HTML interpreted, line breaks kept. */
    private static String text(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("|", "\\|")
                .replace("\n", LINE_BREAK);
    }

    /**
     * Inline code. Entities are not decoded inside code spans, so only the pipe is escaped
     * (GFM requires it even there). A value containing backticks gets a longer fence.
     */
    private static String codeSpan(String value) {
        String content = singleLine(value).replace("|", "\\|");
        return content.contains("`") ? "`` " + content + " ``" : "`" + content + "`";
    }

    private static String singleLine(String value) {
        return value.replace('\n', ' ').replace('\r', ' ');
    }
}
