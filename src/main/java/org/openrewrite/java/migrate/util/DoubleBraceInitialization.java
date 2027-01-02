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
package org.openrewrite.java.migrate.util;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.tree.*;

/**
 * A collection filled in the initializer of an anonymous class, such as {@code new ArrayList<>() {{ add("a"); }}}.
 */
class DoubleBraceInitialization {

    /**
     * @param newClass the creation of the collection
     * @param cursor   the cursor at the creation
     * @param add      the method that adds to the collection
     * @param arity    the number of arguments of that method
     * @return the arguments of all calls in order, or null if the collection can't be replaced by an immutable one that holds them
     */
    static @Nullable List<Expression> arguments(J.NewClass newClass, Cursor cursor, MethodMatcher add, int arity) {
        if (newClass.getBody() == null || newClass.getBody().getStatements().size() != 1 ||
                !(newClass.getBody().getStatements().get(0) instanceof J.Block) || needsConcreteClass(newClass, cursor)) {
            return null;
        }
        JavaType collection = newClass.getClazz() == null ? null : newClass.getClazz().getType();
        List<Expression> arguments = new ArrayList<>();
        for (Statement statement : ((J.Block) newClass.getBody().getStatements().get(0)).getStatements()) {
            if (!(statement instanceof J.MethodInvocation)) {
                return null;
            }
            J.MethodInvocation call = (J.MethodInvocation) statement;
            if (!add.matches(call) || call.getArguments().size() != arity || call.getSelect() != null && !isThisOrSuper(call.getSelect())) {
                return null;
            }
            for (Expression argument : call.getArguments()) {
                if (J.Literal.isLiteralValue(argument, null) || usesInstance(argument, collection)) {
                    return null;
                }
                arguments.add(argument);
            }
        }
        // `List.of(array)` would hold the elements of the array
        if (arguments.size() == 1 && arguments.get(0).getType() instanceof JavaType.Array &&
                !(((JavaType.Array) arguments.get(0).getType()).getElemType() instanceof JavaType.Primitive)) {
            return null;
        }
        return arguments;
    }

    /**
     * {@code Set.of(..)} and {@code Map.of(..)} reject an element or key that they hold already.
     */
    static boolean containsEqual(List<Expression> expressions, Expression expression) {
        return expressions.stream().anyMatch(e -> SemanticallyEqual.areEqual(e, expression));
    }

    private static boolean isThisOrSuper(Expression expression) {
        return expression instanceof J.Identifier &&
                ("this".equals(((J.Identifier) expression).getSimpleName()) || "super".equals(((J.Identifier) expression).getSimpleName()));
    }

    /**
     * Outside of the anonymous class, {@code size()} or {@code this} means something else.
     */
    private static boolean usesInstance(Expression argument, @Nullable JavaType collection) {
        return new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, AtomicBoolean found) {
                if (isThisOrSuper(identifier) || identifier.getFieldType() != null && isInherited(identifier.getFieldType().getOwner())) {
                    found.set(true);
                }
                return identifier;
            }

            @Override
            public J.FieldAccess visitFieldAccess(J.FieldAccess fieldAccess, AtomicBoolean found) {
                // Not the name, as in `Outer.this`
                visit(fieldAccess.getTarget(), found);
                return fieldAccess;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                if (method.getSelect() == null && method.getMethodType() != null &&
                        !method.getMethodType().hasFlags(Flag.Static) && isInherited(method.getMethodType().getDeclaringType())) {
                    found.set(true);
                }
                return super.visitMethodInvocation(method, found);
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, AtomicBoolean found) {
                // The body of an anonymous class has an instance of its own
                return super.visitNewClass(newClass.withBody(null), found);
            }

            private boolean isInherited(@Nullable JavaType owner) {
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(owner);
                return type != null && TypeUtils.isAssignableTo(type.getFullyQualifiedName(), collection);
            }
        }.reduce(argument, new AtomicBoolean()).get();
    }

    private static boolean needsConcreteClass(J.NewClass newClass, Cursor cursor) {
        JavaType target = null;
        Cursor parentCursor = cursor.getParentTreeCursor();
        Object parent = parentCursor.getValue();
        if (parent instanceof J.VariableDeclarations.NamedVariable) {
            TypeTree declared = parentCursor.firstEnclosingOrThrow(J.VariableDeclarations.class).getTypeExpression();
            if (!(declared instanceof J.Identifier && "var".equals(((J.Identifier) declared).getSimpleName()))) {
                target = ((J.VariableDeclarations.NamedVariable) parent).getType();
            }
        } else if (parent instanceof J.Assignment) {
            target = ((J.Assignment) parent).getVariable().getType();
        } else if (parent instanceof J.Return) {
            Object owner = parentCursor.dropParentUntil(p -> p instanceof J.MethodDeclaration || p instanceof J.Lambda || p == Cursor.ROOT_VALUE).getValue();
            if (owner instanceof J.MethodDeclaration && ((J.MethodDeclaration) owner).getReturnTypeExpression() != null) {
                target = ((J.MethodDeclaration) owner).getReturnTypeExpression().getType();
            }
        } else if (parent instanceof MethodCall) {
            JavaType.Method method = ((MethodCall) parent).getMethodType();
            List<Expression> arguments = ((MethodCall) parent).getArguments();
            for (int i = 0; method != null && i < arguments.size() && i < method.getParameterTypes().size(); i++) {
                if (arguments.get(i).getId().equals(newClass.getId())) {
                    target = method.getParameterTypes().get(i);
                }
            }
        }
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(target);
        return type != null && type.getKind() == JavaType.FullyQualified.Kind.Class && !TypeUtils.isObject(type);
    }
}
