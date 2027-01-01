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
package org.openrewrite.java.migrate.util;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;
import org.openrewrite.staticanalysis.groovy.GroovyFileChecker;
import org.openrewrite.staticanalysis.kotlin.KotlinFileChecker;

import static java.util.Collections.singletonList;

public class ListFirstAndLast extends Recipe {

    // While more SequencedCollections have `*First` and `*Last` methods, only list has `get`, `add`, and `remove` methods that take an index
    private static final MethodMatcher ADD_MATCHER = new MethodMatcher("java.util.List add(int, ..)", true); // , * fails
    private static final MethodMatcher GET_MATCHER = new MethodMatcher("java.util.List get(int)", true);
    private static final MethodMatcher REMOVE_MATCHER = new MethodMatcher("java.util.List remove(int)", true);
    private static final MethodMatcher SIZE_MATCHER = new MethodMatcher("java.util.List size()", true);

    @Getter
    final String displayName = "Replace `List.get(int)`, `add(int, Object)`, and `remove(int)` with `SequencedCollection` `*First` and `*Last` methods";

    @Getter
    final String description = "Replace `list.get(0)` with `list.getFirst()`, `list.get(list.size() - 1)` with `list.getLast()`, and similar for `add(int, E)` and `remove(int)`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(
                        new UsesJavaVersion<>(21),
                        Preconditions.or(
                                new UsesMethod<>(ADD_MATCHER),
                                new UsesMethod<>(GET_MATCHER),
                                new UsesMethod<>(REMOVE_MATCHER)
                        ),
                        // Dropping the index argument leaves Kotlin index access as `list[]`, and Groovy loses its parentheses
                        Preconditions.not(new KotlinFileChecker<>()),
                        Preconditions.not(new GroovyFileChecker<>())
                ),
                new FirstLastVisitor());
    }

    private static class FirstLastVisitor extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);

            final String operation;
            if (ADD_MATCHER.matches(mi)) {
                operation = "add";
            } else if (GET_MATCHER.matches(mi)) {
                operation = "get";
            } else if (REMOVE_MATCHER.matches(mi)) {
                operation = "remove";
            } else {
                return mi;
            }

            // A list that implements `getFirst()` with its own `get(0)` would call itself forever
            if (isOwnList(mi.getSelect())) {
                return mi;
            }

            // Indexed access throws IndexOutOfBoundsException on an empty list.
            // The sequenced accessors throw NoSuchElementException instead.
            if (!"add".equals(operation) && hasObservingCatch(getCursor())) {
                return mi;
            }

            final String firstOrLast;
            Expression index = mi.getArguments().get(0);
            if (J.Literal.isLiteralValue(index, 0)) {
                firstOrLast = "First";
            } else if (!"add".equals(operation) && isSizeMinusOne(index, mi.getSelect())) {
                firstOrLast = "Last";
            } else {
                return mi;
            }
            return getMethodInvocation(mi, operation, firstOrLast);
        }

        private static boolean isOwnList(@Nullable Expression select) {
            Expression list = select == null ? null : select.unwrap();
            if (list instanceof J.FieldAccess) {
                list = ((J.FieldAccess) list).getName();
            }
            return list == null ||
                   list instanceof J.Identifier &&
                   ("this".equals(((J.Identifier) list).getSimpleName()) || "super".equals(((J.Identifier) list).getSimpleName()));
        }

        private static boolean hasObservingCatch(Cursor cursor) {
            Object child = null;
            for (Iterator<Object> path = cursor.getPath(); path.hasNext(); ) {
                Object parent = path.next();
                if (parent instanceof J.MethodDeclaration || parent instanceof J.Lambda) {
                    break;
                }
                if (parent instanceof J.Try) {
                    J.Try tryable = (J.Try) parent;
                    if ((tryable.getBody() == child || child instanceof J.Try.Resource) &&
                            tryable.getCatches().stream().anyMatch(FirstLastVisitor::observesEmptyListException)) {
                        return true;
                    }
                }
                if (parent instanceof J) {
                    child = parent;
                }
            }
            return false;
        }

        private static boolean observesEmptyListException(J.Try.Catch catchClause) {
            TypeTree caught = catchClause.getParameter().getTree().getTypeExpression();
            if (caught instanceof J.MultiCatch) {
                for (NameTree alternative : ((J.MultiCatch) caught).getAlternatives()) {
                    if (observesEmptyListException(alternative.getType())) {
                        return true;
                    }
                }
                return false;
            }
            return caught != null && observesEmptyListException(caught.getType());
        }

        private static boolean observesEmptyListException(@Nullable JavaType caught) {
            return TypeUtils.isAssignableTo("java.lang.IndexOutOfBoundsException", caught) ||
                   TypeUtils.isAssignableTo("java.util.NoSuchElementException", caught) ||
                   TypeUtils.isOfClassType(caught, "java.lang.RuntimeException") ||
                   TypeUtils.isOfClassType(caught, "java.lang.Exception") ||
                   TypeUtils.isOfClassType(caught, "java.lang.Throwable");
        }

        private static J.MethodInvocation getMethodInvocation(J.MethodInvocation mi, String operation, String firstOrLast) {
            List<Expression> arguments = new ArrayList<>();
            final JavaType.Method newMethodType;
            JavaType.Method originalMethodType = mi.getMethodType();
            if ("add".equals(operation)) {
                arguments.add(mi.getArguments().get(1).withPrefix(Space.EMPTY));
                newMethodType = originalMethodType
                        .withName(operation + firstOrLast)
                        .withParameterNames(singletonList(originalMethodType.getParameterNames().get(1)))
                        .withParameterTypes(singletonList(originalMethodType.getParameterTypes().get(1)));
            } else {
                newMethodType = originalMethodType
                        .withName(operation + firstOrLast)
                        .withParameterNames(null)
                        .withParameterTypes(null);
            }
            return mi.withName(mi.getName().withSimpleName(operation + firstOrLast).withType(newMethodType))
                    .withArguments(arguments)
                    .withMethodType(newMethodType);
        }

        private static boolean isSizeMinusOne(Expression index, @Nullable Expression select) {
            // Both `x` in `x.get(x.size() - 1)` must evaluate to the same list, so only allow side effect free selects
            if (!isSideEffectFree(select) || !(index.unwrap() instanceof J.Binary)) {
                return false;
            }
            J.Binary binary = (J.Binary) index.unwrap();
            return binary.getOperator() == J.Binary.Type.Subtraction &&
                   J.Literal.isLiteralValue(binary.getRight(), 1) &&
                   SIZE_MATCHER.matches(binary.getLeft()) &&
                   SemanticallyEqual.areEqual(select, ((J.MethodInvocation) binary.getLeft()).getSelect());
        }

        private static boolean isSideEffectFree(@Nullable Expression select) {
            if (select instanceof J.FieldAccess) {
                return isSideEffectFree(((J.FieldAccess) select).getTarget());
            }
            return select instanceof J.Identifier;
        }
    }
}
