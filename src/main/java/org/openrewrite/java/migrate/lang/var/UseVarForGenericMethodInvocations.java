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
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import static java.util.Objects.requireNonNull;

public class UseVarForGenericMethodInvocations extends Recipe {
    @Getter
    final String displayName = "Apply `var` to generic method invocations";

    @Getter
    final String description = "Apply `var` to variables initialized by invocations of generic methods. " +
            "Invocations with neither type nor method arguments are left alone, as their type arguments are inferred from the declared type, " +
            "which `var` would lose.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new UsesJavaVersion<>(10),
                new UseVarForGenericMethodInvocations.UseVarForGenericsVisitor());
    }

    static final class UseVarForGenericsVisitor extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations vd, ExecutionContext ctx) {
            vd = super.visitVariableDeclarations(vd, ctx);

            boolean isGeneralApplicable = DeclarationCheck.isVarApplicable(this.getCursor(), vd);
            if (!isGeneralApplicable) {
                return vd;
            }

            if (DeclarationCheck.isPrimitive(vd) ||
                    DeclarationCheck.initializedByTernary(vd) ||
                    !DeclarationCheck.useGenerics(vd)) {
                return vd;
            }

            Expression originalInitializer = vd.getVariables().get(0).getInitializer();
            if (originalInitializer == null || !(originalInitializer.unwrap() instanceof J.MethodInvocation)) {
                return vd;
            }
            J.MethodInvocation invocation = (J.MethodInvocation) originalInitializer.unwrap();

            // If no type parameters and no arguments are present, we assume the type is too hard to determine
            if (invocation.getTypeParameters() == null && allArgumentsEmpty(invocation)) {
                return vd;
            }

            // Switching to var narrows the variable type to the initializer's concrete type, which can break later
            // reassignments that rely on the declared (super)type. Skip when types differ and the variable is reassigned.
            if (!TypeUtils.isOfType(vd.getType(), invocation.getType()) &&
                    DeclarationCheck.isReassigned(getCursor(), vd)) {
                return vd;
            }

            if (DeclarationCheck.targetTypeInferenceWidens(invocation)) {
                return vd;
            }

            if (hasArgumentInferredFromDeclaredType(invocation)) {
                return vd;
            }

            // Only a qualified invocation can carry a type witness (JLS 15.12), so an unqualified call whose return
            // type still mentions a type variable has no way to hold on to the type the declaration pinned down.
            if (invocation.getSelect() == null && invocation.getTypeParameters() == null &&
                    invocation.getMethodType() != null && containsGenericTypeVariable(invocation.getMethodType().getReturnType())) {
                return vd;
            }

            if (hasDiamondWithOtherTypeParameters(invocation, vd)) {
                return vd;
            }

            // Nothing but the declared type says what `HashMap.newHashMap(3)` holds, unless a type witness takes its place
            if (DeclarationCheck.initializedByUnresolvableGenericMethod(invocation) && !takesTypeWitness(invocation, vd)) {
                return vd;
            }

            if (vd.getType() instanceof JavaType.FullyQualified) {
                maybeRemoveImport((JavaType.FullyQualified) vd.getType());
            }

            if (invocation != originalInitializer) {
                J.MethodInvocation unwrapped = invocation.withPrefix(originalInitializer.getPrefix());
                vd = vd.withVariables(ListUtils.mapFirst(vd.getVariables(), nv -> nv.withInitializer(unwrapped)));
            }

            J.VariableDeclarations finalVd = vd;
            return DeclarationCheck.transformToVar(vd, (J.MethodInvocation mi) -> makeNestedGenericsExplicit(mi, finalVd));
        }

        /**
         * Makes nested generic types explicit by replacing diamond operators in constructor calls
         * with explicit type parameters based on the variable declaration type.
         * Also adds explicit type parameters to the method invocation itself when needed.
         */
        private J.MethodInvocation makeNestedGenericsExplicit(J.MethodInvocation mi, J.VariableDeclarations vd) {
            if (!(vd.getTypeExpression() instanceof J.ParameterizedType)) {
                return mi;
            }

            List<Expression> leftTypeParams = ((J.ParameterizedType) vd.getTypeExpression()).getTypeParameters();
            if (leftTypeParams == null || leftTypeParams.isEmpty()) {
                return mi;
            }

            // Add explicit type parameters when the method is generic and the return type's type parameter matches a type parameter from the declaring class
            if (DeclarationCheck.initializedByUnresolvableGenericMethod(mi) && takesTypeWitness(mi, vd)) {
                List<JRightPadded<Expression>> typeParamsList = new ArrayList<>();
                for (Expression typeParam : leftTypeParams) {
                    typeParamsList.add(JRightPadded.build(typeParam));
                }
                mi = mi.withTypeParameters(JContainer.build(Space.EMPTY, typeParamsList, Markers.EMPTY));
            }

            return mi.withArguments(ListUtils.map(mi.getArguments(), arg -> {
                if (arg instanceof J.NewClass) {
                    J.NewClass newClass = (J.NewClass) arg;
                    if (hasDiamond(newClass)) {
                        J.ParameterizedType rightType = (J.ParameterizedType) newClass.getClazz();
                        return newClass.withClazz(requireNonNull(rightType).withTypeParameters(leftTypeParams));
                    }
                }
                return arg;
            }));
        }

        /**
         * Without the declared type, {@code <T extends A> T with(..)} as an argument no longer pins the outer type
         * argument to {@code A}, so {@code List.of(a.with(..), b.with(..))} becomes a {@code List<Object>}.
         */
        private static boolean hasArgumentInferredFromDeclaredType(J.MethodInvocation invocation) {
            if (invocation.getTypeParameters() != null) {
                return false;
            }
            for (Expression argument : invocation.getArguments()) {
                Expression unwrapped = argument.unwrap();
                if (unwrapped instanceof J.MethodInvocation &&
                        ((J.MethodInvocation) unwrapped).getTypeParameters() == null &&
                        returnsOwnTypeVariable(((J.MethodInvocation) unwrapped).getMethodType())) {
                    return true;
                }
            }
            return false;
        }

        // The type of an invocation holds the inferred return type, so look for the declaration in the declaring type
        private static boolean returnsOwnTypeVariable(JavaType.@Nullable Method invoked) {
            if (invoked == null) {
                return false;
            }
            for (JavaType.Method declared : invoked.getDeclaringType().getMethods()) {
                if (declared.getName().equals(invoked.getName()) &&
                        declared.getParameterTypes().size() == invoked.getParameterTypes().size() &&
                        declared.getReturnType() instanceof JavaType.GenericTypeVariable) {
                    String name = ((JavaType.GenericTypeVariable) declared.getReturnType()).getName();
                    return invoked.getDeclaringType().getTypeParameters().stream()
                            .noneMatch(t -> t instanceof JavaType.GenericTypeVariable && name.equals(((JavaType.GenericTypeVariable) t).getName()));
                }
            }
            return false;
        }

        private static boolean takesTypeWitness(J.MethodInvocation mi, J.VariableDeclarations vd) {
            if (mi.getTypeParameters() != null || mi.getMethodType() == null || !(vd.getTypeExpression() instanceof J.ParameterizedType)) {
                return false;
            }
            List<Expression> declared = ((J.ParameterizedType) vd.getTypeExpression()).getTypeParameters();
            return declared != null && !declared.isEmpty() && !containsWildcard(declared) &&
                    containsGenericTypeVariable(mi.getMethodType().getReturnType());
        }

        private static boolean containsWildcard(List<Expression> typeParams) {
            for (Expression typeParam : typeParams) {
                if (typeParam instanceof J.Wildcard) {
                    return true;
                }
            }
            return false;
        }

        private static boolean containsGenericTypeVariable(JavaType type) {
            if (type instanceof JavaType.GenericTypeVariable) {
                return true;
            }

            if (type instanceof JavaType.Parameterized) {
                for (JavaType typeParam : ((JavaType.Parameterized) type).getTypeParameters()) {
                    if (containsGenericTypeVariable(typeParam)) {
                        return true;
                    }
                }
            }

            return false;
        }

        /**
         * The declared type arguments can't replace the diamond of a class with another number of type parameters,
         * such as in {@code Set<T> set = Collections.newSetFromMap(new IdentityHashMap<>())}.
         */
        private static boolean hasDiamondWithOtherTypeParameters(J.MethodInvocation invocation, J.VariableDeclarations vd) {
            if (!(vd.getType() instanceof JavaType.Parameterized)) {
                return false;
            }
            int declared = ((JavaType.Parameterized) vd.getType()).getTypeParameters().size();
            for (Expression argument : invocation.getArguments()) {
                if (argument instanceof J.NewClass && hasDiamond((J.NewClass) argument) &&
                        argument.getType() instanceof JavaType.Parameterized &&
                        ((JavaType.Parameterized) argument.getType()).getTypeParameters().size() != declared) {
                    return true;
                }
            }
            return false;
        }

        private static boolean hasDiamond(J.NewClass newClass) {
            return newClass.getClazz() instanceof J.ParameterizedType && !hasTypeParams(newClass.getClazz());
        }

        private static boolean hasTypeParams(@Nullable TypeTree clazz) {
            if (clazz instanceof J.ParameterizedType) {
                List<Expression> typeParameters = ((J.ParameterizedType) clazz).getTypeParameters();
                if (typeParameters != null) {
                    for (Expression curType : typeParameters) {
                        if (curType.getType() != null) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        private static boolean allArgumentsEmpty(J.MethodInvocation invocation) {
            for (Expression argument : invocation.getArguments()) {
                if (!(argument instanceof J.Empty)) {
                    return false;
                }
            }
            return true;
        }
    }
}
