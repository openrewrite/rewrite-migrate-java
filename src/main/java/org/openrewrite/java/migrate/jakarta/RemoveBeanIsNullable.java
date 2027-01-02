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
package org.openrewrite.java.migrate.jakarta;

import lombok.Getter;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.marker.Markers;
import org.openrewrite.staticanalysis.RemoveUnusedLocalVariables;
import org.openrewrite.staticanalysis.SimplifyConstantIfBranchExecution;

import static org.openrewrite.Tree.randomId;

public class RemoveBeanIsNullable extends Recipe {
    @Getter
    final String displayName = "Remove `Bean.isNullable()`";

    @Getter
    final String description = "`Bean.isNullable()` was deprecated in CDI 1.1, after which implementations should always return `false`, " +
            "and was removed in CDI 4.0. " +
            "Replace calls with `false` and simplify the resulting conditionals.";

    private static final String BEAN = "jakarta.enterprise.inject.spi.Bean";
    private static final MethodMatcher BEAN_ISNULLABLE = new MethodMatcher(BEAN + " isNullable()", false);
    private static final String REMOVED_IS_NULLABLE = RemoveBeanIsNullable.class.getName() + ".removedIsNullable";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(BEAN_ISNULLABLE), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J m = super.visitMethodDeclaration(method, ctx);
                if (Boolean.TRUE.equals(getCursor().getMessage(REMOVED_IS_NULLABLE))) {
                    // clean up leftover conditions and remove unused variables, but only where a call was removed
                    Cursor parent = getCursor().getParentOrThrow();
                    m = (J) new SimplifyConstantIfBranchExecution().getVisitor().visitNonNull(m, ctx, parent);
                    m = (J) new RemoveUnusedLocalVariables(null, BEAN, null).getVisitor().visitNonNull(m, ctx, parent);
                }
                return m;
            }

            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                if (BEAN_ISNULLABLE.matches(method)) {
                    getCursor().putMessageOnFirstEnclosing(J.MethodDeclaration.class, REMOVED_IS_NULLABLE, true);
                    return new J.Literal(randomId(), method.getPrefix(), Markers.EMPTY, Boolean.FALSE, "false", null, JavaType.Primitive.Boolean);
                }
                return super.visitMethodInvocation(method, ctx);
            }
        });
    }
}
