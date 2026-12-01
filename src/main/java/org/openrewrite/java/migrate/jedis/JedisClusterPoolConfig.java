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
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class JedisClusterPoolConfig extends Recipe {

    private static final MethodMatcher CLUSTER = new MethodMatcher("redis.clients.jedis.JedisCluster <constructor>(..)");
    private static final MethodMatcher BINARY_CLUSTER = new MethodMatcher("redis.clients.jedis.BinaryJedisCluster <constructor>(..)");
    private static final MethodMatcher POOL = new MethodMatcher("redis.clients.jedis.JedisPool <constructor>(..)");
    private static final MethodMatcher SENTINEL_POOL = new MethodMatcher("redis.clients.jedis.JedisSentinelPool <constructor>(..)");

    private static final String JEDIS = "redis.clients.jedis.Jedis";
    private static final String CONNECTION = "redis.clients.jedis.Connection";
    private static final String JEDIS_POOL_CONFIG = "redis.clients.jedis.JedisPoolConfig";
    private static final String CONNECTION_POOL_CONFIG = "redis.clients.jedis.ConnectionPoolConfig";
    private static final String GENERIC_OBJECT_POOL_CONFIG = "org.apache.commons.pool2.impl.GenericObjectPoolConfig";

    @Getter
    final String displayName = "Configure the connection pool of a `JedisCluster` with a `ConnectionPoolConfig`";

    @Getter
    final String description = "Jedis 4.0 pools the connections of a `JedisCluster` rather than `Jedis` instances, so its " +
            "constructors take a `GenericObjectPoolConfig<Connection>` where they took a `GenericObjectPoolConfig<Jedis>`, " +
            "such as a `JedisPoolConfig`. A `new JedisPoolConfig()` passed to the constructor, or kept in a local " +
            "variable that is only configured and passed to it, becomes a `ConnectionPoolConfig`, which has the same " +
            "defaults. Any other pool configuration, such as a field, a parameter or the result of a method, is cast " +
            "to the raw `GenericObjectPoolConfig`, which compiles with an unchecked warning and carries the same settings. " +
            "Jedis 3.5 and earlier took the raw `GenericObjectPoolConfig` in the constructors of `JedisCluster`, `JedisPool` " +
            "and `JedisSentinelPool`, so a configuration with another type argument, such as `GenericObjectPoolConfig<?>`, " +
            "is cast to the raw type the same way.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(CLUSTER), new UsesMethod<>(BINARY_CLUSTER),
                        new UsesMethod<>(POOL), new UsesMethod<>(SENTINEL_POOL)),
                new JavaIsoVisitor<ExecutionContext>() {

                    @Override
                    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                        if (method.getBody() != null) {
                            getCursor().putMessage("convertible", convertibleLocals(method.getBody()));
                        }
                        return super.visitMethodDeclaration(method, ctx);
                    }

                    @Override
                    public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        J.VariableDeclarations vd = super.visitVariableDeclarations(multiVariable, ctx);
                        if (vd.getVariables().size() != 1 || !convertible(vd.getVariables().get(0).getVariableType()) ||
                            vd.getTypeExpression() == null) {
                            return vd;
                        }
                        TypeTree typeExpression = vd.getTypeExpression();
                        JavaType newType;
                        if (TypeUtils.isOfClassType(typeExpression.getType(), JEDIS_POOL_CONFIG)) {
                            newType = JavaType.ShallowClass.build(CONNECTION_POOL_CONFIG);
                            vd = vd.withTypeExpression(new J.Identifier(Tree.randomId(), typeExpression.getPrefix(), Markers.EMPTY,
                                    Collections.emptyList(), "ConnectionPoolConfig", newType, null));
                            maybeAddImport(CONNECTION_POOL_CONFIG);
                            maybeRemoveImport(JEDIS_POOL_CONFIG);
                        } else if (typeExpression instanceof J.ParameterizedType) {
                            J.ParameterizedType pt = withConnectionTypeParameter((J.ParameterizedType) typeExpression);
                            newType = pt.getType();
                            vd = vd.withTypeExpression(pt);
                        } else {
                            return vd;
                        }
                        JavaType finalNewType = newType;
                        return vd.withVariables(ListUtils.map(vd.getVariables(), v -> {
                            JavaType.Variable variableType = v.getVariableType();
                            return v.withName(v.getName().withType(finalNewType)
                                            .withFieldType(variableType == null ? null : variableType.withType(finalNewType)))
                                    .withVariableType(variableType == null ? null : variableType.withType(finalNewType));
                        }));
                    }

                    @Override
                    public J.Identifier visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
                        J.Identifier i = super.visitIdentifier(identifier, ctx);
                        JavaType.Variable fieldType = i.getFieldType();
                        if (fieldType == null || !convertible(fieldType) ||
                            getCursor().getParentTreeCursor().getValue() instanceof J.VariableDeclarations.NamedVariable) {
                            return i;
                        }
                        // Uses of a converted local take its new type, so a later cycle does not cast them
                        JavaType newType = connectionPoolConfigType(fieldType.getType());
                        return i.withType(newType).withFieldType(fieldType.withType(newType));
                    }

                    @Override
                    public J.NewClass visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                        J.NewClass n = super.visitNewClass(newClass, ctx);
                        String typeArgument = poolTypeArgument(n.getConstructorType());
                        if (typeArgument != null) {
                            return n.withArguments(ListUtils.map(n.getArguments(), arg -> castIfNeeded(arg, typeArgument, ctx)));
                        }
                        if (isPoolConfigInstantiation(n) && (isClusterArgument() || initializesConvertibleLocal())) {
                            return instantiateConnectionPoolConfig(n, ctx);
                        }
                        return n;
                    }

                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        String typeArgument = "super".equals(m.getSimpleName()) ? poolTypeArgument(m.getMethodType()) : null;
                        if (typeArgument != null) {
                            return m.withArguments(ListUtils.map(m.getArguments(), arg -> castIfNeeded(arg, typeArgument, ctx)));
                        }
                        return m;
                    }

                    private boolean isClusterArgument() {
                        Object parent = getCursor().getParentTreeCursor().getValue();
                        if (parent instanceof J.NewClass) {
                            return CLUSTER.matches((J.NewClass) parent) || BINARY_CLUSTER.matches((J.NewClass) parent);
                        }
                        if (parent instanceof J.MethodInvocation) {
                            J.MethodInvocation m = (J.MethodInvocation) parent;
                            return "super".equals(m.getSimpleName()) &&
                                   (CLUSTER.matches(m.getMethodType()) || BINARY_CLUSTER.matches(m.getMethodType()));
                        }
                        return false;
                    }

                    private boolean initializesConvertibleLocal() {
                        Object parent = getCursor().getParentTreeCursor().getValue();
                        return parent instanceof J.VariableDeclarations.NamedVariable &&
                               convertible(((J.VariableDeclarations.NamedVariable) parent).getVariableType());
                    }

                    private boolean convertible(JavaType.@Nullable Variable variable) {
                        if (variable == null) {
                            return false;
                        }
                        Set<JavaType.Variable> convertible = getCursor().getNearestMessage("convertible");
                        return convertible != null && convertible.contains(variable);
                    }

                    private Expression castIfNeeded(Expression arg, String typeArgument, ExecutionContext ctx) {
                        boolean cast = CONNECTION.equals(typeArgument) ?
                                (isJedisPoolConfig(arg.getType()) || hasOtherTypeArgument(arg.getType(), CONNECTION)) &&
                                !(arg instanceof J.Identifier && convertible(((J.Identifier) arg).getFieldType())) :
                                hasOtherTypeArgument(arg.getType(), JEDIS);
                        if (!cast) {
                            return arg;
                        }
                        maybeAddImport(GENERIC_OBJECT_POOL_CONFIG);
                        return JavaTemplate.builder("(GenericObjectPoolConfig) #{any(" + GENERIC_OBJECT_POOL_CONFIG + ")}")
                                .imports(GENERIC_OBJECT_POOL_CONFIG)
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "commons-pool2-2.13"))
                                .build()
                                .apply(new Cursor(getCursor(), arg), arg.getCoordinates().replace(), arg);
                    }

                    private J.NewClass instantiateConnectionPoolConfig(J.NewClass n, ExecutionContext ctx) {
                        if (TypeUtils.isOfClassType(n.getType(), JEDIS_POOL_CONFIG)) {
                            maybeAddImport(CONNECTION_POOL_CONFIG);
                            maybeRemoveImport(JEDIS_POOL_CONFIG);
                            return JavaTemplate.builder("new ConnectionPoolConfig()")
                                    .imports(CONNECTION_POOL_CONFIG)
                                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jedis-8", "commons-pool2-2.13"))
                                    .build()
                                    .apply(getCursor(), n.getCoordinates().replace());
                        }
                        if (n.getClazz() instanceof J.ParameterizedType) {
                            J.ParameterizedType clazz = (J.ParameterizedType) n.getClazz();
                            if (clazz.getTypeParameters() != null && !clazz.getTypeParameters().isEmpty() &&
                                !(clazz.getTypeParameters().get(0) instanceof J.Empty)) {
                                J.ParameterizedType withConnection = withConnectionTypeParameter(clazz);
                                return n.withClazz(withConnection).withType(withConnection.getType());
                            }
                        }
                        return n;
                    }

                    private J.ParameterizedType withConnectionTypeParameter(J.ParameterizedType pt) {
                        JavaType.ShallowClass connection = JavaType.ShallowClass.build(CONNECTION);
                        maybeAddImport(CONNECTION);
                        maybeRemoveImport(JEDIS);
                        J.ParameterizedType withConnection = pt.withTypeParameters(ListUtils.map(pt.getTypeParameters(), tp ->
                                TypeUtils.isOfClassType(tp.getType(), JEDIS) ?
                                        new J.Identifier(Tree.randomId(), tp.getPrefix(), Markers.EMPTY, Collections.emptyList(),
                                                "Connection", connection, null) :
                                        tp));
                        JavaType.Parameterized type = TypeUtils.asParameterized(pt.getType());
                        if (type != null) {
                            withConnection = withConnection.withType(type.withTypeParameters(Collections.singletonList(connection)));
                        }
                        return withConnection;
                    }
                });
    }

    private static @Nullable JavaType connectionPoolConfigType(@Nullable JavaType type) {
        if (TypeUtils.isOfClassType(type, JEDIS_POOL_CONFIG)) {
            return JavaType.ShallowClass.build(CONNECTION_POOL_CONFIG);
        }
        JavaType.Parameterized parameterized = TypeUtils.asParameterized(type);
        if (parameterized != null) {
            return parameterized.withTypeParameters(Collections.singletonList(JavaType.ShallowClass.build(CONNECTION)));
        }
        return type;
    }

    /**
     * The type argument the pool configuration of a constructor takes in Jedis 4 and later, or {@code null} when the
     * method is not a constructor whose pool configuration changed.
     */
    private static @Nullable String poolTypeArgument(JavaType.@Nullable Method method) {
        if (CLUSTER.matches(method) || BINARY_CLUSTER.matches(method)) {
            return CONNECTION;
        }
        if (POOL.matches(method) || SENTINEL_POOL.matches(method)) {
            return JEDIS;
        }
        return null;
    }

    /**
     * Whether the type is a parameterized {@code GenericObjectPoolConfig}, such as {@code GenericObjectPoolConfig<?>},
     * that a constructor taking a {@code GenericObjectPoolConfig} of the given type argument does not accept.
     */
    private static boolean hasOtherTypeArgument(@Nullable JavaType type, String typeArgument) {
        JavaType.Parameterized parameterized = TypeUtils.asParameterized(type);
        return parameterized != null && TypeUtils.isOfClassType(parameterized, GENERIC_OBJECT_POOL_CONFIG) &&
               parameterized.getTypeParameters().size() == 1 &&
               !TypeUtils.isOfClassType(parameterized.getTypeParameters().get(0), typeArgument);
    }

    private static boolean isJedisPoolConfig(@Nullable JavaType type) {
        if (TypeUtils.isOfClassType(type, JEDIS_POOL_CONFIG)) {
            return true;
        }
        JavaType.Parameterized parameterized = TypeUtils.asParameterized(type);
        return parameterized != null && TypeUtils.isOfClassType(parameterized, GENERIC_OBJECT_POOL_CONFIG) &&
               parameterized.getTypeParameters().size() == 1 &&
               TypeUtils.isOfClassType(parameterized.getTypeParameters().get(0), JEDIS);
    }

    private static boolean isPoolConfigInstantiation(J.NewClass n) {
        return n.getBody() == null && (n.getArguments().isEmpty() || n.getArguments().get(0) instanceof J.Empty) &&
               isJedisPoolConfig(n.getType());
    }

    /**
     * The local variables of a method body that hold a new pool configuration and are only configured
     * through their own methods and passed to a {@code JedisCluster} constructor.
     */
    private static Set<JavaType.Variable> convertibleLocals(J.Block body) {
        Map<JavaType.Variable, Boolean> candidates = new HashMap<>();
        new JavaIsoVisitor<Map<JavaType.Variable, Boolean>>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, Map<JavaType.Variable, Boolean> c) {
                if (multiVariable.getVariables().size() == 1 && isJedisPoolConfig(multiVariable.getType())) {
                    J.VariableDeclarations.NamedVariable v = multiVariable.getVariables().get(0);
                    if (v.getVariableType() != null && v.getInitializer() instanceof J.NewClass &&
                        isPoolConfigInstantiation((J.NewClass) v.getInitializer()) &&
                        !(getCursor().getParentTreeCursor().getValue() instanceof J.ClassDeclaration)) {
                        c.put(v.getVariableType(), false);
                    }
                }
                return super.visitVariableDeclarations(multiVariable, c);
            }
        }.visit(body, candidates);
        if (candidates.isEmpty()) {
            return Collections.emptySet();
        }
        Set<JavaType.Variable> disqualified = new HashSet<>();
        new JavaIsoVisitor<Map<JavaType.Variable, Boolean>>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Map<JavaType.Variable, Boolean> c) {
                JavaType.Variable v = identifier.getFieldType();
                if (v == null || !c.containsKey(v)) {
                    return identifier;
                }
                Object parent = getCursor().getParentTreeCursor().getValue();
                if (parent instanceof J.VariableDeclarations.NamedVariable &&
                    ((J.VariableDeclarations.NamedVariable) parent).getName() == identifier) {
                    return identifier;
                }
                if (parent instanceof J.MethodInvocation) {
                    J.MethodInvocation m = (J.MethodInvocation) parent;
                    if (m.getSelect() == identifier) {
                        return identifier;
                    }
                    if ("super".equals(m.getSimpleName()) &&
                        (CLUSTER.matches(m.getMethodType()) || BINARY_CLUSTER.matches(m.getMethodType()))) {
                        c.put(v, true);
                        return identifier;
                    }
                }
                if (parent instanceof J.NewClass &&
                    (CLUSTER.matches((J.NewClass) parent) || BINARY_CLUSTER.matches((J.NewClass) parent))) {
                    c.put(v, true);
                    return identifier;
                }
                disqualified.add(v);
                return identifier;
            }
        }.visit(body, candidates);
        Set<JavaType.Variable> convertible = new HashSet<>();
        for (Map.Entry<JavaType.Variable, Boolean> candidate : candidates.entrySet()) {
            if (candidate.getValue() && !disqualified.contains(candidate.getKey())) {
                convertible.add(candidate.getKey());
            }
        }
        return convertible;
    }
}
