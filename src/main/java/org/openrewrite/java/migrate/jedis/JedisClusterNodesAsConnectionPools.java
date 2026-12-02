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
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class JedisClusterNodesAsConnectionPools extends Recipe {

    private static final MethodMatcher GET_CLUSTER_NODES = new MethodMatcher("redis.clients.jedis.BinaryJedisCluster getClusterNodes()", true);
    private static final MethodMatcher GET_CLUSTER_NODES_JEDIS_CLUSTER = new MethodMatcher("redis.clients.jedis.JedisCluster getClusterNodes()", true);
    private static final MethodMatcher GET_RESOURCE = new MethodMatcher("redis.clients.jedis.util.Pool getResource()", true);

    private static final String JEDIS = "redis.clients.jedis.Jedis";
    private static final String JEDIS_POOL = "redis.clients.jedis.JedisPool";
    private static final String CONNECTION_POOL = "redis.clients.jedis.ConnectionPool";

    @Getter
    final String displayName = "Use the `ConnectionPool` of each `JedisCluster` node";

    @Getter
    final String description = "Jedis 4.0 returns a `Map<String, ConnectionPool>` from `JedisCluster.getClusterNodes()`, " +
            "where Jedis 3 returned a `Map<String, JedisPool>`. The variables that hold the nodes, their entries or " +
            "their pools are declared with `ConnectionPool`, and a `Jedis` is made from the `Connection` a pool lends, " +
            "which `Jedis.close()` returns to the pool as before.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(GET_CLUSTER_NODES), new UsesMethod<>(GET_CLUSTER_NODES_JEDIS_CLUSTER)),
                new JavaVisitor<ExecutionContext>() {
                    final Set<JavaType.Variable> carriers = new HashSet<>();

                    @Override
                    public J visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                        carriers.clear();
                        // Repeat, as a variable can be assigned after it is first read in source order
                        for (int i = 0, size = -1; i < 5 && size != carriers.size(); i++) {
                            size = carriers.size();
                            new CarrierScanner(carriers).visit(cu, ctx);
                        }
                        return super.visitCompilationUnit(cu, ctx);
                    }

                    @Override
                    public J visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        J j = super.visitVariableDeclarations(multiVariable, ctx);
                        if (!(j instanceof J.VariableDeclarations)) {
                            return j;
                        }
                        J.VariableDeclarations vd = (J.VariableDeclarations) j;
                        TypeTree typeExpression = vd.getTypeExpression();
                        if (typeExpression == null || !mentionsJedisPool(typeExpression.getType())) {
                            return vd;
                        }
                        boolean anyCarrier = false;
                        for (J.VariableDeclarations.NamedVariable v : vd.getVariables()) {
                            if (v.getVariableType() != null && carriers.contains(v.getVariableType())) {
                                anyCarrier = true;
                            }
                        }
                        if (!anyCarrier) {
                            return vd;
                        }
                        maybeAddImport(CONNECTION_POOL);
                        maybeRemoveImport(JEDIS_POOL);
                        vd = vd.withTypeExpression((TypeTree) new JavaIsoVisitor<Integer>() {
                            @Override
                            public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                                if (TypeUtils.isOfClassType(identifier.getType(), JEDIS_POOL)) {
                                    return identifier.withSimpleName("ConnectionPool").withType(JavaType.ShallowClass.build(CONNECTION_POOL));
                                }
                                return identifier;
                            }

                            @Override
                            public J.FieldAccess visitFieldAccess(J.FieldAccess fieldAccess, Integer p) {
                                if (TypeUtils.isOfClassType(fieldAccess.getType(), JEDIS_POOL)) {
                                    return fieldAccess.withName(fieldAccess.getName().withSimpleName("ConnectionPool")
                                                    .withType(JavaType.ShallowClass.build(CONNECTION_POOL)))
                                            .withType(JavaType.ShallowClass.build(CONNECTION_POOL));
                                }
                                return super.visitFieldAccess(fieldAccess, p);
                            }

                            @Override
                            public J.ParameterizedType visitParameterizedType(J.ParameterizedType type, Integer p) {
                                J.ParameterizedType pt = super.visitParameterizedType(type, p);
                                return pt.withType(withConnectionPool(pt.getType()));
                            }
                        }.visitNonNull(typeExpression, 0));
                        return vd.withVariables(ListUtils.map(vd.getVariables(), v -> {
                            JavaType.Variable variableType = v.getVariableType();
                            if (variableType == null) {
                                return v;
                            }
                            JavaType newType = withConnectionPool(variableType.getType());
                            return v.withVariableType(variableType.withType(newType))
                                    .withName(v.getName().withType(newType).withFieldType(variableType.withType(newType)));
                        }));
                    }

                    @Override
                    public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J j = super.visitMethodInvocation(method, ctx);
                        if (!(j instanceof J.MethodInvocation)) {
                            return j;
                        }
                        J.MethodInvocation m = (J.MethodInvocation) j;
                        if (!GET_RESOURCE.matches(m) || !TypeUtils.isOfClassType(m.getType(), JEDIS) ||
                            !new CarrierScanner(carriers).isCarrier(m.getSelect())) {
                            return m;
                        }
                        maybeAddImport(JEDIS);
                        return JavaTemplate.builder("new Jedis(#{any(redis.clients.jedis.Connection)})")
                                .imports(JEDIS)
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jedis-8", "commons-pool2-2.13"))
                                .build()
                                .apply(getCursor(), m.getCoordinates().replace(), m);
                    }
                });
    }

    /**
     * Type arguments are followed a few levels deep, enough for {@code Map<String, ? extends JedisPool>} and the like,
     * without following a recursive bound such as {@code T extends Comparable<T>} forever.
     */
    private static final int MAX_DEPTH = 4;

    private static boolean mentionsJedisPool(@Nullable JavaType type) {
        return mentionsJedisPool(type, 0);
    }

    private static boolean mentionsJedisPool(@Nullable JavaType type, int depth) {
        if (TypeUtils.isOfClassType(type, JEDIS_POOL)) {
            return true;
        }
        if (depth >= MAX_DEPTH) {
            return false;
        }
        if (type instanceof JavaType.Parameterized) {
            for (JavaType typeParameter : ((JavaType.Parameterized) type).getTypeParameters()) {
                if (mentionsJedisPool(typeParameter, depth + 1)) {
                    return true;
                }
            }
        }
        if (type instanceof JavaType.GenericTypeVariable) {
            for (JavaType bound : ((JavaType.GenericTypeVariable) type).getBounds()) {
                if (mentionsJedisPool(bound, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static @Nullable JavaType withConnectionPool(@Nullable JavaType type) {
        return withConnectionPool(type, 0);
    }

    private static @Nullable JavaType withConnectionPool(@Nullable JavaType type, int depth) {
        if (TypeUtils.isOfClassType(type, JEDIS_POOL)) {
            return JavaType.ShallowClass.build(CONNECTION_POOL);
        }
        if (depth >= MAX_DEPTH) {
            return type;
        }
        if (type instanceof JavaType.Parameterized) {
            JavaType.Parameterized parameterized = (JavaType.Parameterized) type;
            return parameterized.withTypeParameters(ListUtils.map(parameterized.getTypeParameters(),
                    t -> withConnectionPool(t, depth + 1)));
        }
        if (type instanceof JavaType.GenericTypeVariable) {
            JavaType.GenericTypeVariable variable = (JavaType.GenericTypeVariable) type;
            return variable.withBounds(ListUtils.map(variable.getBounds(), b -> withConnectionPool(b, depth + 1)));
        }
        return type;
    }

    /**
     * Finds the variables that hold what {@code getClusterNodes()} returned, or a part of it, including the parameters
     * of a private method that every call in the file passes such a value.
     */
    private static class CarrierScanner extends JavaIsoVisitor<ExecutionContext> {
        private final Set<JavaType.Variable> carriers;
        private final Map<String, Boolean> carrierArguments = new HashMap<>();

        CarrierScanner(Set<JavaType.Variable> carriers) {
            this.carriers = carriers;
        }

        @Override
        public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
            J.CompilationUnit c = super.visitCompilationUnit(cu, ctx);
            new JavaIsoVisitor<ExecutionContext>() {
                @Override
                public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                    JavaType.Method type = method.getMethodType();
                    if (type != null && type.hasFlags(Flag.Private)) {
                        int i = 0;
                        for (Statement parameter : method.getParameters()) {
                            if (parameter instanceof J.VariableDeclarations &&
                                Boolean.TRUE.equals(carrierArguments.get(parameterKey(type, i)))) {
                                for (J.VariableDeclarations.NamedVariable v : ((J.VariableDeclarations) parameter).getVariables()) {
                                    addCarrier(v.getVariableType(), v.getType());
                                }
                            }
                            i++;
                        }
                    }
                    return super.visitMethodDeclaration(method, ctx);
                }
            }.visit(c, ctx);
            return c;
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            JavaType.Method type = method.getMethodType();
            if (type != null && type.hasFlags(Flag.Private)) {
                List<Expression> arguments = method.getArguments();
                for (int i = 0; i < arguments.size() && i < type.getParameterTypes().size(); i++) {
                    if (mentionsJedisPool(type.getParameterTypes().get(i))) {
                        carrierArguments.merge(parameterKey(type, i), isCarrier(arguments.get(i)), Boolean::logicalAnd);
                    }
                }
            }
            return super.visitMethodInvocation(method, ctx);
        }

        private static String parameterKey(JavaType.Method type, int index) {
            return type.getDeclaringType().getFullyQualifiedName() + "#" + type.getName() + type.getParameterTypes() + "#" + index;
        }

        boolean isCarrier(@Nullable Expression expression) {
            if (expression instanceof J.Parentheses) {
                return isCarrier((Expression) ((J.Parentheses<?>) expression).getTree());
            }
            if (expression instanceof J.TypeCast) {
                return isCarrier(((J.TypeCast) expression).getExpression());
            }
            if (expression instanceof J.Identifier) {
                JavaType.Variable fieldType = ((J.Identifier) expression).getFieldType();
                return fieldType != null && carriers.contains(fieldType);
            }
            if (expression instanceof J.FieldAccess) {
                JavaType.Variable fieldType = ((J.FieldAccess) expression).getName().getFieldType();
                return fieldType != null && carriers.contains(fieldType);
            }
            if (expression instanceof J.MethodInvocation) {
                J.MethodInvocation m = (J.MethodInvocation) expression;
                if (GET_CLUSTER_NODES.matches(m) || GET_CLUSTER_NODES_JEDIS_CLUSTER.matches(m)) {
                    return true;
                }
                return mentionsJedisPool(m.getType()) && isCarrier(m.getSelect());
            }
            return false;
        }

        private void addCarrier(JavaType.@Nullable Variable variable, @Nullable JavaType declaredType) {
            if (variable != null && mentionsJedisPool(declaredType)) {
                carriers.add(variable);
            }
        }

        @Override
        public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, ExecutionContext ctx) {
            if (isCarrier(variable.getInitializer())) {
                addCarrier(variable.getVariableType(), variable.getType());
            }
            return super.visitVariable(variable, ctx);
        }

        @Override
        public J.Assignment visitAssignment(J.Assignment assignment, ExecutionContext ctx) {
            if (isCarrier(assignment.getAssignment())) {
                Expression target = assignment.getVariable();
                if (target instanceof J.Identifier) {
                    addCarrier(((J.Identifier) target).getFieldType(), target.getType());
                } else if (target instanceof J.FieldAccess) {
                    addCarrier(((J.FieldAccess) target).getName().getFieldType(), target.getType());
                }
            }
            return super.visitAssignment(assignment, ctx);
        }

        @Override
        public J.ForEachLoop visitForEachLoop(J.ForEachLoop forLoop, ExecutionContext ctx) {
            if (isCarrier(forLoop.getControl().getIterable()) && forLoop.getControl().getVariable() instanceof J.VariableDeclarations) {
                for (J.VariableDeclarations.NamedVariable v : ((J.VariableDeclarations) forLoop.getControl().getVariable()).getVariables()) {
                    addCarrier(v.getVariableType(), v.getType());
                }
            }
            return super.visitForEachLoop(forLoop, ctx);
        }

        @Override
        public J.Lambda visitLambda(J.Lambda lambda, ExecutionContext ctx) {
            Object parent = getCursor().getParentTreeCursor().getValue();
            if (parent instanceof J.MethodInvocation && isCarrier(((J.MethodInvocation) parent).getSelect())) {
                for (J param : lambda.getParameters().getParameters()) {
                    if (param instanceof J.VariableDeclarations) {
                        for (J.VariableDeclarations.NamedVariable v : ((J.VariableDeclarations) param).getVariables()) {
                            addCarrier(v.getVariableType(), v.getType());
                        }
                    }
                }
            }
            return super.visitLambda(lambda, ctx);
        }
    }
}
