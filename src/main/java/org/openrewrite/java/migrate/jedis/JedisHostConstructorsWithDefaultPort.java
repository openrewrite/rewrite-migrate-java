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
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import java.net.URI;
import java.util.List;
import java.util.Locale;

public class JedisHostConstructorsWithDefaultPort extends Recipe {

    private static final MethodMatcher JEDIS_STRING = new MethodMatcher("redis.clients.jedis.Jedis <constructor>(String)");
    private static final MethodMatcher BINARY_JEDIS_STRING = new MethodMatcher("redis.clients.jedis.BinaryJedis <constructor>(String)");
    private static final MethodMatcher POOL_STRING = new MethodMatcher("redis.clients.jedis.JedisPool <constructor>(String)");
    private static final MethodMatcher POOL_CONFIG_STRING = new MethodMatcher(
            "redis.clients.jedis.JedisPool <constructor>(org.apache.commons.pool2.impl.GenericObjectPoolConfig, String)");

    @Getter
    final String displayName = "Give the Jedis constructors that took a host its default port";

    @Getter
    final String description = "Jedis 4.0 reads the single `String` of `Jedis(String)`, `JedisPool(String)` and " +
            "`JedisPool(GenericObjectPoolConfig, String)` as a `redis://` URI only, where Jedis 3 also took a host, " +
            "and `JedisPool(GenericObjectPoolConfig, String)` only a host. Where the `String` is a host, this passes " +
            "`Protocol.DEFAULT_PORT` along with it, which is the port Jedis 3 used. A `String` is a host when it is " +
            "the second argument of `JedisPool(GenericObjectPoolConfig, String)`, a literal that is not a URI with a " +
            "scheme, host and port, or an expression whose name says host, IP, address or server rather than URI or URL. " +
            "Other expressions are left alone.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(
                        new UsesMethod<>(JEDIS_STRING),
                        new UsesMethod<>(BINARY_JEDIS_STRING),
                        new UsesMethod<>(POOL_STRING),
                        new UsesMethod<>(POOL_CONFIG_STRING)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.NewClass visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                        J.NewClass n = super.visitNewClass(newClass, ctx);
                        List<Expression> args = n.getArguments();
                        String code;
                        if (POOL_CONFIG_STRING.matches(n)) {
                            code = "new JedisPool(#{any(org.apache.commons.pool2.impl.GenericObjectPoolConfig)}, #{any(String)}, Protocol.DEFAULT_PORT)";
                        } else if ((JEDIS_STRING.matches(n) || BINARY_JEDIS_STRING.matches(n) || POOL_STRING.matches(n)) &&
                                   isHost(args.get(0))) {
                            code = "new " + (POOL_STRING.matches(n) ? "JedisPool" : "Jedis") + "(#{any(String)}, Protocol.DEFAULT_PORT)";
                        } else {
                            return n;
                        }
                        maybeAddImport("redis.clients.jedis.Protocol");
                        return JavaTemplate.builder(code)
                                .imports("redis.clients.jedis.Jedis", "redis.clients.jedis.JedisPool", "redis.clients.jedis.Protocol")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jedis-8", "commons-pool2-2.13"))
                                .build()
                                .apply(getCursor(), n.getCoordinates().replace(), args.toArray());
                    }
                });
    }

    private static boolean isHost(Expression arg) {
        if (arg instanceof J.Literal) {
            Object value = ((J.Literal) arg).getValue();
            return value instanceof String && !isUri((String) value);
        }
        String name = nameOf(arg);
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("uri") || lower.contains("url")) {
            return false;
        }
        return lower.contains("host") || lower.endsWith("ip") || lower.startsWith("ip") ||
               lower.contains("addr") || lower.contains("server");
    }

    private static boolean isUri(String value) {
        try {
            URI uri = URI.create(value);
            return uri.getScheme() != null && !uri.getScheme().isEmpty() &&
                   uri.getHost() != null && !uri.getHost().isEmpty() &&
                   uri.getPort() != -1;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static @Nullable String nameOf(Expression arg) {
        if (arg instanceof J.Identifier) {
            return ((J.Identifier) arg).getSimpleName();
        }
        if (arg instanceof J.FieldAccess) {
            return ((J.FieldAccess) arg).getSimpleName();
        }
        if (arg instanceof J.MethodInvocation) {
            return ((J.MethodInvocation) arg).getSimpleName();
        }
        return null;
    }
}
