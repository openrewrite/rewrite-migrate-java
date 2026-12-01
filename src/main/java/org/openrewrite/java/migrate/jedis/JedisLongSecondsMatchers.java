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
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.jspecify.annotations.Nullable;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.Collections.singletonList;
import static org.openrewrite.Tree.randomId;

public class JedisLongSecondsMatchers extends Recipe {

    private static final List<MethodMatcher> WIDENED = Arrays.asList(
            new MethodMatcher("redis.clients.jedis..* expire(String, int)", true),
            new MethodMatcher("redis.clients.jedis..* expire(byte[], int)", true),
            new MethodMatcher("redis.clients.jedis..* setex(String, int, String)", true),
            new MethodMatcher("redis.clients.jedis..* setex(byte[], int, byte[])", true),
            new MethodMatcher("redis.clients.jedis..* restore(String, int, byte[])", true),
            new MethodMatcher("redis.clients.jedis..* restore(byte[], int, byte[])", true));

    // ArgumentMatchers declares them from Mockito 2, Matchers in Mockito 1
    private static final MethodMatcher ANY_INT = new MethodMatcher("org.mockito.* anyInt()");
    private static final MethodMatcher EQ_INT = new MethodMatcher("org.mockito.* eq(int)");
    private static final MethodMatcher ANY_OF_TYPE = new MethodMatcher("org.mockito.* any(java.lang.Class)");

    @Getter
    final String displayName = "Match the `long` seconds of Jedis `expire`, `setex` and `restore` in Mockito";

