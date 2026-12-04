package com.exodius_software.stepdoc.core.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A documented step: one step annotation on one method. A method carrying several
 * step annotations produces several definitions sharing the same documentation.
 *
 * @param keyword        annotation simple name as written ({@code Given}, {@code When}...)
 * @param kind           keyword family, {@link StepKind#OTHER} when not recognised
 * @param expression     step pattern exactly as Cucumber receives it
 * @param syntax         how Cucumber interprets {@code expression}
 * @param description    what the step does, empty when undocumented
 * @param parameters     arguments of the method or lambda, in declaration order
 * @param declaringClass fully qualified name of the class declaring the step
 * @param methodName     Java method name, empty for a step written as a lambda
 * @param location       position of the step annotation, or of the call declaring a lambda step
 * @param deprecation    why the step should no longer be used, empty when it is not deprecated
 */
public record StepDefinition(
        String keyword,
        StepKind kind,
        String expression,
        ExpressionSyntax syntax,
        String description,
        List<StepParameter> parameters,
        String declaringClass,
        String methodName,
        SourceLocation location,
        Optional<Deprecation> deprecation) {

    public StepDefinition {
        Objects.requireNonNull(keyword, "keyword");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(expression, "expression");
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(description, "description");
        parameters = List.copyOf(parameters);
        Objects.requireNonNull(declaringClass, "declaringClass");
        Objects.requireNonNull(methodName, "methodName");
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(deprecation, "deprecation");
    }

    /** A step that is not deprecated. */
    public StepDefinition(String keyword, StepKind kind, String expression, ExpressionSyntax syntax,
                          String description, List<StepParameter> parameters, String declaringClass,
                          String methodName, SourceLocation location) {
        this(keyword, kind, expression, syntax, description, parameters, declaringClass, methodName, location,
                Optional.empty());
    }
}
