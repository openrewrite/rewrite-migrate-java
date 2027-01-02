/*
 * Copyright 2025 the original author or authors.
 * <p>
 * Licensed under the Moderne Source Available License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://docs.moderne.io/licensing/moderne-source-available-license
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.java.migrate.lang;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.staticanalysis.groovy.GroovyFileChecker;
import org.openrewrite.staticanalysis.kotlin.KotlinFileChecker;

import static java.util.Collections.singletonList;

@EqualsAndHashCode(callSuper = false)
@Value
public class SwitchCaseEnumGuardToLabel extends Recipe {
    String displayName = "Use switch cases labels for enums";

    String description = "Use switch case labels when a guard is checking equality with an enum.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> preconditions = Preconditions.and(
                new UsesJavaVersion<>(21),
                Preconditions.not(new KotlinFileChecker<>()),
                Preconditions.not(new GroovyFileChecker<>())
        );

        return Preconditions.check(preconditions, new JavaIsoVisitor<ExecutionContext>() {

            @Override
            public J.Case visitCase(J.Case case_, ExecutionContext ctx) {
                J.Case visitedCase = super.visitCase(case_, ctx);

                J.VariableDeclarations.NamedVariable label = getCreatedLabelVariable(visitedCase);
                if (label == null) {
                    return visitedCase;
                }

                JavaType type = label.getType();
                if (type instanceof JavaType.Class && ((JavaType.Class) type).getKind() == JavaType.FullyQualified.Kind.Enum) {
                    Expression guardedEnum = getGuardedEnum(visitedCase, label);
                    if (guardedEnum != null && !isInAnotherCase(guardedEnum, case_)) {
                        JavaVisitor<ExecutionContext> toEnumValue = enumReferencesToEnumValue(label.getVariableType(), guardedEnum);
                        J modifiedBody = toEnumValue.visit(visitedCase.getBody(), ctx);
                        maybeRemoveImport(((JavaType.Class) type).getFullyQualifiedName());
                        return visitedCase.withGuard(null)
                                .withCaseLabels(singletonList(guardedEnum.withPrefix(visitedCase.getCaseLabels().get(0).getPrefix())))
                                .withStatements(ListUtils.map(visitedCase.getStatements(), s -> (Statement) toEnumValue.visit(s, ctx)))
                                .withBody(modifiedBody);
                    }
                }
                return visitedCase;
            }

            private J.VariableDeclarations.@Nullable NamedVariable getCreatedLabelVariable(J.Case case_) {
                if (case_.getCaseLabels().size() != 1 || !(case_.getCaseLabels().get(0) instanceof J.VariableDeclarations)) {
                    return null;
                }
                J.VariableDeclarations decl = (J.VariableDeclarations) case_.getCaseLabels().get(0);
                if (decl.getVariables().size() != 1) {
                    return null;
                }
                return decl.getVariables().get(0);
            }

            private @Nullable Expression getGuardedEnum(J.Case case_, J.VariableDeclarations.NamedVariable label) {
                Expression guard = case_.getGuard();
                if (guard == null) {
                    return null;
                }
                Expression select = null;
                Expression equalTo = null;
                if (guard instanceof J.MethodInvocation) {
                    J.MethodInvocation methodGuard = (J.MethodInvocation) guard;
                    if ("equals".equals(methodGuard.getSimpleName()) && methodGuard.getArguments().size() == 1) {
                        select = methodGuard.getSelect();
                        equalTo = methodGuard.getArguments().get(0);
                    }
                } else if (guard instanceof J.Binary) {
                    J.Binary binaryGuard = (J.Binary) guard;
                    if (J.Binary.Type.Equal == binaryGuard.getOperator()) {
                        select = binaryGuard.getLeft();
                        equalTo = binaryGuard.getRight();
                    }
                }
                if (isEnumConstant(select) && equalTo instanceof J.Identifier && label.getName().getSimpleName().equals(((J.Identifier) equalTo).getSimpleName())) {
                    return select;
                }
                if (isEnumConstant(equalTo) && select instanceof J.Identifier && label.getName().getSimpleName().equals(((J.Identifier) select).getSimpleName())) {
                    return equalTo;
                }
                return null;
            }

            /**
             * A switch can't have the same constant in two labels.
             */
            private boolean isInAnotherCase(Expression enumConstant, J.Case case_) {
                for (Statement statement : getCursor().getParentTreeCursor().<J.Block>getValue().getStatements()) {
                    J.Case other = (J.Case) statement;
                    if (other.isScope(case_)) {
                        continue;
                    }
                    J.VariableDeclarations.NamedVariable label = getCreatedLabelVariable(other);
                    if (isSameConstant(enumConstant, label == null ? null : getGuardedEnum(other, label)) ||
                            other.getCaseLabels().stream().anyMatch(l -> isSameConstant(enumConstant, l))) {
                        return true;
                    }
                }
                return false;
            }

            private boolean isSameConstant(Expression enumConstant, @Nullable J other) {
                return other instanceof Expression && TypeUtils.isOfType(enumConstant.getType(), ((Expression) other).getType()) &&
                        constantName(enumConstant).equals(constantName((Expression) other));
            }

            private @Nullable String constantName(Expression expression) {
                return expression instanceof J.FieldAccess ? ((J.FieldAccess) expression).getSimpleName() :
                        expression instanceof J.Identifier ? ((J.Identifier) expression).getSimpleName() : null;
            }

            private boolean isEnumConstant(@Nullable Expression expression) {
                JavaType.Variable field = expression instanceof J.FieldAccess ? ((J.FieldAccess) expression).getName().getFieldType() :
                        expression instanceof J.Identifier ? ((J.Identifier) expression).getFieldType() : null;
                return field != null && field.hasFlags(Flag.Enum);
            }

            private JavaVisitor<ExecutionContext> enumReferencesToEnumValue(JavaType.@Nullable Variable variable, Expression enumReference) {
                return new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
                        // The name after the dot is a member, never the variable of the case label
                        return fieldAccess.withTarget((Expression) visitNonNull(fieldAccess.getTarget(), ctx));
                    }

                    @Override
                    public J visitIdentifier(J.Identifier ident, ExecutionContext ctx) {
                        J.Identifier identifier = (J.Identifier) super.visitIdentifier(ident, ctx);
                        if (variable != null && TypeUtils.isOfType(variable, identifier.getFieldType())) {
                            return enumReference.withPrefix(identifier.getPrefix());
                        }
                        return identifier;
                    }
                };
            }
        });
    }
}
