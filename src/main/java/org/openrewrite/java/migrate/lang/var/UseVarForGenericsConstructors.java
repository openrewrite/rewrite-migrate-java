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
package org.openrewrite.java.migrate.lang.var;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.*;

public class UseVarForGenericsConstructors extends Recipe {
    @Getter
    final String displayName = "Apply `var` to generic constructors";

    @Getter
    final String description = "Apply `var` to generics variables initialized by constructor calls.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new UsesJavaVersion<>(10),
                new UseVarForGenericsConstructorsVisitor());
    }

    static final class UseVarForGenericsConstructorsVisitor extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations vd, ExecutionContext ctx) {
            vd = super.visitVariableDeclarations(vd, ctx);

            boolean isGeneralApplicable = DeclarationCheck.isVarApplicable(this.getCursor(), vd);
            if (!isGeneralApplicable) {
                return vd;
            }

            // Recipe specific
            boolean isPrimitive = DeclarationCheck.isPrimitive(vd);
            boolean usesNoGenerics = !DeclarationCheck.useGenerics(vd);
            boolean usesTernary = DeclarationCheck.initializedByTernary(vd);
            if (isPrimitive || usesTernary || usesNoGenerics) {
                return vd;
            }

            // Now we deal with generics
            J.VariableDeclarations.NamedVariable variable = vd.getVariables().get(0);
            List<JavaType> leftTypes = extractTypeParameters(variable.getVariableType());
            List<JavaType> rightTypes = extractTypeParameters(variable.getInitializer());
            if (rightTypes == null || (leftTypes.isEmpty() && rightTypes.isEmpty())) {
                return vd;
            }

            // Java does not support declaration-site variance (see https://openjdk.org/jeps/300), things like `var x = new ArrayList<? extends Object>()` do not compile.
            // Therefore, skip variable declarations with generic wildcards.
            boolean genericHasBounds = anyTypeHasBounds(leftTypes);
            if (genericHasBounds) {
                return vd;
            }

            // Switching to var narrows the variable type to the initializer's concrete type, which can break later
            // reassignments that rely on the declared (super)type. Skip when types differ and the variable is reassigned.
            Expression initializer = variable.getInitializer();
            if (initializer != null && !TypeUtils.isOfType(vd.getType(), initializer.unwrap().getType()) &&
                    DeclarationCheck.isReassigned(getCursor(), vd)) {
                return vd;
            }

            // With a diamond, the declared type arguments are only valid on the constructor when they match what was
            // inferred, which is not the case when the constructed class maps its type parameters differently.
            if (rightTypes.isEmpty() && !leftTypes.isEmpty() &&
                    !typeArgumentsMatch(leftTypes, initializer == null ? null : initializer.getType())) {
                return vd;
            }
            if (rightTypes.isEmpty() && !leftTypes.isEmpty() && initializer instanceof J.NewClass &&
                    DeclarationCheck.typeArgumentsMaySelectAnotherConstructor((J.NewClass) initializer)) {
                return vd;
            }

            if (vd.getType() instanceof JavaType.FullyQualified) {
                maybeRemoveImport((JavaType.FullyQualified) vd.getType());
            }

            J.VariableDeclarations finalVd = vd;
            return DeclarationCheck.<J.NewClass>transformToVar(vd, it -> {
                // If left is defined but right is not, copy types from typeExpression to initializer
                if (rightTypes.isEmpty() && !leftTypes.isEmpty() && finalVd.getTypeExpression() instanceof J.ParameterizedType && it.getClazz() instanceof J.ParameterizedType) {
                    J.ParameterizedType typedInitializerClazz = ((J.ParameterizedType) it.getClazz())
                            .withTypeParameters(((J.ParameterizedType) finalVd.getTypeExpression()).getTypeParameters());
                    return it.withClazz(typedInitializerClazz);
                }
                return it;
            });
        }

        private static boolean typeArgumentsMatch(List<JavaType> declared, @Nullable JavaType constructed) {
            if (!(constructed instanceof JavaType.Parameterized)) {
                return false;
            }
            List<JavaType> inferred = ((JavaType.Parameterized) constructed).getTypeParameters();
            if (declared.size() != inferred.size()) {
                return false;
            }
            for (int i = 0; i < declared.size(); i++) {
                if (!TypeUtils.isOfType(declared.get(i), inferred.get(i))) {
                    return false;
                }
            }
            return true;
        }

        private static Boolean anyTypeHasBounds(List<JavaType> leftTypes) {
            for (JavaType type : leftTypes) {
                if (type instanceof JavaType.Parameterized) {
                    return anyTypeHasBounds(((JavaType.Parameterized) type).getTypeParameters());
                }
                if (type instanceof JavaType.GenericTypeVariable) {
                    return !((JavaType.GenericTypeVariable) type).getBounds().isEmpty();
                }
            }
            return false;
        }

        /**
         * Tries to extract the generic parameters from the expression,
         * if the Initializer is no new class or not of a parameterized type, returns null to signal "no info".
         * if the initializer uses empty diamonds, use an empty list to signal no type information
         *
         * @param initializer to extract parameters from
         * @return null or list of type parameters in diamond
         */
        private @Nullable List<JavaType> extractTypeParameters(@Nullable Expression initializer) {
            if (initializer instanceof J.NewClass) {
                TypeTree clazz = ((J.NewClass) initializer).getClazz();
                if (clazz instanceof J.ParameterizedType) {
                    List<Expression> typeParameters = ((J.ParameterizedType) clazz).getTypeParameters();
                    List<JavaType> params = new ArrayList<>();
                    if (typeParameters != null) {
                        for (Expression curType : typeParameters) {
                            JavaType type = curType.getType();
                            if (type != null) {
                                params.add(type);
                            }
                        }
                    }
                    return params;
                }
            }
            return null;
        }

        private List<JavaType> extractTypeParameters(JavaType.@Nullable Variable variable) {
            if (variable != null && variable.getType() instanceof JavaType.Parameterized) {
                return ((JavaType.Parameterized) variable.getType()).getTypeParameters();
            }
            return new ArrayList<>();
        }
    }
}
