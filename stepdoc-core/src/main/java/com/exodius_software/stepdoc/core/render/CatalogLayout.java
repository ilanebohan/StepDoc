package com.exodius_software.stepdoc.core.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.exodius_software.stepdoc.core.model.Deprecation;
import com.exodius_software.stepdoc.core.model.ExpressionSyntax;
import com.exodius_software.stepdoc.core.model.ParameterTypeDefinition;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepDefinition;
import com.exodius_software.stepdoc.core.model.StepKind;
import com.exodius_software.stepdoc.core.model.StepParameter;
import com.exodius_software.stepdoc.core.usage.StepUsage;

/** Format-independent layout decisions, so Markdown and HTML always present the same thing. */
final class CatalogLayout {

    /**
     * A titled block of steps.
     *
     * @param subtitle extra context under the title, empty when there is none
     */
    record Section(String title, String subtitle, List<StepDefinition> steps) {
    }

    /**
     * The uses of a step in one feature file.
     *
     * @param lines sorted
     */
    record FeatureUses(String file, List<Integer> lines) {
    }

    private CatalogLayout() {
    }

    /**
     * Whether the document shows usage: only when the feature files could be read. A step
     * is never called unused on a guess.
     */
    static boolean showsUsage(StepUsage usage) {
        return !usage.stepUses().isEmpty();
    }

    /** {@code 3 uses}, {@code 1 use}, or {@code Not used}. */
    static String usageLabel(List<SourceLocation> uses) {
        return uses.isEmpty() ? "Not used" : count(uses.size(), "use");
    }

    /** The uses grouped by feature file, files in order. */
    static List<FeatureUses> byFeature(List<SourceLocation> uses) {
        Map<String, List<Integer>> linesByFile = new LinkedHashMap<>();
        uses.forEach(use -> linesByFile.computeIfAbsent(use.file(), file -> new ArrayList<>()).add(use.line()));
        List<FeatureUses> features = new ArrayList<>();
        linesByFile.forEach((file, lines) -> features.add(new FeatureUses(file, List.copyOf(lines))));
        return features;
    }

    /** {@code since 0.3, removal planned}: what the annotation says, empty when it says nothing. */
    static String deprecationDetails(Deprecation deprecation) {
        List<String> details = new ArrayList<>();
        if (!deprecation.since().isEmpty()) {
            details.add("since " + deprecation.since());
        }
        if (deprecation.forRemoval()) {
            details.add("removal planned");
        }
        return String.join(", ", details);
    }

    /** The sentence under the summary when usage is shown, empty otherwise. */
    static String usageSummary(StepCatalog catalog, StepUsage usage) {
        if (!showsUsage(usage)) {
            return "";
        }
        int unused = usage.unusedSteps().size();
        return unused == 0 ? "Every step is used by a feature file."
                : unused + " of " + count(catalog.steps().size(), "step")
                        + (unused == 1 ? " is" : " are") + " not used by any feature file.";
    }

    static List<Section> sections(StepCatalog catalog, GroupBy groupBy) {
        return switch (groupBy) {
            case CLASS -> sectionsByClass(catalog.steps());
            case KEYWORD -> sectionsByKeyword(catalog.steps());
        };
    }

    /** Classes in order of first appearance; inside a class, Given before When before Then. */
    private static List<Section> sectionsByClass(List<StepDefinition> steps) {
        Map<String, List<StepDefinition>> stepsByClass = new LinkedHashMap<>();
        for (StepDefinition step : steps) {
            stepsByClass.computeIfAbsent(step.declaringClass(), key -> new ArrayList<>()).add(step);
        }
        List<Section> sections = new ArrayList<>();
        stepsByClass.forEach((declaringClass, classSteps) -> {
            List<StepDefinition> byKeyword = new ArrayList<>(classSteps);
            byKeyword.sort(Comparator.comparing(StepDefinition::kind)); // stable: source order kept per kind
            String title = simpleName(declaringClass);
            String subtitle = title.equals(declaringClass) ? "" : declaringClass;
            sections.add(new Section(title, subtitle, byKeyword));
        });
        return sections;
    }

    private static List<Section> sectionsByKeyword(List<StepDefinition> steps) {
        Map<StepKind, List<StepDefinition>> stepsByKind = new EnumMap<>(StepKind.class);
        for (StepDefinition step : steps) {
            stepsByKind.computeIfAbsent(step.kind(), key -> new ArrayList<>()).add(step);
        }
        List<Section> sections = new ArrayList<>();
        stepsByKind.forEach((kind, kindSteps) -> sections.add(new Section(kindTitle(kind), "", kindSteps)));
        return sections;
    }

    /**
     * Type shown next to a parameter: the Cucumber Expression placeholder, since that is what
     * test writers type ({@code {}} included), or the Java type for a regex group. Empty for
     * a regex group the method does not declare: there is no type to show.
     */
    static String typeLabel(StepDefinition step, StepParameter parameter) {
        return switch (parameter.source()) {
            case DATA_TABLE -> "data table";
            case DOC_STRING -> "doc string";
            case EXPRESSION -> step.syntax() == ExpressionSyntax.CUCUMBER_EXPRESSION
                    ? "{" + parameter.expressionType() + "}"
                    : parameter.javaType();
        };
    }

    /** Parameter types by name. A name declared twice keeps its first declaration. */
    static Map<String, ParameterTypeDefinition> parameterTypesByName(StepCatalog catalog) {
        Map<String, ParameterTypeDefinition> types = new LinkedHashMap<>();
        catalog.parameterTypes().forEach(type -> types.putIfAbsent(type.name(), type));
        return types;
    }

    /** The type behind a {@code {name}} placeholder, when the scanned sources declare it. */
    static Optional<ParameterTypeDefinition> declaredTypeOf(StepParameter parameter,
                                                            Map<String, ParameterTypeDefinition> types) {
        return Optional.ofNullable(types.get(parameter.expressionType()));
    }

    /** The sentence under the title: what the document holds. */
    static String summary(StepCatalog catalog, List<Section> sections) {
        if (sections.isEmpty()) {
            return "No step definitions found.";
        }
        return count(catalog.steps().size(), "step") + " in " + count(sections.size(), "section") + ".";
    }

    private static String count(int quantity, String noun) {
        return quantity + " " + noun + (quantity == 1 ? "" : "s");
    }

    private static String kindTitle(StepKind kind) {
        return switch (kind) {
            case GIVEN -> "Given";
            case WHEN -> "When";
            case THEN -> "Then";
            case AND -> "And";
            case BUT -> "But";
            case OTHER -> "Other keywords";
        };
    }

    private static String simpleName(String qualifiedName) {
        return qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1);
    }
}
