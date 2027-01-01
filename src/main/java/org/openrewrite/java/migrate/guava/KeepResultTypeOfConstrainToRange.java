/*
 * Copyright 2027 the original author or authors.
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

import lombok.Getter;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static java.util.Collections.singleton;

/**
 * {@code Math.clamp} is overloaded, and its result type depends on the types of the arguments. {@code constrainToRange} has one
 * version in each class. So {@code Math.clamp} can return a narrower type for the same arguments.
 */
public class KeepResultTypeOfConstrainToRange extends Recipe {
    private static final MethodMatcher DOUBLES = new MethodMatcher("com.google.common.primitives.Doubles constrainToRange(double, double, double)");
    private static final MethodMatcher FLOATS = new MethodMatcher("com.google.common.primitives.Floats constrainToRange(float, float, float)");
    private static final MethodMatcher LONGS = new MethodMatcher("com.google.common.primitives.Longs constrainToRange(long, long, long)");

    private static final Set<String> DOUBLE = singleton("java.lang.Double");
    private static final Set<String> FLOAT = singleton("java.lang.Float");
    private static final Set<String> INT = new HashSet<>(Arrays.asList("java.lang.Integer", "java.lang.Short", "java.lang.Byte", "java.lang.Character"));

    @Getter
    final String displayName = "Keep the result type of `constrainToRange`";

    @Getter
    final String description = "Makes one argument of Guava's `constrainToRange` a `double`, `float` or `long` where `Math#clamp` would " +
            "return another type than `constrainToRange` does. With two `int` bounds, for example, Java picks " +
            "`Math#clamp(long, int, int)`, which returns an `int`.";

    @Getter
    final Set<String> tags = singleton("guava");

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(DOUBLES), new UsesMethod<>(FLOATS), new UsesMethod<>(LONGS)), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                if (DOUBLES.matches(mi) && mi.getArguments().stream().noneMatch(a -> isOneOf(a, DOUBLE))) {
                    return castArgument(mi, 0, "double");
                }
                if (FLOATS.matches(mi) && mi.getArguments().stream().noneMatch(a -> isOneOf(a, FLOAT))) {
                    return castArgument(mi, 0, "float");
                }
                if (LONGS.matches(mi) && isOneOf(mi.getArguments().get(1), INT) && isOneOf(mi.getArguments().get(2), INT)) {
                    return castArgument(mi, 1, "long");
                }
                return mi;
            }

            private J.MethodInvocation castArgument(J.MethodInvocation mi, int index, String type) {
                Expression argument = mi.getArguments().get(index);
                Expression cast = JavaTemplate.<Expression>apply("(" + type + ") #{any()}", new Cursor(getCursor(), argument),
                        argument.getCoordinates().replace(), argument.withPrefix(Space.EMPTY));
                return mi.withArguments(ListUtils.map(mi.getArguments(), (i, a) -> i == index ? cast.withPrefix(a.getPrefix()) : a));
            }

            private boolean isOneOf(Expression argument, Set<String> boxes) {
                JavaType type = argument.getType();
                if (type instanceof JavaType.Primitive) {
                    return boxes.contains(((JavaType.Primitive) type).getClassName());
                }
                JavaType.FullyQualified box = TypeUtils.asFullyQualified(type);
                return box != null && boxes.contains(box.getFullyQualifiedName());
            }
        });
    }
}
