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
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;

public class JedisConnectionHostAndPort extends Recipe {

    private static final MethodMatcher GET_HOST = new MethodMatcher("redis.clients.jedis.Connection getHost()", true);
    private static final MethodMatcher GET_PORT = new MethodMatcher("redis.clients.jedis.Connection getPort()", true);

    @Getter
    final String displayName = "Read the host and port of a Jedis `Connection` from its `HostAndPort`";

    @Getter
    final String description = "Jedis 4.0 merged `Client` into `Connection` and removed `getHost()` and `getPort()` " +
            "from it. Both are read from `getHostAndPort()` instead, which is how `jedis.getClient().getHost()` " +
            "keeps working, as `getClient()` now returns the `Connection`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(GET_HOST), new UsesMethod<>(GET_PORT)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        if (m.getSelect() == null || !(GET_HOST.matches(m) || GET_PORT.matches(m))) {
                            return m;
                        }
                        return JavaTemplate.builder("#{any(redis.clients.jedis.Connection)}.getHostAndPort()." + m.getSimpleName() + "()")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jedis-8", "commons-pool2-2.13"))
                                .build()
                                .apply(getCursor(), m.getCoordinates().replace(), m.getSelect());
                    }
                });
    }
}
