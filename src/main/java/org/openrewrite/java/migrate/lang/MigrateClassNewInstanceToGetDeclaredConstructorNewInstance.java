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

import java.util.List;
import java.util.Set;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;

import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;

public class MigrateClassNewInstanceToGetDeclaredConstructorNewInstance extends Recipe {
    private static final MethodMatcher NEW_INSTANCE_MATCHER = new MethodMatcher("java.lang.Class newInstance()");

    @Getter
    final String displayName = "Use `Class#getDeclaredConstructor().newInstance()`";

    @Getter
    final String description = "Use `Class#getDeclaredConstructor().newInstance()` instead of the deprecated `Class#newInstance()` in Java 9 or higher.";

    @Getter
    final Set<String> tags = singleton( "deprecated" );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.and(
                        new UsesJavaVersion<>(9),
                        new UsesMethod<>(NEW_INSTANCE_MATCHER)),
                new NewInstanceToDeclaredConstructorVisitor());
    }

    private static class NewInstanceToDeclaredConstructorVisitor extends JavaIsoVisitor<ExecutionContext> {
        private final JavaType exType = JavaType.buildType("java.lang.Exception");
        private final JavaType thType = JavaType.buildType("java.lang.Throwable");

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
            if (NEW_INSTANCE_MATCHER.matches(mi) && mi.getSelect() != null && handlesNewExceptions(getCursor())) {
                mi = JavaTemplate.apply("#{any()}.getDeclaredConstructor().newInstance()",
                        updateCursor(mi), mi.getCoordinates().replace(), mi.getSelect());
            }
            return mi;
        }

        /**
         * {@code getDeclaredConstructor()} throws {@code NoSuchMethodException}, and {@code Constructor.newInstance()}
         * wraps what the constructor throws in an {@code InvocationTargetException}.
         */
        private boolean handlesNewExceptions(Cursor call) {
            J child = call.getValue();
            for (Cursor c = call.getParentTreeCursor(); c.getValue() instanceof J; c = c.getParentTreeCursor()) {
                J parent = c.getValue();
                if (parent instanceof J.Try) {
                    J.Try tri = (J.Try) parent;
                    if (!child.isScope(tri.getFinally()) && tri.getCatches().stream().noneMatch(child::isScope)) {
                        for (J.Try.Catch catch_ : tri.getCatches()) {
                            JavaType caught = catch_.getParameter().getType();
                            if (isExceptionType(caught)) {
                                return true;
                            }
                            if (!catchesSameExceptions(catch_)) {
                                return false;
                            }
                        }
                    }
                } else if (parent instanceof J.Lambda) {
                    return functionThrowsException(((J.Lambda) parent).getType());
                } else if (parent instanceof J.MethodDeclaration) {
                    List<NameTree> thrown = ((J.MethodDeclaration) parent).getThrows();
                    return thrown != null && thrown.stream().anyMatch(t -> isExceptionType(t.getType()));
                } else if (parent instanceof J.ClassDeclaration ||
                           parent instanceof J.NewClass && child.isScope(((J.NewClass) parent).getBody())) {
                    return false;
                }
                child = parent;
            }
            return false;
        }

        /**
         * Any other {@code catch} may be there for an exception of the constructor, which is wrapped now. And for a class
         * without a constructor that has no parameters, {@code NoSuchMethodException} replaces {@code InstantiationException}.
         */
        private boolean catchesSameExceptions(J.Try.Catch catch_) {
            TypeTree caught = catch_.getParameter().getTree().getTypeExpression();
            List<NameTree> types = caught instanceof J.MultiCatch ? ((J.MultiCatch) caught).getAlternatives() : singletonList(caught);
            return types.stream().allMatch(t -> t != null &&
                    TypeUtils.isAssignableTo("java.lang.ReflectiveOperationException", t.getType()) &&
                    !TypeUtils.isOfClassType(t.getType(), "java.lang.InstantiationException"));
        }

        private boolean functionThrowsException(@Nullable JavaType function) {
            JavaType.FullyQualified type = TypeUtils.asFullyQualified(function);
            return type != null && type.getMethods().stream()
                    .filter(m -> m.hasFlags(Flag.Abstract))
                    .anyMatch(m -> m.getThrownExceptions().stream().anyMatch(this::isExceptionType));
        }

        private boolean isExceptionType(@Nullable JavaType type) {
            return TypeUtils.isOfType(type, exType) ||
                   TypeUtils.isOfType(type, thType);
        }
    }
}
