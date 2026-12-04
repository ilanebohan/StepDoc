package com.exodius_software.stepdoc.core.usage;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.exodius_software.stepdoc.core.model.Problem;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepDefinition;

/**
 * What the feature files and the step definitions of a catalog say about each other.
 *
 * <p>Calling a step unused, undefined or ambiguous is an accusation: it is only made when
 * every feature file could be read. Otherwise the three lists are empty and
 * {@code notAnalyzedReason} says why.
 *
 * @param stepUses          where each step definition is used, in catalog order; a definition
 *                          whose expression cannot be matched is left out, since its usage is unknown
 * @param undefinedSteps    steps of feature files that no step definition implements, each
 *                          reported once, in the order they were found
 * @param ambiguousSteps    steps of feature files that several step definitions implement,
 *                          each reported once, in the order they were found
 * @param problems          feature files that cannot be parsed, expressions and parameter
 *                          types that cannot be matched
 * @param notAnalyzedReason why usage could not be determined, empty when it was
 */
public record StepUsage(
        List<StepUses> stepUses,
        List<UndefinedStep> undefinedSteps,
        List<AmbiguousStep> ambiguousSteps,
        List<Problem> problems,
        String notAnalyzedReason) {

    /**
     * Where a step definition is used. One use is one step line of a feature file: a line of a
     * background or of a scenario outline counts once, however many scenarios or examples run it.
     *
     * @param step      the step definition
     * @param locations the lines that use it, relative to their feature directory, sorted by file
     *                  then line; empty when no feature file uses it
     */
    public record StepUses(StepDefinition step, List<SourceLocation> locations) {

        public StepUses {
            Objects.requireNonNull(step, "step");
            locations = List.copyOf(locations);
        }
    }

    /**
     * A step of a feature file that no step definition implements.
     *
     * @param text     step text without its keyword, outline placeholders replaced by their values
     * @param location where the step first appears, relative to its feature directory
     */
    public record UndefinedStep(String text, SourceLocation location) {

        public UndefinedStep {
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(location, "location");
        }
    }

    /**
     * A step of a feature file that Cucumber cannot run, because it would not know which of
     * several step definitions to call.
     *
     * @param text        step text without its keyword, outline placeholders replaced by their values
     * @param location    where the step first appears, relative to its feature directory
     * @param definitions the definitions that match it, one per step text, in catalog order
     */
    public record AmbiguousStep(String text, SourceLocation location, List<StepDefinition> definitions) {

        public AmbiguousStep {
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(location, "location");
            definitions = List.copyOf(definitions);
        }
    }

    /** For callers that do not need usage: nothing to accuse, nothing to report. */
    public static final StepUsage NOT_REQUESTED = new StepUsage(List.of(), List.of(), List.of(), List.of(), "");

    public StepUsage {
        stepUses = List.copyOf(stepUses);
        undefinedSteps = List.copyOf(undefinedSteps);
        ambiguousSteps = List.copyOf(ambiguousSteps);
        problems = List.copyOf(problems);
        Objects.requireNonNull(notAnalyzedReason, "notAnalyzedReason");
    }

    /** Step definitions that no feature file uses, in catalog order. */
    public List<StepDefinition> unusedSteps() {
        return stepUses.stream().filter(uses -> uses.locations().isEmpty()).map(StepUses::step).toList();
    }

    /**
     * Where {@code step} is used: empty when usage was not analyzed, or when the expression of
     * {@code step} cannot be matched.
     */
    public Optional<List<SourceLocation>> usesOf(StepDefinition step) {
        return stepUses.stream().filter(uses -> uses.step().equals(step)).findFirst().map(StepUses::locations);
    }

    static StepUsage notAnalyzed(String reason, List<Problem> problems) {
        return new StepUsage(List.of(), List.of(), List.of(), problems, reason);
    }
}