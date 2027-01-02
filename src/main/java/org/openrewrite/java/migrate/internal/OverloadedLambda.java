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
package org.openrewrite.java.migrate.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.java.tree.*;

public final class OverloadedLambda {
    private OverloadedLambda() {
    }

    /**
     * Whether the expression at this cursor is the body of a lambda that picks an overload by being no statement. In
     * {@code m(x -> !x.isPresent())} only {@code m(Predicate)} fits, but {@code m(x -> x.isEmpty())} also fits
     * {@code m(Consumer)}, which makes the call ambiguous.
     */
    public static boolean selectsOverload(Cursor expression) {
        Cursor lambdaCursor = expression.getParentTreeCursor();
        if (!(lambdaCursor.getValue() instanceof J.Lambda)) {
            return false;
        }
        J.Lambda lambda = lambdaCursor.getValue();
        if (!hasParameterWithoutType(lambda)) {
            return false; // javac then prefers the overload that returns a value
        }
        Object call = lambdaCursor.getParentTreeCursor().getValue();
        if (!(call instanceof MethodCall)) {
            return false;
        }
        JavaType.Method method = ((MethodCall) call).getMethodType();
        int index = indexOf(((MethodCall) call).getArguments(), lambda);
        return method != null && index >= 0 && index < method.getParameterTypes().size() &&
                hasOverload(method.getDeclaringType(), method, index);
    }

    private static boolean hasParameterWithoutType(J.Lambda lambda) {
        return lambda.getParameters().getParameters().stream().anyMatch(p ->
                p instanceof J.VariableDeclarations && ((J.VariableDeclarations) p).getTypeExpression() == null);
    }

    private static int indexOf(List<Expression> arguments, J.Lambda lambda) {
        for (int i = 0; i < arguments.size(); i++) {
            if (arguments.get(i).getId().equals(lambda.getId())) {
                return i;
            }
        }
        return -1;
    }

    private static boolean hasOverload(JavaType.@Nullable FullyQualified type, JavaType.Method method, int index) {
        if (type == null) {
            return false;
        }
        for (JavaType.Method other : type.getMethods()) {
            if (other.getName().equals(method.getName()) &&
                    other.getParameterTypes().size() == method.getParameterTypes().size() &&
                    !rawName(other.getParameterTypes().get(index)).equals(rawName(method.getParameterTypes().get(index)))) {
                return true;
            }
        }
        return hasOverload(type.getSupertype(), method, index) ||
                type.getInterfaces().stream().anyMatch(i -> hasOverload(i, method, index));
    }

    private static String rawName(JavaType type) {
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
        return fq == null ? type.toString() : fq.getFullyQualifiedName();
    }
}
