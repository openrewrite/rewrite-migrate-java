/*
 * Copyright 2026 the original author or authors.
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
package org.openrewrite.java.migrate.util;

import java.time.Duration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import lombok.Getter;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;

public class UsePredicateNot extends Recipe {

    private static final String PREDICATE_FQN = "java.util.function.Predicate";
    private static final MethodMatcher PREDICATE_NEGATE = new MethodMatcher(PREDICATE_FQN + " negate()");

    @Getter
    final String displayName = "Prefer `Predicate.not(..)` over casting to `Predicate` and calling `negate()`";

    @Getter
    final String description = "Replace `((Predicate<T>) lambdaOrMethodRef).negate()` with `Predicate.not(lambdaOrMethodRef)` as of Java 11.";

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(new UsesJavaVersion<>(11), new UsesMethod<>(PREDICATE_NEGATE)),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                        if (!PREDICATE_NEGATE.matches(m) || m.getSelect() == null) {
                            return m;
                        }
                        Expression unwrapped = m.getSelect().unwrap();
                        if (!(unwrapped instanceof J.TypeCast)) {
                            return m;
                        }
                        J.TypeCast cast = (J.TypeCast) unwrapped;
                        if (!TypeUtils.isAssignableTo(PREDICATE_FQN, cast.getType())) {
                            return m;
                        }
                        Expression operand = cast.getExpression().unwrap();
                        if (operand instanceof J.Lambda) {
                            if (hasImplicitParameter((J.Lambda) operand) && !hasTargetType(method)) {
                                return m;
                            }
                        } else if (operand instanceof J.MemberReference) {
                            if (isOverloaded((J.MemberReference) operand) && !hasTargetType(method)) {
                                return m;
                            }
                        } else if (!TypeUtils.isAssignableTo(PREDICATE_FQN, operand.getType())) {
                            return m;
                        }
                        maybeAddImport(PREDICATE_FQN);
                        return JavaTemplate.builder("Predicate.not(#{any()})")
                                .imports(PREDICATE_FQN)
                                .build()
                                .apply(getCursor(), m.getCoordinates().replace(), cast.getExpression());
                    }

                    private boolean hasImplicitParameter(J.Lambda lambda) {
                        return lambda.getParameters().getParameters().stream().anyMatch(p ->
                                p instanceof J.VariableDeclarations && isInferred((J.VariableDeclarations) p));
                    }

                    private boolean isOverloaded(J.MemberReference reference) {
                        JavaType.FullyQualified type = TypeUtils.asFullyQualified(reference.getContaining().getType());
                        if (type == null) {
                            return true;
                        }
                        // An overridden method is visible once per declaring type, with the same parameters.
                        Set<String> signatures = new HashSet<>();
                        for (Iterator<JavaType.Method> it = type.getVisibleMethods(); it.hasNext(); ) {
                            JavaType.Method candidate = it.next();
                            if (candidate.getName().equals(reference.getReference().getSimpleName())) {
                                signatures.add(candidate.getParameterTypes().toString());
                            }
                        }
                        return signatures.size() != 1;
                    }

                    // `Predicate.not(s -> ..)` only knows the type of `s` from the type its result has to have.
                    private boolean hasTargetType(J.MethodInvocation method) {
                        Cursor parent = getCursor().getParentTreeCursor();
                        while (parent.getValue() instanceof J.Parentheses) {
                            parent = parent.getParentTreeCursor();
                        }
                        Object value = parent.getValue();
                        if (value instanceof J.MethodInvocation) {
                            Expression select = ((J.MethodInvocation) value).getSelect();
                            return select == null || !select.unwrap().getId().equals(method.getId());
                        }
                        if (value instanceof J.VariableDeclarations.NamedVariable) {
                            return !isInferred(parent.firstEnclosingOrThrow(J.VariableDeclarations.class));
                        }
                        return !(value instanceof J.TypeCast);
                    }

                    private boolean isInferred(J.VariableDeclarations declarations) {
                        TypeTree type = declarations.getTypeExpression();
                        return type == null || type instanceof J.Identifier && "var".equals(((J.Identifier) type).getSimpleName());
                    }
                }
        );
    }
}
