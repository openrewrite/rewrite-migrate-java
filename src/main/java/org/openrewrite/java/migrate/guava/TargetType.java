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
package org.openrewrite.java.migrate.guava;

import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.java.tree.*;

/**
 * The type that the code around an expression expects of it. Unlike a method call, a method reference only compiles
 * where that type is a functional interface.
 */
class TargetType {
    private final String expressionType;

    private TargetType(String expressionType) {
        this.expressionType = expressionType;
    }

    /**
     * @param cursor a cursor at an expression whose type is a functional interface
     * @return true if a method reference can take the place of the expression
     */
    static boolean acceptsMethodReference(Cursor cursor) {
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(((Expression) cursor.getValue()).getType());
        if (type == null) {
            return false;
        }
        JavaType.FullyQualified target = TypeUtils.asFullyQualified(new TargetType(type.getFullyQualifiedName()).of(cursor));
        return target != null && target.getKind() == JavaType.FullyQualified.Kind.Interface;
    }

    private @Nullable JavaType of(Cursor cursor) {
        Cursor parentCursor = cursor.getParentTreeCursor();
        Object parent = parentCursor.getValue();
        if (parent instanceof J.Parentheses || parent instanceof J.Ternary) {
            return of(parentCursor);
        }
        if (parent instanceof J.VariableDeclarations.NamedVariable) {
            TypeTree declared = parentCursor.firstEnclosingOrThrow(J.VariableDeclarations.class).getTypeExpression();
            boolean inferred = declared == null || declared instanceof J.Identifier && "var".equals(((J.Identifier) declared).getSimpleName());
            return inferred ? null : ((J.VariableDeclarations.NamedVariable) parent).getType();
        }
        if (parent instanceof J.Assignment) {
            return ((J.Assignment) parent).getVariable().getType();
        }
        if (parent instanceof J.TypeCast) {
            return ((J.TypeCast) parent).getType();
        }
        if (parent instanceof J.NewArray) {
            JavaType array = ((J.NewArray) parent).getType();
            return array instanceof JavaType.Array ? ((JavaType.Array) array).getElemType() : null;
        }
        if (parent instanceof J.Return) {
            Cursor owner = enclosing(parentCursor, p -> p instanceof J.MethodDeclaration || p instanceof J.Lambda);
            if (owner.getValue() instanceof J.MethodDeclaration) {
                TypeTree returned = ((J.MethodDeclaration) owner.getValue()).getReturnTypeExpression();
                return returned == null ? null : returned.getType();
            }
            return ofLambdaResult(owner);
        }
        if (parent instanceof J.Lambda) {
            return ofLambdaResult(parentCursor);
        }
        if (parent instanceof J.Yield || parent instanceof J.Case) {
            Cursor owner = enclosing(parentCursor, p -> p instanceof J.SwitchExpression || p instanceof J.Switch);
            return owner.getValue() instanceof J.SwitchExpression ? of(owner) : null;
        }
        if (parent instanceof J.MethodInvocation) {
            J.MethodInvocation call = (J.MethodInvocation) parent;
            return ofArgument(call.getMethodType(), call.getArguments(), false, cursor);
        }
        if (parent instanceof J.NewClass) {
            J.NewClass call = (J.NewClass) parent;
            boolean diamond = call.getClazz() instanceof J.ParameterizedType &&
                    ((J.ParameterizedType) call.getClazz()).getTypeParameters() != null &&
                    ((J.ParameterizedType) call.getClazz()).getTypeParameters().stream().anyMatch(J.Empty.class::isInstance);
            return ofArgument(call.getConstructorType(), call.getArguments(), diamond, cursor);
        }
        return null;
    }

    private static Cursor enclosing(Cursor cursor, Predicate<Object> owner) {
        return cursor.dropParentUntil(p -> owner.test(p) || p == Cursor.ROOT_VALUE);
    }

    private @Nullable JavaType ofLambdaResult(Cursor lambda) {
        JavaType.FullyQualified target = TypeUtils.asFullyQualified(lambda.getValue() instanceof J.Lambda ? of(lambda) : null);
        if (target == null) {
            return null;
        }
        for (JavaType.Method method : target.getMethods()) {
            if (method.hasFlags(Flag.Abstract)) {
                return resolve(method.getReturnType(), target);
            }
        }
        return null;
    }

    private static @Nullable JavaType resolve(JavaType type, JavaType.FullyQualified owner) {
        if (!(type instanceof JavaType.GenericTypeVariable) || !(owner instanceof JavaType.Parameterized)) {
            return type;
        }
        List<JavaType> declared = ((JavaType.Parameterized) owner).getType().getTypeParameters();
        for (int i = 0; i < declared.size(); i++) {
            if (declared.get(i) instanceof JavaType.GenericTypeVariable &&
                    ((JavaType.GenericTypeVariable) declared.get(i)).getName().equals(((JavaType.GenericTypeVariable) type).getName())) {
                JavaType argument = ((JavaType.Parameterized) owner).getTypeParameters().get(i);
                // `Supplier<? extends Executor>`
                return argument instanceof JavaType.GenericTypeVariable && ((JavaType.GenericTypeVariable) argument).getBounds().size() == 1 ?
                        ((JavaType.GenericTypeVariable) argument).getBounds().get(0) : argument;
            }
        }
        return null;
    }

    private @Nullable JavaType ofArgument(JavaType.@Nullable Method method, List<Expression> arguments, boolean inferred, Cursor cursor) {
        int index = arguments.indexOf((Expression) cursor.getValue());
        if (method == null || index < 0) {
            return null;
        }
        JavaType type = parameter(method, index);
        if (inferred || dependsOnTypeVariable(method, index, cursor.getValue() instanceof J.Lambda)) {
            // A method reference doesn't take part in inferring the type variable, so the call's own target has to settle it
            JavaType outer = of(cursor.getParentTreeCursor());
            return outer != null && TypeUtils.toString(outer).contains(expressionType) ? type : null;
        }
        return type;
    }

    /**
     * A method reference fits the parameter {@code Predicate<T>}, but not the parameter {@code T}.
     * It can't be the result of a lambda for the parameter {@code Supplier<T>} either.
     */
    private static boolean dependsOnTypeVariable(JavaType.Method call, int index, boolean lambda) {
        for (JavaType.Method method : call.getDeclaringType().getMethods()) {
            if (method.getName().equals(call.getName()) && method.getParameterTypes().size() == call.getParameterTypes().size()) {
                JavaType parameter = parameter(method, index);
                if ((lambda || parameter instanceof JavaType.GenericTypeVariable) && mentions(parameter, method.getDeclaredFormalTypeNames())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean mentions(@Nullable JavaType type, List<String> typeVariables) {
        if (type instanceof JavaType.GenericTypeVariable) {
            JavaType.GenericTypeVariable variable = (JavaType.GenericTypeVariable) type;
            return typeVariables.contains(variable.getName()) ||
                    "?".equals(variable.getName()) && variable.getBounds().stream().anyMatch(b -> mentions(b, typeVariables));
        }
        return type instanceof JavaType.Parameterized &&
                ((JavaType.Parameterized) type).getTypeParameters().stream().anyMatch(t -> mentions(t, typeVariables));
    }

    private static @Nullable JavaType parameter(JavaType.Method method, int index) {
        List<JavaType> parameters = method.getParameterTypes();
        int last = parameters.size() - 1;
        if (index >= last && method.hasFlags(Flag.Varargs) && parameters.get(last) instanceof JavaType.Array) {
            return ((JavaType.Array) parameters.get(last)).getElemType();
        }
        return index <= last ? parameters.get(index) : null;
    }
}
