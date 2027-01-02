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
package org.openrewrite.java.migrate.logging;

import java.util.Set;
import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import static java.util.Collections.singleton;

public class MigrateLoggerLogrbToUseResourceBundle extends Recipe {
    private static final MethodMatcher MATCHER = new MethodMatcher("java.util.logging.Logger logrb(java.util.logging.Level, String, String, String, String, ..)");

    @Getter
    final String displayName = "Use `Logger#logrb(.., ResourceBundle bundleName, ..)`";

    @Getter
    final String description = "Use `Logger#logrb(.., ResourceBundle bundleName, ..)` instead of the deprecated `java.util.logging.Logger#logrb(.., String bundleName, ..)` in Java 8 or higher.";

    @Getter
    final Set<String> tags = singleton( "deprecated" );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(MATCHER), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = method;
                if (MATCHER.matches(m)) {
                    // `logrb` takes null for no bundle, and `ResourceBundle.getBundle` rejects it
                    boolean noBundle = isNull(m.getArguments().get(3));
                    m = JavaTemplate.builder("#{any(java.util.logging.Level)}, #{any(String)}, #{any(String)}, " +
                                    (noBundle ? "(ResourceBundle) null" : "ResourceBundle.getBundle(#{any(String)})") +
                                    ", #{any(String)}" + (m.getArguments().size() == 6 ? ", #{any()}" : ""))
                            .contextSensitive()
                            .imports("java.util.ResourceBundle")
                            .build().apply(
                                    getCursor(),
                                    m.getCoordinates().replaceArguments(),
                                    ListUtils.map(m.getArguments(), (i, argument) -> noBundle && i == 3 ? null : argument).toArray()
                            );
                    maybeAddImport("java.util.ResourceBundle");
                }
                return super.visitMethodInvocation(m, ctx);
            }

            private boolean isNull(Expression argument) {
                Expression unwrapped = argument.unwrap();
                return J.Literal.isLiteralValue(unwrapped, null) ||
                        unwrapped instanceof J.TypeCast && isNull(((J.TypeCast) unwrapped).getExpression());
            }
        });
    }
}
