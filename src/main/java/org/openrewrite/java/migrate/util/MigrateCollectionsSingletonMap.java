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
import org.openrewrite.staticanalysis.groovy.GroovyFileChecker;
import org.openrewrite.staticanalysis.kotlin.KotlinFileChecker;

public class MigrateCollectionsSingletonMap extends Recipe {
    private static final MethodMatcher SINGLETON_MAP = new MethodMatcher("java.util.Collections singletonMap(..)");

    @Getter
    final String displayName = "Prefer `Map.of(..)`";

    @Getter
    final String description = "Prefer `Map.of(..)` instead of using `Collections.singletonMap()` in Java 9 or higher. " +
            "Note that the resulting `Map` is not behaviorally equivalent: `Map.of(..)` throws `NullPointerException` when probed with `containsKey(null)`, `containsValue(null)`, or `get(null)`, " +
            "whereas `Collections.singletonMap(..)` returns `false`/`null`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.and(
                new UsesJavaVersion<>(9),
                new UsesMethod<>(SINGLETON_MAP),
                Preconditions.not(new KotlinFileChecker<>()),
                Preconditions.not(new GroovyFileChecker<>())), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (SINGLETON_MAP.matches(method) && isNotLiteralNull(m)) {
                    maybeRemoveImport("java.util.Collections");
                    maybeAddImport("java.util.Map");
                    StringJoiner mapOf = new StringJoiner(", ", "Map.of(", ")");
                    List<Expression> args = m.getArguments();
                    args.forEach(o -> mapOf.add("#{any()}"));

                    J.MethodInvocation result = JavaTemplate.builder(mapOf.toString())
                            .imports("java.util.Map")
                            .build()
                            .apply(
                                    updateCursor(m),
                                    m.getCoordinates().replace(),
                                    m.getArguments().toArray());
                    return result.getPadding().withTypeParameters(m.getPadding().getTypeParameters());
                }

                return m;
            }

            private boolean isNotLiteralNull(J.MethodInvocation m) {
                return !(J.Literal.isLiteralValue(m.getArguments().get(0), null) ||
                         J.Literal.isLiteralValue(m.getArguments().get(1), null));
            }
        });
    }
}
