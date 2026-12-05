package com.exodius_software.stepdoc.core.render;

import static java.util.stream.Collectors.joining;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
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
 * A single self-contained page: styles and the filter script are inlined, nothing is
 * loaded from the network, so the file can be opened locally or published as is.
 * Every value coming from the scanned sources is escaped.
 */
final class HtmlRenderer implements CatalogRenderer {

    @Override
    public String render(StepCatalog catalog, StepUsage usage, RenderOptions options) {
        List<Section> sections = CatalogLayout.sections(catalog, options.groupBy());
        StringBuilder html = new StringBuilder();
        appendHead(html, options);
        html.append("<body>\n");
        appendHeader(html, options.title(), CatalogLayout.summary(catalog, sections),
                CatalogLayout.usageSummary(catalog, usage), !sections.isEmpty());
        html.append("<main>\n");
        Map<String, ParameterTypeDefinition> types = CatalogLayout.parameterTypesByName(catalog);
        for (Section section : sections) {
            appendSection(html, section, usage, options, types);
        }
        html.append("<p id=\"no-match\" hidden>No step matches the filter.</p>\n");
        if (!types.isEmpty()) {
            appendParameterTypes(html, types.values(), options);
        }
        if (options.showProblems() && !catalog.problems().isEmpty()) {
            appendProblems(html, catalog.problems());
        }
        html.append("</main>\n<script>\n").append(HtmlAssets.FILTER_SCRIPT).append("</script>\n</body>\n</html>\n");
        return html.toString();
    }

    private static void appendHead(StringBuilder html, RenderOptions options) {
        html.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<title>").append(escape(options.title())).append("</title>\n")
                .append("<style>\n").append(HtmlAssets.STYLE);
        if (!options.extraCss().isEmpty()) {
            html.append(safeInsideStyleElement(options.extraCss())).append('\n');
        }
        html.append("</style>\n</head>\n");
    }

    private static void appendHeader(StringBuilder html, String title, String summary, String usageSummary,
                                     boolean filterable) {
        html.append("<header>\n")
                .append("<h1>").append(escape(title)).append("</h1>\n")
                .append("<p class=\"summary\">").append(escape(summary));
        if (!usageSummary.isEmpty()) {
            html.append(" ").append(escape(usageSummary));
        }
        html.append("</p>\n");
        if (filterable) { // nothing to filter on an empty page
            html.append("<input type=\"search\" id=\"filter\" placeholder=\"Filter steps\"")
                    .append(" aria-label=\"Filter steps\">\n");
        }
        html.append("</header>\n");
    }

    private static void appendSection(StringBuilder html, Section section, StepUsage usage,
                                      RenderOptions options, Map<String, ParameterTypeDefinition> types) {
        html.append("<section class=\"group\">\n<h2>").append(escape(section.title())).append("</h2>\n");
        if (!section.subtitle().isEmpty()) {
            html.append("<p class=\"subtitle\"><code>").append(escape(section.subtitle())).append("</code></p>\n");
        }
        html.append("<table>\n<thead><tr><th>Keyword</th><th>Step</th><th>Description</th><th>Parameters</th>");
        boolean showsUsage = CatalogLayout.showsUsage(usage);
        if (showsUsage) {
            html.append("<th>Used</th>");
        }
        if (options.showSourceLocation()) {
            html.append("<th>Source</th>");
        }
        html.append("</tr></thead>\n<tbody>\n");
        for (StepDefinition step : section.steps()) {
            appendStep(html, step, usage, showsUsage, options, types);
        }
        html.append("</tbody>\n</table>\n</section>\n");
    }

    private static void appendStep(StringBuilder html, StepDefinition step, StepUsage usage, boolean showsUsage,
                                   RenderOptions options, Map<String, ParameterTypeDefinition> types) {
        html.append(step.deprecation().isPresent() ? "<tr class=\"deprecated\">" : "<tr>")
                .append("<td><span class=\"keyword keyword-").append(step.kind().name().toLowerCase(Locale.ROOT))
                .append("\">").append(escape(step.keyword())).append("</span></td>")
                .append("<td><code class=\"expression\">").append(escape(step.expression())).append("</code></td>")
                .append("<td>");
        step.deprecation().ifPresent(deprecation -> appendDeprecation(html, deprecation));
        html.append(paragraphs(step.description())).append("</td>")
                .append("<td>");
        if (!step.parameters().isEmpty()) {
            html.append("<ul class=\"parameters\">");
            step.parameters().forEach(parameter -> appendParameter(html, step, parameter, types));
            html.append("</ul>");
        }
        html.append("</td>");
        if (showsUsage) {
            html.append("<td>");
            usage.usesOf(step).ifPresent(uses -> appendUses(html, uses));
            html.append("</td>");
        }
        if (options.showSourceLocation()) {
            html.append("<td class=\"source\">").append(escape(step.location().toString())).append("</td>");
        }
        html.append("</tr>\n");
    }

