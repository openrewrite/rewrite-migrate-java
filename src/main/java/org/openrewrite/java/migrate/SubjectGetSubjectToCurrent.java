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
package org.openrewrite.java.migrate;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.marker.Markers;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.openrewrite.Tree.randomId;

public class SubjectGetSubjectToCurrent extends Recipe {
    private static final String SUBJECT = "javax.security.auth.Subject";
    private static final MethodMatcher GET_SUBJECT = new MethodMatcher(SUBJECT + " getSubject(java.security.AccessControlContext)");
    private static final MethodMatcher GET_CONTEXT = new MethodMatcher("java.security.AccessController getContext()");
    private static final String REPLACED_CONTEXTS = "replacedContexts";

    @Getter
    final String displayName = "Replace `Subject.getSubject(AccessController.getContext())` with `Subject.current()`";

    @Getter
    final String description = "`Subject.getSubject(AccessControlContext)` always throws an `UnsupportedOperationException` from Java 24 on. " +
            "For the current context `Subject.current()` returns the same subject since Java 18.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(new UsesJavaVersion<>(18), new UsesMethod<>(GET_SUBJECT)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
                        J.Block b = super.visitBlock(block, ctx);
                        Set<String> replaced = getCursor().getMessage(REPLACED_CONTEXTS);
                        if (replaced == null) {
                            return b;
                        }
                        // Remove the variables that only held the context for the replaced calls
                        return b.withStatements(ListUtils.map(b.getStatements(), s -> {
                            J.VariableDeclarations.NamedVariable context = contextVariable(s);
                            return context != null && replaced.contains(context.getSimpleName()) &&
                                    s.getComments().isEmpty() && !isUsed(context, b) ? null : s;
                        }));
                    }

                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        if (!GET_SUBJECT.matches(m) || m.getMethodType() == null || !isCurrentContext(m.getArguments().get(0))) {
                            return m;
                        }
                        maybeRemoveImport("java.security.AccessController");
                        maybeRemoveImport("java.security.AccessControlContext");
                        if (m.getSelect() == null) {
                            maybeRemoveImport(SUBJECT + ".getSubject");
                            maybeAddImport(SUBJECT);
                            m = m.withSelect(new J.Identifier(randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), "Subject", m.getMethodType().getDeclaringType(), null));
                        }
                        JavaType.Method type = m.getMethodType().withName("current").withParameterNames(emptyList()).withParameterTypes(emptyList());
                        return m.withName(m.getName().withSimpleName("current").withType(type))
                                .withMethodType(type)
                                .withArguments(singletonList(new J.Empty(randomId(), Space.EMPTY, Markers.EMPTY)));
                    }

                    private boolean isCurrentContext(Expression argument) {
                        Expression context = argument.unwrap();
                        if (GET_CONTEXT.matches(context)) {
                            return true;
                        }
                        if (!(context instanceof J.Identifier)) {
                            return false;
                        }
                        // A local variable of the same method, as a lambda or a nested class can run in another context
                        String name = ((J.Identifier) context).getSimpleName();
                        for (Cursor c = getCursor(); !isBoundary(c); c = c.getParentTreeCursor()) {
                            if (!(c.getValue() instanceof J.Block)) {
                                continue;
                            }
                            J.Block block = c.getValue();
                            for (Statement s : block.getStatements()) {
                                J.VariableDeclarations.NamedVariable variable = contextVariable(s);
                                if (variable != null && variable.getSimpleName().equals(name)) {
                                    if (isAssigned(name, block)) {
                                        return false;
                                    }
                                    c.computeMessageIfAbsent(REPLACED_CONTEXTS, k -> new HashSet<>()).add(name);
                                    return true;
                                }
                            }
                        }
                        return false;
                    }

                    private boolean isBoundary(Cursor cursor) {
                        Object tree = cursor.getValue();
                        if (tree instanceof J.Block) {
                            // The body of a class holds fields
                            Object parent = cursor.getParentTreeCursor().getValue();
                            return parent instanceof J.ClassDeclaration || parent instanceof J.NewClass;
                        }
                        return tree instanceof J.Lambda || tree instanceof J.MethodDeclaration || !(tree instanceof J);
                    }

                    private J.VariableDeclarations.@Nullable NamedVariable contextVariable(Statement statement) {
                        if (!(statement instanceof J.VariableDeclarations) || ((J.VariableDeclarations) statement).getVariables().size() != 1) {
                            return null;
                        }
                        J.VariableDeclarations.NamedVariable variable = ((J.VariableDeclarations) statement).getVariables().get(0);
                        return variable.getInitializer() != null && GET_CONTEXT.matches(variable.getInitializer().unwrap()) ? variable : null;
                    }

                    private boolean isAssigned(String name, J.Block scope) {
                        return new JavaIsoVisitor<AtomicBoolean>() {
                            @Override
                            public J.Assignment visitAssignment(J.Assignment assignment, AtomicBoolean found) {
                                if (assignment.getVariable().unwrap() instanceof J.Identifier &&
                                        name.equals(((J.Identifier) assignment.getVariable().unwrap()).getSimpleName())) {
                                    found.set(true);
                                }
                                return super.visitAssignment(assignment, found);
                            }
                        }.reduce(scope, new AtomicBoolean()).get();
                    }

                    private boolean isUsed(J.VariableDeclarations.NamedVariable variable, J.Block scope) {
                        return new JavaIsoVisitor<AtomicBoolean>() {
                            @Override
                            public J.Identifier visitIdentifier(J.Identifier identifier, AtomicBoolean found) {
                                if (identifier.getSimpleName().equals(variable.getSimpleName()) && !identifier.getId().equals(variable.getName().getId())) {
                                    found.set(true);
                                }
                                return identifier;
                            }
                        }.reduce(scope, new AtomicBoolean()).get();
                    }
                });
    }
}
