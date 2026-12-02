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
import org.openrewrite.SourceFile;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class JedisUnboxedReplies extends Recipe {

    /**
     * The commands of {@code Jedis} and {@code JedisCluster} that returned a {@code Long}, {@code Boolean} or
     * {@code Double} in Jedis 3 and return a {@code long}, {@code boolean} or {@code double} since Jedis 4.
     * {@code zincrby} is among them only without {@code ZIncrByParams}.
     */
    private static final Set<String> UNBOXED = new HashSet<>(Arrays.asList(
            "append", "bitcount", "bitop", "bitpos", "clientId", "clientKill", "clientUnblock", "clusterCountKeysInSlot",
            "clusterKeySlot", "copy", "dbSize", "decr", "decrBy", "del", "exists", "expire", "expireAt", "geoadd",
            "georadiusByMemberStore", "georadiusStore", "getbit", "hdel", "hexists", "hincrBy", "hincrByFloat", "hlen",
            "hset", "hsetnx", "hstrlen", "incr", "incrBy", "incrByFloat", "lastsave", "linsert", "llen", "lpush", "lpushx",
            "lrem", "move", "msetnx", "persist", "pexpire", "pexpireAt", "pfadd", "pfcount", "pttl", "publish", "renamenx",
            "rpush", "rpushx", "sadd", "scard", "sdiffstore", "setbit", "setnx", "setrange", "sinterstore", "sismember",
            "slowlogLen", "smove", "sort", "srem", "strlen", "sunionstore", "touch", "ttl", "unlink", "waitReplicas",
            "xack", "xdel", "xgroupDelConsumer", "xgroupDestroy", "xlen", "xtrim", "zadd", "zcard", "zcount", "zdiffStore",
            "zincrby", "zinterstore", "zlexcount", "zrem", "zremrangeByLex", "zremrangeByRank", "zremrangeByScore",
            "zunionstore"));

    private static final Set<String> CLIENTS = new HashSet<>(Arrays.asList(
            "redis.clients.jedis.Jedis", "redis.clients.jedis.BinaryJedis",
            "redis.clients.jedis.JedisCluster", "redis.clients.jedis.BinaryJedisCluster"));

    @Getter
    final String displayName = "Use the primitive replies of Jedis commands";

    @Getter
    final String description = "Jedis 4.0 returns `long`, `boolean` and `double` rather than `Long`, `Boolean` and " +
            "`Double` from most commands, such as `del`, `incr`, `exists` and `ttl`. Assigning or passing the reply " +
            "keeps compiling through boxing, but calling a method on it or comparing it with `null` does not. " +
            "`intValue()` and its siblings become casts, `toString()` becomes `String.valueOf`, and any other call or " +
            "`null` comparison is made on the boxed value, as before.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(
                        new UsesType<>("redis.clients.jedis.Jedis", true),
                        new UsesType<>("redis.clients.jedis.BinaryJedis", true),
                        new UsesType<>("redis.clients.jedis.JedisCluster", true),
                        new UsesType<>("redis.clients.jedis.BinaryJedisCluster", true),
                        new UsesType<>("redis.clients.jedis.commands.*", true)),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public boolean isAcceptable(SourceFile sourceFile, ExecutionContext ctx) {
                        return sourceFile instanceof J.CompilationUnit;
                    }

                    @Override
                    public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J j = super.visitMethodInvocation(method, ctx);
                        if (!(j instanceof J.MethodInvocation)) {
                            return j;
                        }
                        J.MethodInvocation m = (J.MethodInvocation) j;
                        String boxed = boxedReply(m.getSelect());
                        if (boxed == null) {
                            return m;
                        }
                        String primitive = boxed.equals("Long") ? "long" : boxed.equals("Double") ? "double" : "boolean";
                        String name = m.getSimpleName();
                        String code;
                        Object[] args;
                        if (m.getArguments().isEmpty() || m.getArguments().get(0) instanceof J.Empty) {
                            if (name.equals(primitive + "Value")) {
                                return m.getSelect().withPrefix(m.getPrefix());
                            }
                            if (name.endsWith("Value") && !primitive.equals("boolean") &&
                                Arrays.asList("int", "long", "double", "float", "short", "byte").contains(name.substring(0, name.length() - 5))) {
                                code = "(" + name.substring(0, name.length() - 5) + ") #{any(" + primitive + ")}";
                            } else if (name.equals("toString")) {
                                code = "String.valueOf(#{any(" + primitive + ")})";
                            } else {
                                code = boxed + ".valueOf(#{any(" + primitive + ")})." + name + "()";
                            }
                            args = new Object[]{m.getSelect()};
                        } else {
                            StringBuilder template = new StringBuilder(boxed + ".valueOf(#{any(" + primitive + ")})." + name + "(");
                            for (int i = 0; i < m.getArguments().size(); i++) {
                                template.append(i == 0 ? "" : ", ").append("#{any()}");
                            }
                            code = template.append(")").toString();
                            args = new Object[m.getArguments().size() + 1];
                            args[0] = m.getSelect();
                            for (int i = 0; i < m.getArguments().size(); i++) {
                                args[i + 1] = m.getArguments().get(i);
                            }
                        }
                        return JavaTemplate.apply(code, getCursor(), m.getCoordinates().replace(), args);
                    }

                    @Override
                    public J visitBinary(J.Binary binary, ExecutionContext ctx) {
                        J j = super.visitBinary(binary, ctx);
                        if (!(j instanceof J.Binary)) {
                            return j;
                        }
                        J.Binary b = (J.Binary) j;
                        if (b.getOperator() != J.Binary.Type.Equal && b.getOperator() != J.Binary.Type.NotEqual) {
                            return b;
                        }
                        if (isNull(b.getRight()) && boxedReply(b.getLeft()) != null) {
                            return b.withLeft(box(b.getLeft(), boxedReply(b.getLeft())));
                        }
                        if (isNull(b.getLeft()) && boxedReply(b.getRight()) != null) {
                            return b.withRight(box(b.getRight(), boxedReply(b.getRight())));
                        }
                        return b;
                    }

                    private Expression box(Expression reply, String boxed) {
                        String primitive = boxed.equals("Long") ? "long" : boxed.equals("Double") ? "double" : "boolean";
                        return JavaTemplate.<J.MethodInvocation>apply(boxed + ".valueOf(#{any(" + primitive + ")})",
                                new org.openrewrite.Cursor(getCursor(), reply), reply.getCoordinates().replace(), reply);
                    }
                });
    }

    private static boolean isNull(Expression e) {
        return e instanceof J.Literal && ((J.Literal) e).getValue() == null && ((J.Literal) e).getType() == JavaType.Primitive.Null;
    }

    /**
     * @return {@code Long}, {@code Boolean} or {@code Double} when the expression calls a command whose reply is
     * no longer boxed, and {@code null} otherwise.
     */
    private static @Nullable String boxedReply(@Nullable Expression expression) {
        if (!(expression instanceof J.MethodInvocation)) {
            return null;
        }
        J.MethodInvocation m = (J.MethodInvocation) expression;
        JavaType.Method type = m.getMethodType();
        if (type == null || !UNBOXED.contains(m.getSimpleName()) ||
            "zincrby".equals(m.getSimpleName()) && m.getArguments().size() != 3) {
            return null;
        }
        String declaringType = type.getDeclaringType().getFullyQualifiedName();
        if (!CLIENTS.contains(declaringType) && !declaringType.startsWith("redis.clients.jedis.commands.")) {
            return null;
        }
        JavaType returnType = type.getReturnType();
        if (TypeUtils.isOfClassType(returnType, "java.lang.Long")) {
            return "Long";
        }
        if (TypeUtils.isOfClassType(returnType, "java.lang.Boolean")) {
            return "Boolean";
        }
        if (TypeUtils.isOfClassType(returnType, "java.lang.Double")) {
            return "Double";
        }
        return null;
    }
}
