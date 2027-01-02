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
package org.openrewrite.java.migrate.util;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.MethodCall;
import org.openrewrite.java.tree.TypeUtils;

@EqualsAndHashCode(callSuper = false)
@Value
public class MigrateStringReaderToReaderOf extends Recipe {
    private static final MethodMatcher STRING_READER_CONSTRUCTOR = new MethodMatcher("java.io.StringReader <constructor>(java.lang.String)");
    private static final MethodMatcher TO_STRING_METHOD = new MethodMatcher("java.lang.Object toString()", true);

    String displayName = "Use `Reader.of(CharSequence)` for non-synchronized readers";

    String description = "Migrate `new StringReader(String)` to `Reader.of(CharSequence)` in Java 25+. " +
                "This only applies when assigning to `Reader` variables or returning from methods that return `Reader`. " +
                "The new method creates non-synchronized readers which are more efficient when thread-safety is not required.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(new UsesJavaVersion<>(25), new UsesMethod<>(STRING_READER_CONSTRUCTOR)),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitVariableDeclarations(J.VariableDeclarations mV, ExecutionContext ctx) {
                        if (TypeUtils.isOfClassType(mV.getTypeAsFullyQualified(), "java.io.Reader")) {
                            return mV.withVariables(ListUtils.map(mV.getVariables(), v -> {
                                maybeRemoveImport("java.io.StringReader");
                                maybeAddImport("java.io.Reader");
                                return (J.VariableDeclarations.NamedVariable) new TransformVisitor().visitNonNull(v, ctx, getCursor().getParentOrThrow());
                            }));
                        }
                        return super.visitVariableDeclarations(mV, ctx);
                    }

                    @Override
                    public J visitAssignment(J.Assignment a, ExecutionContext ctx) {
                        if (a.getVariable() instanceof J.Identifier) {
                            J.Identifier variable = (J.Identifier) a.getVariable();
                            if (TypeUtils.isOfClassType(variable.getType(), "java.io.Reader")) {
                                maybeRemoveImport("java.io.StringReader");
                                maybeAddImport("java.io.Reader");
                                return new TransformVisitor().visitNonNull(a, ctx, getCursor().getParentOrThrow());
                            }
                        }
                        return super.visitAssignment(a, ctx);
                    }

                    @Override
                    public J visitReturn(J.Return r, ExecutionContext ctx) {
                        J.MethodDeclaration method = getCursor().firstEnclosing(J.MethodDeclaration.class);
                        if (method != null && method.getReturnTypeExpression() != null) {
                            JavaType returnType = method.getReturnTypeExpression().getType();
                            if (TypeUtils.isOfClassType(returnType, "java.io.Reader")) {
                                maybeRemoveImport("java.io.StringReader");
                                maybeAddImport("java.io.Reader");
                                return new TransformVisitor().visitNonNull(r, ctx, getCursor().getParentOrThrow());
                            }
                        }
                        return super.visitReturn(r, ctx);
                    }
                }
        );
    }

    private static class TransformVisitor extends JavaVisitor<ExecutionContext> {
        @Override
        public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
            if (STRING_READER_CONSTRUCTOR.matches(newClass) && acceptsReader(getCursor())) {
                return JavaTemplate.builder("Reader.of(#{any(java.lang.CharSequence)})")
                        .imports("java.io.Reader")
                        .build()
                        .apply(getCursor(), newClass.getCoordinates().replace(), optimizeCharSequenceToString(newClass.getArguments().get(0)));
            }
            return super.visitNewClass(newClass, ctx);
        }

        /**
         * {@code Reader.of(..)} returns a {@code Reader}, which doesn't fit everywhere a {@code StringReader} does.
         */
        private boolean acceptsReader(Cursor cursor) {
            Cursor parentCursor = cursor.getParentTreeCursor();
            Object parent = parentCursor.getValue();
            if (parent instanceof J.Parentheses || parent instanceof J.Ternary) {
                return acceptsReader(parentCursor);
            }
            if (parent instanceof J.VariableDeclarations.NamedVariable) {
                return isReader(((J.VariableDeclarations.NamedVariable) parent).getType());
            }
            if (parent instanceof J.Assignment) {
                return isReader(((J.Assignment) parent).getVariable().getType());
            }
            if (parent instanceof J.TypeCast) {
                return isReader(((J.TypeCast) parent).getType());
            }
            if (parent instanceof J.Return) {
                Object owner = parentCursor.dropParentUntil(p -> p instanceof J.MethodDeclaration || p instanceof J.Lambda || p == Cursor.ROOT_VALUE).getValue();
                return owner instanceof J.MethodDeclaration && ((J.MethodDeclaration) owner).getReturnTypeExpression() != null &&
                        isReader(((J.MethodDeclaration) owner).getReturnTypeExpression().getType());
            }
            if (parent instanceof J.Yield || parent instanceof J.Case) {
                Cursor owner = parentCursor.dropParentUntil(p -> p instanceof J.SwitchExpression || p instanceof J.Switch || p == Cursor.ROOT_VALUE);
                return owner.getValue() instanceof J.SwitchExpression && acceptsReader(owner);
            }
            if (parent instanceof MethodCall) {
                // With such a parameter, the same method is still called for an argument of type `Reader`
                JavaType.Method method = ((MethodCall) parent).getMethodType();
                int index = ((MethodCall) parent).getArguments().indexOf((Expression) cursor.getValue());
                return method != null && index >= 0 && index < method.getParameterTypes().size() &&
                        (isReader(method.getParameterTypes().get(index)) || TypeUtils.isObject(method.getParameterTypes().get(index)));
            }
            return false;
        }

        private boolean isReader(@Nullable JavaType type) {
            return TypeUtils.isOfClassType(type, "java.io.Reader");
        }

        private Expression optimizeCharSequenceToString(Expression expr) {
            if (expr instanceof J.MethodInvocation) {
                J.MethodInvocation mi = (J.MethodInvocation) expr;
                if (TO_STRING_METHOD.matches(mi) &&
                        mi.getSelect() != null && TypeUtils.isAssignableTo("java.lang.CharSequence", mi.getSelect().getType())) {
                    return mi.getSelect();
                }
            }
            return expr;
        }
    }
}
