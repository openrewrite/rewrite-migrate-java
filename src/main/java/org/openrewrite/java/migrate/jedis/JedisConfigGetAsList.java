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
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.VariableNameUtils;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

public class JedisConfigGetAsList extends Recipe {

    private static final MethodMatcher CONFIG_GET = new MethodMatcher("redis.clients.jedis..* configGet(..)", true);

    @Getter
    final String displayName = "Read the Jedis `configGet` reply as a list of names and values";

    @Getter
    final String description = "Jedis 5.0 returns the parameters `CONFIG GET` matched as a `Map` of names to values, " +
            "where earlier versions returned a `List` that alternated names and values. The `Map` is flattened " +
            "into the `List` the code reads, so indexes and loops over the pairs keep working.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(CONFIG_GET), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J j = super.visitMethodInvocation(method, ctx);
                if (!(j instanceof J.MethodInvocation)) {
                    return j;
                }
                J.MethodInvocation m = (J.MethodInvocation) j;
                JavaType.Method type = m.getMethodType();
                if (!CONFIG_GET.matches(m) || type == null || !TypeUtils.isOfClassType(type.getReturnType(), "java.util.List") ||
                    m.getArguments().size() != 1 || isFlattened()) {
                    return m;
                }
                String element = isBinary(type) ? "byte[]" : "String";
                String entry = VariableNameUtils.generateVariableName("entry", getCursor(), VariableNameUtils.GenerationStrategy.INCREMENT_NUMBER);
                maybeAddImport("java.util.stream.Collectors");
                maybeAddImport("java.util.stream.Stream");
                return JavaTemplate.builder("#{any(java.util.Map<" + element + ", " + element + ">)}.entrySet().stream()" +
                                ".flatMap(" + entry + " -> Stream.of(" + entry + ".getKey(), " + entry + ".getValue()))" +
                                ".collect(Collectors.toList())")
                        .imports("java.util.stream.Collectors", "java.util.stream.Stream")
                        .javaParser(JavaParser.fromJavaVersion())
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), m);
            }

            private boolean isFlattened() {
                // The Jedis 3 type of the call is unchanged, so a call already flattened is recognized by its parent
                Object parent = getCursor().getParentTreeCursor().getValue();
                return parent instanceof J.MethodInvocation && "entrySet".equals(((J.MethodInvocation) parent).getSimpleName());
            }
        });
    }

    private static boolean isBinary(JavaType.Method type) {
        return !type.getParameterTypes().isEmpty() && type.getParameterTypes().get(0) instanceof JavaType.Array;
    }
}
