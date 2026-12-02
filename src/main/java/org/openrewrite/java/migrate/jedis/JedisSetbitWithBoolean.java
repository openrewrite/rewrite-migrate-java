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
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.Arrays;
import java.util.List;

public class JedisSetbitWithBoolean extends Recipe {

    private static final MethodMatcher SETBIT_STRING = new MethodMatcher("redis.clients.jedis..* setbit(String, long, String)", true);
    private static final MethodMatcher SETBIT_BYTES = new MethodMatcher("redis.clients.jedis..* setbit(byte[], long, byte[])", true);

    @Getter
    final String displayName = "Pass the Jedis `setbit` value as a `boolean`";

    @Getter
    final String description = "Jedis 4.0 removed the `setbit` overloads that took the bit as a `String` or `byte[]`, " +
            "and kept those that take a `boolean`. A `\"1\"` or `\"0\"` literal becomes `true` or `false`, and " +
            "any other value is compared with `\"1\"`, the value that sets the bit.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(SETBIT_STRING), new UsesMethod<>(SETBIT_BYTES)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        boolean string = SETBIT_STRING.matches(m);
                        if (!string && !SETBIT_BYTES.matches(m)) {
                            return m;
                        }
                        List<Expression> args = m.getArguments();
                        Expression value = args.get(2);
                        // Only a value of the removed type, so that a call already changed is left alone
                        if (string ? !TypeUtils.isString(value.getType()) : !(value.getType() instanceof JavaType.Array)) {
                            return m;
                        }
                        Expression bit;
                        if (string && value instanceof J.Literal && ("1".equals(((J.Literal) value).getValue()) ||
                                                                   "0".equals(((J.Literal) value).getValue()))) {
                            boolean set = "1".equals(((J.Literal) value).getValue());
                            bit = new J.Literal(Tree.randomId(), value.getPrefix(), Markers.EMPTY, set, String.valueOf(set),
                                    null, JavaType.Primitive.Boolean);
                        } else {
                            if (!string) {
                                maybeAddImport("redis.clients.jedis.util.SafeEncoder");
                            }
                            bit = JavaTemplate.builder(string ? "\"1\".equals(#{any(String)})" : "\"1\".equals(SafeEncoder.encode(#{any(byte[])}))")
                                    .imports("redis.clients.jedis.util.SafeEncoder")
                                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jedis-8", "commons-pool2-2.13"))
                                    .build()
                                    .apply(new Cursor(getCursor(), value), value.getCoordinates().replace(), value);
                        }
                        return m.withArguments(Arrays.asList(args.get(0), args.get(1), bit));
                    }
                });
    }
}
