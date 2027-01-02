/*
 * Copyright 2024 the original author or authors.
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

import java.util.List;
import java.util.StringJoiner;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JContainer;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.staticanalysis.groovy.GroovyFileChecker;
import org.openrewrite.staticanalysis.kotlin.KotlinFileChecker;

public class MigrateCollectionsUnmodifiableSet extends Recipe {
    private static final MethodMatcher UNMODIFIABLE_SET = new MethodMatcher("java.util.Collections unmodifiableSet(java.util.Set)");
    private static final MethodMatcher ARRAYS_AS_LIST = new MethodMatcher("java.util.Arrays asList(..)");

    @Getter
    final String displayName = "Prefer `Set.of(..)`";

    @Getter
    final String description = "Prefer `Set.of(..)` instead of using `Collections.unmodifiableSet(new HashSet<>(Arrays.asList(..)))` in Java 9 or higher.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> check = Preconditions.and(new UsesJavaVersion<>(9),
                new UsesMethod<>(UNMODIFIABLE_SET),
                Preconditions.not(new KotlinFileChecker<>()),
                Preconditions.not(new GroovyFileChecker<>()));
        return Preconditions.check(check, new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (UNMODIFIABLE_SET.matches(method)) {
                    if (m.getArguments().get(0) instanceof J.NewClass) {
                        J.NewClass newSet = (J.NewClass) m.getArguments().get(0);
                        if (newSet.getArguments().get(0) instanceof J.MethodInvocation) {
                            if (ARRAYS_AS_LIST.matches(newSet.getArguments().get(0)) &&
                                newSet.getBody() == null && TypeUtils.isOfClassType(newSet.getType(), "java.util.HashSet") &&
                                canHold(((J.MethodInvocation) newSet.getArguments().get(0)).getArguments())) {
                                maybeRemoveImport("java.util.Collections");
                                maybeRemoveImport("java.util.Arrays");
                                maybeAddImport("java.util.Set");
                                StringJoiner setOf = new StringJoiner(", ", "Set.of(", ")");
                                J.MethodInvocation asList = (J.MethodInvocation) newSet.getArguments().get(0);
                                List<Expression> args = asList.getArguments();
                                args.forEach(o -> setOf.add("#{any()}"));

                                J.MethodInvocation result = JavaTemplate.builder(setOf.toString())
                                        .imports("java.util.Set")
                                        .build()
                                        .apply(updateCursor(m), m.getCoordinates().replace(), args.toArray());
                                return result.getPadding().withTypeParameters(typeArguments(m, newSet, asList));
                            }
                        }
                    }
                }
                return m;
            }

            /**
             * {@code Set.of(..)} rejects null and an element that it holds already.
             */
            private boolean canHold(List<Expression> elements) {
                for (int i = 0; i < elements.size(); i++) {
                    Expression element = elements.get(i);
                    if (J.Literal.isLiteralValue(element, null) || element.getType() instanceof JavaType.Array ||
                            elements.subList(0, i).stream().anyMatch(e -> SemanticallyEqual.areEqual(e, element))) {
                        return false;
                    }
                }
                return true;
            }

            private @Nullable JContainer<Expression> typeArguments(J.MethodInvocation unmodifiableSet, J.NewClass newSet, J.MethodInvocation asList) {
                if (unmodifiableSet.getTypeParameters() != null) {
                    return unmodifiableSet.getPadding().getTypeParameters();
                }
                if (newSet.getClazz() instanceof J.ParameterizedType) {
                    J.ParameterizedType clazz = (J.ParameterizedType) newSet.getClazz();
                    if (clazz.getTypeParameters() != null && clazz.getTypeParameters().stream().noneMatch(J.Empty.class::isInstance)) {
                        return clazz.getPadding().getTypeParameters();
                    }
                }
                return asList.getPadding().getTypeParameters();
            }
        });
    }
}