    /** The badge, then what the annotation and the {@code @deprecated} tag say. */
    private static void appendDeprecation(StringBuilder html, Deprecation deprecation) {
        html.append("<p class=\"deprecation\"><span class=\"badge-deprecated\">Deprecated</span>");
        String details = CatalogLayout.deprecationDetails(deprecation);
        if (!details.isEmpty()) {
            html.append(" (").append(escape(details)).append(")");
        }
        if (!deprecation.reason().isEmpty()) {
            html.append(": ").append(escape(deprecation.reason()).replace("\n\n", "<br>"));
        }
        html.append("</p>");
    }

    /** A grey {@code Not used}, or the count that opens on the feature files and their lines. */
    private static void appendUses(StringBuilder html, List<SourceLocation> uses) {
        if (uses.isEmpty()) {
            html.append("<span class=\"unused\">").append(CatalogLayout.usageLabel(uses)).append("</span>");
            return;
        }
        html.append("<details class=\"usage\"><summary>").append(CatalogLayout.usageLabel(uses))
                .append("</summary><ul>");
        CatalogLayout.byFeature(uses).forEach(feature -> html
                .append("<li><code>").append(escape(feature.file())).append("</code> ")
                .append(feature.lines().size() == 1 ? "line " : "lines ")
                .append(feature.lines().stream().map(String::valueOf).collect(joining(", ")))
                .append("</li>"));
        html.append("</ul></details>");
    }

    private static void appendParameter(StringBuilder html, StepDefinition step, StepParameter parameter,
                                        Map<String, ParameterTypeDefinition> types) {
        html.append("<li>");
        if (!parameter.name().isEmpty()) {
            html.append("<span class=\"name\">").append(escape(parameter.name())).append("</span> ");
        }
        String type = CatalogLayout.typeLabel(step, parameter);
        if (!type.isEmpty()) {
            html.append("<code>").append(escape(type)).append("</code>");
        }
        CatalogLayout.declaredTypeOf(parameter, types).ifPresent(declared -> html
                .append(" <span class=\"matching\">matching <code>").append(escape(declared.regex()))
                .append("</code></span>"));
        if (!parameter.description().isEmpty()) {
            html.append(" ").append(escape(parameter.description()).replace("\n\n", "<br>"));
        }
        if (!parameter.examples().isEmpty()) {
            String examples = parameter.examples().stream()
                    .map(example -> "<code>" + escape(example) + "</code>")
                    .collect(joining(", "));
            html.append(" <span class=\"examples\">e.g. ").append(examples).append("</span>");
        }
        html.append("</li>");
    }

    private static void appendParameterTypes(StringBuilder html, Collection<ParameterTypeDefinition> types,
                                             RenderOptions options) {
        html.append("<section class=\"parameter-types\">\n<h2>Parameter types</h2>\n")
                .append("<table>\n<thead><tr><th>Name</th><th>Matches</th><th>Description</th>");
        if (options.showSourceLocation()) {
            html.append("<th>Source</th>");
        }
        html.append("</tr></thead>\n<tbody>\n");
        for (ParameterTypeDefinition type : types) {
            html.append("<tr><td><code>{").append(escape(type.name())).append("}</code></td>")
                    .append("<td><code>").append(escape(type.regex())).append("</code></td>")
                    .append("<td>").append(paragraphs(type.description())).append("</td>");
            if (options.showSourceLocation()) {
                html.append("<td class=\"source\">").append(escape(type.location().toString())).append("</td>");
            }
            html.append("</tr>\n");
        }
        html.append("</tbody>\n</table>\n</section>\n");
    }

    private static void appendProblems(StringBuilder html, List<Problem> problems) {
        html.append("<section class=\"problems\">\n<h2>Problems</h2>\n<ul>\n");
        for (Problem problem : problems) {
            html.append("<li><code>").append(escape(problem.location().toString())).append("</code> ")
                    .append(escape(problem.message())).append("</li>\n");
        }
        html.append("</ul>\n</section>\n");
    }

    private static String paragraphs(String text) {
        if (text.isEmpty()) {
            return "";
        }
        StringBuilder html = new StringBuilder();
        for (String paragraph : text.split("\n\n")) {
            html.append("<p>").append(escape(paragraph)).append("</p>");
        }
        return html.toString();
    }

    private static String escape(String value) {
        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }

    /**
     * Custom CSS is trusted project configuration, but a {@code </style>} inside it would still
     * end the element and turn the rest into markup. {@code <\/} keeps the same meaning in CSS.
     */
    private static String safeInsideStyleElement(String css) {
        return css.replace("</", "<\\/");
    }
}
