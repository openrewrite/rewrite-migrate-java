/*
 * Copyright 2027 the original author or authors.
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
package org.openrewrite.java.migrate;

import lombok.Getter;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;

public class ReplaceGetSecurityManagerWithNull extends Recipe {
    private static final MethodMatcher GET_SECURITY_MANAGER = new MethodMatcher("java.lang.System getSecurityManager()");

    @Getter
    final String displayName = "Replace `System.getSecurityManager()` with `null` where its type is not needed";

    @Getter
    final String description = "Replaces a call that is compared, assigned to a variable of a declared type or returned from a method. " +
            "Elsewhere, `null` has no type: `null.checkExit(0)` and `var s = null` do not compile, and an argument `null` can " +
            "select another overload.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(GET_SECURITY_MANAGER), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J j = super.visitMethodInvocation(method, ctx);
                if (GET_SECURITY_MANAGER.matches(method) && isTypeNotNeeded()) {
                    return JavaTemplate.apply("null", getCursor(), method.getCoordinates().replace());
                }
                return j;
            }

            private boolean isTypeNotNeeded() {
                Cursor inner = getCursor();
                Cursor outer = inner.getParentTreeCursor();
                while (outer.getValue() instanceof J.Parentheses) {
                    inner = outer;
                    outer = outer.getParentTreeCursor();
                }
                Object parent = outer.getValue();
                if (parent instanceof J.Binary) {
                    J.Binary.Type operator = ((J.Binary) parent).getOperator();
                    return operator == J.Binary.Type.Equal || operator == J.Binary.Type.NotEqual;
                }
                if (parent instanceof J.Assignment) {
                    return ((J.Assignment) parent).getAssignment().isScope(inner.getValue());
                }
                if (parent instanceof J.VariableDeclarations.NamedVariable) {
                    J.VariableDeclarations declaration = outer.getParentTreeCursor().getValue();
                    return declaration.getTypeExpression() != null && !isVar(declaration);
                }
                if (parent instanceof J.Return) {
                    return outer.dropParentUntil(c -> c instanceof J.Lambda || c instanceof J.MethodDeclaration ||
                                                      c == Cursor.ROOT_VALUE).getValue() instanceof J.MethodDeclaration;
                }
                return false;
            }

            private boolean isVar(J.VariableDeclarations declaration) {
                return declaration.getTypeExpression() instanceof J.Identifier &&
                       "var".equals(((J.Identifier) declaration.getTypeExpression()).getSimpleName());
            }
        });
    }
}
