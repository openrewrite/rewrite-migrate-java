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
package org.openrewrite.java.migrate.guava;

import java.util.Set;
import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import static java.util.Collections.singleton;

public class NoGuavaFunctionsCompose extends Recipe {
    private static final MethodMatcher FUNCTIONS_COMPOSE = new MethodMatcher("com.google.common.base.Functions compose(com.google.common.base.Function, com.google.common.base.Function)");
    private static final MethodMatcher FUNCTIONS_IDENTITY = new MethodMatcher("*..* identity()");

    @Getter
    final String displayName = "Prefer `Function.compose(Function)`";

    @Getter
    final String description = "Prefer `Function.compose(Function)` over `Functions.compose(Function, Function)`.";

    @Getter
    final Set<String> tags = singleton( "guava" );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new UsesMethod<>(FUNCTIONS_COMPOSE),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        if (!FUNCTIONS_COMPOSE.matches(m)) {
                            return m;
                        }
                        Expression outer = m.getArguments().get(0);
                        Expression inner = m.getArguments().get(1);
                        boolean composeOnOuter = canBeReceiver(outer);
                        if (!composeOnOuter && !canBeReceiver(inner)) {
                            return m;
                        }
                        maybeRemoveImport("com.google.common.base.Function");
                        maybeRemoveImport("com.google.common.base.Functions");
                        maybeAddImport("java.util.function.Function");

                        return JavaTemplate.apply(
                                "#{any(java.util.function.Function)}." + (composeOnOuter ? "compose" : "andThen") + "(#{any(java.util.function.Function)})",
                                updateCursor(m),
                                m.getCoordinates().replace(),
                                composeOnOuter ? outer : inner,
                                composeOnOuter ? inner : outer);
                    }

                    /**
                     * A lambda, a method reference and {@code Functions.identity()} take their type from the
                     * parameter they are passed to, which a receiver does not have.
                     */
                    private boolean canBeReceiver(Expression function) {
                        Expression unwrapped = function.unwrap();
                        if (unwrapped instanceof J.Ternary) {
                            return canBeReceiver(((J.Ternary) unwrapped).getTruePart()) &&
                                    canBeReceiver(((J.Ternary) unwrapped).getFalsePart());
                        }
                        return !(unwrapped instanceof J.Lambda || unwrapped instanceof J.MemberReference ||
                                FUNCTIONS_IDENTITY.matches(unwrapped) && ((J.MethodInvocation) unwrapped).getTypeParameters() == null);
                    }
                }
        );
    }
}
