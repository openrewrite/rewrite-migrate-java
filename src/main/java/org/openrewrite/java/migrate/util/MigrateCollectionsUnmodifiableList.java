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
import lombok.Getter;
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
import org.openrewrite.staticanalysis.groovy.GroovyFileChecker;
import org.openrewrite.staticanalysis.kotlin.KotlinFileChecker;

import static java.util.Collections.nCopies;

public class MigrateCollectionsUnmodifiableList extends Recipe {
    private static final MethodMatcher UNMODIFIABLE_LIST = new MethodMatcher("java.util.Collections unmodifiableList(java.util.List)");
    private static final MethodMatcher ARRAYS_AS_LIST = new MethodMatcher("java.util.Arrays asList(..)");

    @Getter
    final String displayName = "Prefer `List.of(..)`";

    @Getter
    final String description = "Prefer `List.of(..)` instead of using `Collections.unmodifiableList(Arrays.asList(..))` in Java 9 or higher.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> check = Preconditions.and(new UsesJavaVersion<>(9),
                new UsesMethod<>(UNMODIFIABLE_LIST),
                Preconditions.not(new KotlinFileChecker<>()),
                Preconditions.not(new GroovyFileChecker<>()));
        return Preconditions.check(check, new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (UNMODIFIABLE_LIST.matches(method)) {
                    if (m.getArguments().get(0) instanceof J.MethodInvocation) {
                        if (ARRAYS_AS_LIST.matches((J.MethodInvocation) m.getArguments().get(0)) &&
                            canHold(((J.MethodInvocation) m.getArguments().get(0)).getArguments())) {
                            J.MethodInvocation arraysInvocation = (J.MethodInvocation) m.getArguments().get(0);
                            maybeRemoveImport("java.util.Collections");
                            maybeRemoveImport("java.util.Arrays");
                            maybeAddImport("java.util.List");

                            Object[] elements = arraysInvocation.getArguments().stream()
                                    .filter(arg -> !(arg instanceof J.Empty))
                                    .toArray();
                            J.MethodInvocation listOf = JavaTemplate.builder("List.of(" + String.join(", ", nCopies(elements.length, "#{any()}")) + ")")
                                    .imports("java.util.List")
                                    .build()
                                    .apply(updateCursor(m), m.getCoordinates().replace(), elements);

                            // Replace the arguments while preserving their original formatting, comments, and padding
                            return listOf.getPadding().withArguments(arraysInvocation.getPadding().getArguments())
                                    .getPadding().withTypeParameters(m.getTypeParameters() == null ?
                                            arraysInvocation.getPadding().getTypeParameters() : m.getPadding().getTypeParameters());
                        }
                    }
                }
                return m;
            }

            /**
             * {@code List.of(..)} rejects null. The list around an array also shows later changes of the array.
             */
            private boolean canHold(List<Expression> elements) {
                return elements.stream().noneMatch(e -> J.Literal.isLiteralValue(e, null)) &&
                        !(elements.size() == 1 && elements.get(0).getType() instanceof JavaType.Array &&
                                !(((JavaType.Array) elements.get(0).getType()).getElemType() instanceof JavaType.Primitive));
            }
        });
    }
}