    @Getter
    final String description = "Jedis 4.0 widened the `int` seconds of `expire`, `setex` and `restore` to `long`. " +
            "A call that passes an `int` still compiles, but a Mockito `anyInt()`, `any(int.class)` or `eq(int)` given " +
            "for those seconds no longer matches the `Long` that Mockito records, so a stub answers its default and a " +
            "verification fails. These matchers become `anyLong()`, `any(long.class)` and `eq(long)`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.or(WIDENED.stream().map(UsesMethod::new).toArray(TreeVisitor[]::new)),
                new JavaIsoVisitor<ExecutionContext>() {
                    private boolean unqualifiedAnyLong;

                    @Override
                    public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                        unqualifiedAnyLong = false;
                        J.CompilationUnit c = super.visitCompilationUnit(cu, ctx);
                        return unqualifiedAnyLong ? importAnyLong(c) : c;
                    }

                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        if (WIDENED.stream().noneMatch(matcher -> matcher.matches(m))) {
                            return m;
                        }
                        return m.withArguments(ListUtils.map(m.getArguments(), (i, arg) -> i == 1 ? asLong(arg) : arg));
                    }

                    private Expression asLong(Expression arg) {
                        if (!(arg instanceof J.MethodInvocation)) {
                            return arg;
                        }
                        J.MethodInvocation matcher = (J.MethodInvocation) arg;
                        JavaType.Method type = matcher.getMethodType();
                        if (type == null) {
                            return arg;
                        }
                        if (ANY_INT.matches(matcher)) {
                            unqualifiedAnyLong |= matcher.getSelect() == null;
                            JavaType.Method anyLong = type.withName("anyLong").withReturnType(JavaType.Primitive.Long);
                            return matcher
                                    .withName(matcher.getName().withSimpleName("anyLong").withType(anyLong))
                                    .withMethodType(anyLong);
                        }
                        if (EQ_INT.matches(matcher)) {
                            JavaType.Method eqLong = type
                                    .withParameterTypes(singletonList(JavaType.Primitive.Long))
                                    .withReturnType(JavaType.Primitive.Long);
                            return matcher
                                    .withArguments(singletonList(longValue(matcher.getArguments().get(0))))
                                    .withName(matcher.getName().withType(eqLong))
                                    .withMethodType(eqLong);
                        }
                        if (ANY_OF_TYPE.matches(matcher) && matcher.getArguments().get(0) instanceof J.FieldAccess) {
                            J.FieldAccess classLiteral = (J.FieldAccess) matcher.getArguments().get(0);
                            Expression longType = longType(classLiteral);
                            if (longType != null) {
                                JavaType.FullyQualified boxed = JavaType.ShallowClass.build("java.lang.Long");
                                JavaType classOfLong = new JavaType.Parameterized(null,
                                        JavaType.ShallowClass.build("java.lang.Class"), singletonList(boxed));
                                JavaType.Method anyLong = type
                                        .withParameterTypes(singletonList(classOfLong))
                                        .withReturnType(boxed);
                                return matcher
                                        .withArguments(singletonList(classLiteral.withTarget(longType).withType(classOfLong)))
                                        .withName(matcher.getName().withType(anyLong))
                                        .withMethodType(anyLong);
                            }
                        }
                        return arg;
                    }

                    /**
                     * {@code long} for the {@code int} of {@code int.class}, and {@code Long} for the {@code Integer}
                     * of {@code Integer.class}.
                     */
                    private @Nullable Expression longType(J.FieldAccess classLiteral) {
                        if (!"class".equals(classLiteral.getSimpleName())) {
                            return null;
                        }
                        Expression target = classLiteral.getTarget();
                        if (target instanceof J.Primitive && ((J.Primitive) target).getType() == JavaType.Primitive.Int) {
                            return ((J.Primitive) target).withType(JavaType.Primitive.Long);
                        }
                        if (target instanceof J.Identifier && TypeUtils.isOfClassType(target.getType(), "java.lang.Integer")) {
                            return ((J.Identifier) target).withSimpleName("Long")
                                    .withType(JavaType.ShallowClass.build("java.lang.Long"));
                        }
                        return null;
                    }

                    /**
                     * A static import of {@code anyInt} that nothing else uses becomes one of {@code anyLong},
                     * one that something still uses is joined by one of {@code anyLong} from the same class, and a
                     * star import already brings both.
                     */
                    private J.CompilationUnit importAnyLong(J.CompilationUnit cu) {
                        for (J.Import anyInt : cu.getImports()) {
                            if (!anyInt.isStatic() || !"anyInt".equals(anyInt.getQualid().getSimpleName())) {
                                continue;
                            }
                            String owner = anyInt.getTypeName();
                            boolean anyLongImported = cu.getImports().stream().anyMatch(i -> i.isStatic() &&
                                    owner.equals(i.getTypeName()) && "anyLong".equals(i.getQualid().getSimpleName()));
                            if (usesUnqualifiedAnyInt(cu)) {
                                if (!anyLongImported) {
                                    maybeAddImport(owner, "anyLong", false);
                                }
                                return cu;
                            }
                            if (anyLongImported) {
                                maybeRemoveImport(owner + ".anyInt");
                                return cu;
                            }
                            return cu.withImports(ListUtils.map(cu.getImports(), i -> i != anyInt ? i :
                                    i.withQualid(i.getQualid().withName(i.getQualid().getName().withSimpleName("anyLong")))));
                        }
                        return cu;
                    }

                    private boolean usesUnqualifiedAnyInt(J.CompilationUnit cu) {
                        return new JavaIsoVisitor<AtomicBoolean>() {
                            @Override
                            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                                if (method.getSelect() == null && ANY_INT.matches(method)) {
                                    found.set(true);
                                }
                                return super.visitMethodInvocation(method, found);
                            }
                        }.reduce(cu, new AtomicBoolean()).get();
                    }

                    private Expression longValue(Expression value) {
                        if (value instanceof J.Literal && ((J.Literal) value).getValue() instanceof Integer) {
                            J.Literal literal = (J.Literal) value;
                            return literal
                                    .withValue(((Integer) literal.getValue()).longValue())
                                    .withValueSource(literal.getValueSource() + "L")
                                    .withType(JavaType.Primitive.Long);
                        }
                        Expression operand = value.withPrefix(Space.SINGLE_SPACE);
                        if (!(value instanceof J.Identifier || value instanceof J.FieldAccess ||
                              value instanceof J.MethodInvocation || value instanceof J.Literal ||
                              value instanceof J.Parentheses || value instanceof J.Unary)) {
                            operand = new J.Parentheses<>(randomId(), Space.SINGLE_SPACE, Markers.EMPTY,
                                    JRightPadded.build(operand.withPrefix(Space.EMPTY)));
                        }
                        return new J.TypeCast(randomId(), value.getPrefix(), Markers.EMPTY,
                                new J.ControlParentheses<>(randomId(), Space.EMPTY, Markers.EMPTY,
                                        JRightPadded.build(new J.Primitive(randomId(), Space.EMPTY, Markers.EMPTY, JavaType.Primitive.Long))),
                                operand);
                    }
                });
    }
}
