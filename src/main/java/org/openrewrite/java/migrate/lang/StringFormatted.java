/*
 * Copyright 2024 the original author or authors.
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
package org.openrewrite.java.migrate.lang;

import java.time.Duration;
import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.marker.Markers;

import static java.util.Collections.singletonList;
import static org.openrewrite.Tree.randomId;

@EqualsAndHashCode(callSuper = false)
@Value
public class StringFormatted extends Recipe {

    private static final MethodMatcher STRING_FORMAT = new MethodMatcher("java.lang.String format(String, ..)");

    @Option(displayName = "Add parentheses around the first argument",
            description = "Add parentheses around the first argument if it is not a simple expression. " +
                          "Default true; if false, calls whose first argument would need parentheses are left unchanged.",
            required = false)
    @Nullable
    Boolean addParentheses;

    String displayName = "Prefer `String.formatted(Object...)`";

    String description = "Prefer `String.formatted(Object...)` over `String.format(String, Object...)` in Java 17 or higher.";

    Duration estimatedEffortPerOccurrence = Duration.ofMinutes( 1 );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> check = Preconditions.and(new UsesJavaVersion<>(17), new UsesMethod<>(STRING_FORMAT));
        return Preconditions.check(check, new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation methodInvocation, ExecutionContext ctx) {
                methodInvocation = (J.MethodInvocation) super.visitMethodInvocation(methodInvocation, ctx);
                if (!STRING_FORMAT.matches(methodInvocation) || methodInvocation.getMethodType() == null) {
                    return methodInvocation;
                }

                Expression select = methodInvocation.getSelect();
                if (select != null && !isStringTypeSelect(select)) {
                    // Java evaluates a value qualifier even when the selected method is static.
                    return methodInvocation;
                }

                // No change when change might be controversial, such as string concatenation
                List<Expression> arguments = methodInvocation.getArguments();
                if (isNullExpression(arguments.get(0))) {
                    // An expression of the null type cannot be an instance-call receiver.
                    return methodInvocation;
                }
                boolean wrapperNeeded = wrapperNeeded(arguments.get(0));
                if (Boolean.FALSE.equals(addParentheses) && wrapperNeeded) {
                    return methodInvocation;
                }

                JavaType.Method formatted = methodInvocation.getMethodType().getDeclaringType().getMethods().stream()
                        .filter(it -> "formatted".equals(it.getName()))
                        .findAny()
                        .orElse(null);
                if (formatted == null) {
                    return methodInvocation;
                }

                maybeRemoveImport("java.lang.String.format");
                J.MethodInvocation mi = methodInvocation
                        .withName(methodInvocation.getName().withSimpleName("formatted").withType(formatted))
                        .withMethodType(formatted);
                mi = mi.withSelect(wrapperNeeded ?
                        new J.Parentheses<>(randomId(), Space.EMPTY, Markers.EMPTY,
                                JRightPadded.build(arguments.get(0))) :
                        arguments.get(0).withPrefix(Space.EMPTY));
                mi = mi.withArguments(arguments.subList(1, arguments.size()));
                if (mi.getArguments().isEmpty()) {
                    // To store spaces between the parenthesis of a method invocation argument list
                    // Ensures formatting recipes chained together with this one will still work as expected
                    mi = mi.withArguments(singletonList(new J.Empty(randomId(), Space.EMPTY, Markers.EMPTY)));
                }
                return maybeAutoFormat(methodInvocation, mi, ctx);
            }

            private boolean isNullExpression(Expression expression) {
                expression = expression.unwrap();
                if (expression.getType() == JavaType.Primitive.Null) {
                    return true;
                }
                if (expression instanceof J.Ternary) {
                    J.Ternary ternary = (J.Ternary) expression;
                    // A poly conditional can be attributed as String in an argument context,
                    // although its two null arms have no receiver type on their own.
                    return isNullExpression(ternary.getTruePart()) && isNullExpression(ternary.getFalsePart());
                }
                return false;
            }

            private boolean wrapperNeeded(Expression expression) {
                return !(expression instanceof J.Identifier ||
                         expression instanceof J.Literal ||
                         expression instanceof J.MethodInvocation ||
                         expression instanceof J.FieldAccess);
            }

            private boolean isStringTypeSelect(Expression select) {
                if (select instanceof J.Identifier) {
                    J.Identifier identifier = (J.Identifier) select;
                    return identifier.getFieldType() == null && "String".equals(identifier.getSimpleName());
                }
                return select instanceof J.FieldAccess &&
                       ((J.FieldAccess) select).getName().getFieldType() == null &&
                       ((J.FieldAccess) select).isFullyQualifiedClassReference("java.lang.String");
            }
        });
    }
}
