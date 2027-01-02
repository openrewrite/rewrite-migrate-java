/*
 * Copyright 2025 the original author or authors.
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
package org.openrewrite.java.migrate.guava;

import java.util.Set;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import static java.util.Collections.emptyList;
import static java.util.Collections.singleton;

public class NoGuavaPredicatesInstanceOf extends Recipe {
    private static final MethodMatcher PREDICATES_INSTANCE_OF = new MethodMatcher("com.google.common.base.Predicates instanceOf(..)");

    @Getter
    final String displayName = "Prefer `A.class::isInstance`";

    @Getter
    final String description = "Prefer `A.class::isInstance` over `Predicates.instanceOf(A.class)`.";

    @Getter
    final Set<String> tags = singleton( "guava" );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new UsesMethod<>(PREDICATES_INSTANCE_OF),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        if (PREDICATES_INSTANCE_OF.matches(method) &&
                                !(method.getArguments().get(0) instanceof J.Literal) &&
                                TargetType.acceptsMethodReference(getCursor())) {
                            maybeRemoveImport("com.google.common.base.Predicates");
                            Expression clazz = parenthesize(method.getArguments().get(0));
                            // XXX `JavaTemplate.builder("#{any()}::isInstance")` failed here
                            return new J.MemberReference(
                                    Tree.randomId(),
                                    method.getPrefix(),
                                    Markers.EMPTY,
                                    JRightPadded.build(clazz),
                                    null,
                                    JLeftPadded.build(new J.Identifier(
                                            Tree.randomId(),
                                            Space.EMPTY,
                                            Markers.EMPTY,
                                            emptyList(),
                                            "isInstance",
                                            null,
                                            null)),
                                    method.getType(),
                                    isInstanceMethod(clazz.getType()),
                                    null);
                        }
                        return super.visitMethodInvocation(method, ctx);
                    }

                    /**
                     * {@code ::} binds more tightly than these expressions.
                     */
                    private Expression parenthesize(Expression clazz) {
                        if (clazz instanceof J.Ternary || clazz instanceof J.TypeCast || clazz instanceof J.Assignment || clazz instanceof J.SwitchExpression) {
                            return new J.Parentheses<>(Tree.randomId(), clazz.getPrefix(), Markers.EMPTY,
                                    JRightPadded.build(clazz.withPrefix(Space.EMPTY)));
                        }
                        return clazz;
                    }

                    private JavaType.@Nullable Method isInstanceMethod(@Nullable JavaType classType) {
                        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(classType);
                        if (fq != null) {
                            for (JavaType.Method m : fq.getMethods()) {
                                if ("isInstance".equals(m.getName())) {
                                    return m;
                                }
                            }
                        }
                        return null;
                    }
                }
        );
    }
}
