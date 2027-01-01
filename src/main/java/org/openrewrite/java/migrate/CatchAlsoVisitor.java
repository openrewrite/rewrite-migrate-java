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
package org.openrewrite.java.migrate;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Tree;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.FindMethods;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;

/**
 * Where a {@code try} calls a method that throws another exception since a newer Java version, the {@code catch} of the
 * exception it threw before also catches the new one. It keeps catching the old one, which other code in the
 * {@code try} can throw as well. Both exceptions are runtime exceptions, and neither extends the other.
 */
@RequiredArgsConstructor
class CatchAlsoVisitor extends JavaIsoVisitor<ExecutionContext> {
    private final String methodPattern;
    private final String oldException;
    private final Class<? extends RuntimeException> newException;

    @Override
    public J.Try visitTry(J.Try tryStatement, ExecutionContext ctx) {
        J.Try try_ = super.visitTry(tryStatement, ctx);
        if (!callsMethod(try_) || isNewExceptionCaught(try_.getCatches())) {
            return try_;
        }
        return try_.withCatches(ListUtils.map(try_.getCatches(), catch_ -> {
            J.VariableDeclarations parameter = catch_.getParameter().getTree();
            TypeTree type = parameter.getTypeExpression();
            if (type == null || !TypeUtils.isOfClassType(type.getType(), oldException) || !fitsBothExceptions(catch_)) {
                return catch_;
            }
            maybeAddImport(newException.getName());
            J.Identifier added = new J.Identifier(Tree.randomId(), Space.SINGLE_SPACE, Markers.EMPTY, emptyList(),
                    newException.getSimpleName(), JavaType.buildType(newException.getName()), null);
            J.MultiCatch both = new J.MultiCatch(Tree.randomId(), type.getPrefix(), Markers.EMPTY, Arrays.asList(
                    JRightPadded.<NameTree>build(type.withPrefix(Space.EMPTY)).withAfter(Space.SINGLE_SPACE),
                    JRightPadded.<NameTree>build(added)));
            return catch_.withParameter(catch_.getParameter().withTree(parameter.withTypeExpression(both)));
        }));
    }

    private boolean callsMethod(J.Try try_) {
        return !FindMethods.find(try_.getBody(), methodPattern).isEmpty() ||
                try_.getResources() != null && try_.getResources().stream()
                        .anyMatch(resource -> !FindMethods.find(resource, methodPattern).isEmpty());
    }

    /**
     * Java rejects a {@code catch} of an exception that an earlier one catches already.
     */
    private boolean isNewExceptionCaught(List<J.Try.Catch> catches) {
        boolean beforeOldException = true;
        for (J.Try.Catch catch_ : catches) {
            JavaType caught = catch_.getParameter().getType();
            beforeOldException &= !TypeUtils.isOfClassType(caught, oldException);
            List<JavaType> alternatives = caught instanceof JavaType.MultiCatch ?
                    ((JavaType.MultiCatch) caught).getThrowableTypes() : singletonList(caught);
            for (JavaType alternative : alternatives) {
                if (TypeUtils.isOfClassType(alternative, newException.getName()) ||
                        beforeOldException && isSuperclass(alternative, newException)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * With both exceptions the parameter is only a {@link RuntimeException}, and can't be assigned.
     */
    private static boolean fitsBothExceptions(J.Try.Catch catch_) {
        String name = catch_.getParameter().getTree().getVariables().get(0).getSimpleName();
        return new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, AtomicBoolean fits) {
                if (identifier.getFieldType() != null && name.equals(identifier.getSimpleName()) && !fitsRuntimeException(getCursor())) {
                    fits.set(false);
                }
                return identifier;
            }
        }.reduce(catch_.getBody(), new AtomicBoolean(true)).get();
    }

    private static boolean fitsRuntimeException(Cursor exception) {
        Cursor parent = exception.getParentTreeCursor();
        if (parent.getValue() instanceof J.Parentheses) {
            return fitsRuntimeException(parent);
        }
        J used = exception.getValue();
        Object user = parent.getValue();
        if (user instanceof J.MethodInvocation) {
            J.MethodInvocation call = (J.MethodInvocation) user;
            return call.getSelect() == used ?
                    call.getMethodType() != null && isSuperclass(call.getMethodType().getDeclaringType(), RuntimeException.class) :
                    isSuperclass(parameterType(call.getMethodType(), call.getArguments().indexOf(used)), RuntimeException.class);
        }
        if (user instanceof J.NewClass) {
            J.NewClass created = (J.NewClass) user;
            return isSuperclass(parameterType(created.getConstructorType(), created.getArguments().indexOf(used)), RuntimeException.class);
        }
        return user instanceof J.Throw || user instanceof J.Binary;
    }

    private static @Nullable JavaType parameterType(JavaType.@Nullable Method method, int index) {
        if (method == null || index < 0 || method.getParameterTypes().isEmpty()) {
            return null;
        }
        List<JavaType> parameters = method.getParameterTypes();
        JavaType parameter = parameters.get(Math.min(index, parameters.size() - 1));
        return method.hasFlags(Flag.Varargs) && index >= parameters.size() - 1 && parameter instanceof JavaType.Array ?
                ((JavaType.Array) parameter).getElemType() : parameter;
    }

    private static boolean isSuperclass(@Nullable JavaType type, Class<?> exception) {
        for (Class<?> superclass = exception; superclass != null; superclass = superclass.getSuperclass()) {
            if (TypeUtils.isOfClassType(type, superclass.getName())) {
                return true;
            }
        }
        return false;
    }
}
