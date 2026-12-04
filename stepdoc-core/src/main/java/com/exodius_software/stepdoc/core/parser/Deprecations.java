package com.exodius_software.stepdoc.core.parser;

import java.util.Optional;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithJavadoc;

import com.exodius_software.stepdoc.core.model.Deprecation;

/**
 * Tells whether a step is deprecated, from {@code @Deprecated} or a Javadoc {@code @deprecated}
 * tag on its method, or else on a class that encloses it. Read from the syntax tree only, like
 * everything else: {@code @Deprecated} is trusted by name, unless the file imports another type
 * of that name.
 */
final class Deprecations {

    private static final String SIMPLE_NAME = "Deprecated";
    private static final String QUALIFIED_NAME = "java.lang.Deprecated";

    private final boolean simpleNameIsJavaLang;
    private final StringConstants constants;

    private Deprecations(boolean simpleNameIsJavaLang, StringConstants constants) {
        this.simpleNameIsJavaLang = simpleNameIsJavaLang;
        this.constants = constants;
    }

    static Deprecations of(CompilationUnit unit, StringConstants constants) {
        boolean importsAnotherDeprecated = unit.getImports().stream()
                .filter(declaration -> !declaration.isStatic() && !declaration.isAsterisk())
                .map(ImportDeclaration::getNameAsString)
                .anyMatch(name -> name.endsWith("." + SIMPLE_NAME) && !name.equals(QUALIFIED_NAME));
        return new Deprecations(!importsAnotherDeprecated, constants);
    }

    /** The deprecation of the method, or else of the nearest enclosing class that has one. */
    Optional<Deprecation> of(BodyDeclaration<?> method) {
        return own(method).or(() -> ofEnclosingTypes(method));
    }

    /** The deprecation of the nearest class around {@code node} that has one: all for a lambda step. */
    Optional<Deprecation> ofEnclosingTypes(Node node) {
        Optional<Node> parent = node.getParentNode();
        while (parent.isPresent()) {
            if (parent.get() instanceof TypeDeclaration<?> type) {
                Optional<Deprecation> deprecation = own(type);
                if (deprecation.isPresent()) {
                    return deprecation;
                }
            }
            parent = parent.get().getParentNode();
        }
        return Optional.empty();
    }

    private Optional<Deprecation> own(BodyDeclaration<?> declaration) {
        Optional<AnnotationExpr> annotation = declaration.getAnnotations().stream()
                .filter(this::isDeprecated)
                .findFirst();
        Optional<String> tag = declaration instanceof NodeWithJavadoc<?> documented
                ? documented.getJavadoc().flatMap(JavadocReader::deprecatedTag)
                : Optional.empty();
        if (annotation.isEmpty() && tag.isEmpty()) {
            return Optional.empty();
        }
        String since = annotation.flatMap(a -> AnnotationValues.member(a, "since"))
                .flatMap(constants::valueOf)
                .orElse("");
        boolean forRemoval = annotation.flatMap(a -> AnnotationValues.member(a, "forRemoval"))
                .filter(BooleanLiteralExpr.class::isInstance)
                .map(value -> ((BooleanLiteralExpr) value).getValue())
                .orElse(false);
        return Optional.of(new Deprecation(tag.orElse(""), since, forRemoval));
    }

    private boolean isDeprecated(AnnotationExpr annotation) {
        String name = annotation.getNameAsString();
        return name.equals(QUALIFIED_NAME) || (name.equals(SIMPLE_NAME) && simpleNameIsJavaLang);
    }
}
