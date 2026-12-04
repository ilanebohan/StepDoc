package com.exodius_software.stepdoc.core.render;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.exodius_software.stepdoc.core.model.Deprecation;
import com.exodius_software.stepdoc.core.model.ExpressionSyntax;
import com.exodius_software.stepdoc.core.model.Problem;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepDefinition;
import com.exodius_software.stepdoc.core.model.StepKind;
import com.exodius_software.stepdoc.core.model.StepParameter;
import com.exodius_software.stepdoc.core.usage.StepUsage;
import com.exodius_software.stepdoc.core.usage.StepUsage.StepUses;

/** Builders for renderer tests, so each test only shows the values it is about. */
final class TestSteps {

    private TestSteps() {
    }

    static StepDefinition step(StepKind kind, String expression, String declaringClass, int line) {
        return step(kind, expression, "", declaringClass, line);
    }

    static StepDefinition step(StepKind kind, String expression, String description, String declaringClass,
                               int line, StepParameter... parameters) {
        String keyword = kind.name().charAt(0) + kind.name().substring(1).toLowerCase(Locale.ROOT);
        String file = "steps/" + declaringClass.substring(declaringClass.lastIndexOf('.') + 1) + ".java";
        return new StepDefinition(keyword, kind, expression, ExpressionSyntax.CUCUMBER_EXPRESSION, description,
                List.of(parameters), declaringClass, "step" + line, new SourceLocation(file, line));
    }

    static StepParameter expressionParameter(String name, String javaType, String expressionType,
                                             String description, String... examples) {
        return new StepParameter(name, javaType, StepParameter.Source.EXPRESSION, expressionType, description,
                List.of(examples));
    }

    static StepParameter dataTable(String name) {
        return new StepParameter(name, "DataTable", StepParameter.Source.DATA_TABLE, "", "", List.of());
    }

    static StepCatalog catalog(StepDefinition... steps) {
        return new StepCatalog(List.of(steps), List.of());
    }

    static StepCatalog catalogWithProblem(String file, int line, String message, StepDefinition... steps) {
        return new StepCatalog(List.of(steps), List.of(new Problem(new SourceLocation(file, line), message)));
    }

    /** The same step, deprecated. */
    static StepDefinition deprecated(StepDefinition step, String reason, String since, boolean forRemoval) {
        return new StepDefinition(step.keyword(), step.kind(), step.expression(), step.syntax(), step.description(),
                step.parameters(), step.declaringClass(), step.methodName(), step.location(),
                Optional.of(new Deprecation(reason, since, forRemoval)));
    }

    /** Where the feature files use one step. */
    static StepUses uses(StepDefinition step, SourceLocation... locations) {
        return new StepUses(step, List.of(locations));
    }

    /** Usage as read from feature files that could all be parsed. */
    static StepUsage usage(StepUses... uses) {
        return new StepUsage(List.of(uses), List.of(), List.of(), List.of(), "");
    }
}
