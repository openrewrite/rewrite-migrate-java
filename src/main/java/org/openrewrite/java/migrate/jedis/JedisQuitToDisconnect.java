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
package org.openrewrite.java.migrate.jedis;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

public class JedisQuitToDisconnect extends Recipe {

    private static final MethodMatcher QUIT = new MethodMatcher("redis.clients.jedis..* quit()");

    @Getter
    final String displayName = "Replace Jedis `quit()` with `disconnect()`";

    @Getter
    final String description = "Jedis 5.0 removed `quit()`, which sent `QUIT` and then closed the socket. " +
            "`disconnect()` closes the socket, which the server treats the same. Only calls whose reply is " +
            "not used are changed.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(QUIT), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (!QUIT.matches(m) || !isStatement(getCursor().getParentTreeCursor().getValue())) {
                    return m;
                }
                JavaType.Method type = m.getMethodType();
                if (type != null) {
                    m = m.withMethodType(type.withName("disconnect").withReturnType(JavaType.Primitive.Void));
                }
                return m.withName(m.getName().withSimpleName("disconnect").withType(m.getMethodType()));
            }
        });
    }

    private static boolean isStatement(Object parent) {
        return parent instanceof J.Block || parent instanceof J.Case || parent instanceof J.If ||
               parent instanceof J.If.Else || parent instanceof J.WhileLoop || parent instanceof J.DoWhileLoop ||
               parent instanceof J.ForLoop || parent instanceof J.ForEachLoop || parent instanceof J.Label;
    }
}
