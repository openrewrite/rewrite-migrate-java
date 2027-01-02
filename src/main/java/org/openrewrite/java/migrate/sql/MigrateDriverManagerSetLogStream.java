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
package org.openrewrite.java.migrate.sql;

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

public class MigrateDriverManagerSetLogStream extends Recipe {
    private static final MethodMatcher METHOD_MATCHER = new MethodMatcher("java.sql.DriverManager setLogStream(java.io.PrintStream)");

    @Getter
    final String displayName = "Use `DriverManager#setLogWriter(java.io.PrintWriter)`";

    @Getter
    final String description = "Use `DriverManager#setLogWriter(java.io.PrintWriter)` instead of the deprecated `DriverManager#setLogStream(java.io.PrintStream)` in Java 1.2 or higher.";

    @Getter
    final Set<String> tags = singleton( "deprecated" );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(METHOD_MATCHER), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (METHOD_MATCHER.matches(m)) {
                    m = m.withName(m.getName().withSimpleName("setLogWriter"));
                    if (J.Literal.isLiteralValue(withoutCasts(m.getArguments().get(0)), null)) {
                        // Turns logging off, while `new PrintWriter(null)` is ambiguous
                        return JavaTemplate.apply("null", updateCursor(m), m.getCoordinates().replaceArguments());
                    }
                    m = JavaTemplate.apply( "new java.io.PrintWriter(#{any(java.io.PrintStream)})", updateCursor( m ), m.getCoordinates().replaceArguments(), m.getArguments().get( 0 ) );
                }
                return m;
            }

            private Expression withoutCasts(Expression expression) {
                Expression unwrapped = expression.unwrap();
                return unwrapped instanceof J.TypeCast ? withoutCasts(((J.TypeCast) unwrapped).getExpression()) : unwrapped;
            }
        });
    }
}
