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
package org.openrewrite.java.migrate.lang.var;

import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.*;

@Value
@EqualsAndHashCode(callSuper = false)
public class UseVarForConstructors extends Recipe {

    String displayName = "Use `var` for constructor call assignments";

    String description = "Replace explicit type declarations with `var` when the variable is initialized with a " +
            "constructor call of exactly the same type. Does not transform when declared type " +
            "differs from constructor type (e.g., interface vs implementation).";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesJavaVersion<>(10), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations varDecl, ExecutionContext ctx) {
                J.VariableDeclarations vd = super.visitVariableDeclarations(varDecl, ctx);

                if (!DeclarationCheck.isVarApplicable(getCursor(), vd)) {
                    return vd;
                }

                Expression originalInitializer = vd.getVariables().get(0).getInitializer();
                if (originalInitializer == null) {
                    return vd;
                }
                Expression initializer = originalInitializer.unwrap();

                // Only transform constructor calls
                if (!(initializer instanceof J.NewClass)) {
                    return vd;
                }

                // Declared type must exactly match constructor type, as to not have additional methods become available
                if (!TypeUtils.isOfType(vd.getType(), initializer.getType())) {
                    return vd;
                }

                if (writesTypeArguments(vd, (J.NewClass) initializer) &&
                        DeclarationCheck.typeArgumentsMaySelectAnotherConstructor((J.NewClass) initializer)) {
                    return vd;
                }

                if (vd.getType() instanceof JavaType.FullyQualified) {
                    maybeRemoveImport((JavaType.FullyQualified) vd.getType());
                }

                if (initializer != originalInitializer) {
                    Expression unwrapped = initializer.withPrefix(originalInitializer.getPrefix());
                    vd = vd.withVariables(ListUtils.mapFirst(vd.getVariables(), nv -> nv.withInitializer(unwrapped)));
                }

                J.VariableDeclarations finalVd = vd;
                return DeclarationCheck.transformToVar(vd, (J.NewClass nc) -> maybeTransferTypeArguments(finalVd, nc));
            }

            private boolean writesTypeArguments(J.VariableDeclarations vd, J.NewClass initializer) {
                return maybeTransferTypeArguments(vd, initializer) != initializer;
            }

            private J.NewClass maybeTransferTypeArguments(J.VariableDeclarations vd, J.NewClass initializer) {
                TypeTree typeExpression = vd.getTypeExpression();
                if (!(typeExpression instanceof J.ParameterizedType)) {
                    return initializer;
                }
                J.ParameterizedType paramType = (J.ParameterizedType) typeExpression;

                List<Expression> declaredTypeParams = paramType.getTypeParameters();
                if (declaredTypeParams == null || declaredTypeParams.isEmpty()) {
                    return initializer;
                }

                TypeTree constructorClazz = initializer.getClazz();
                if (!(constructorClazz instanceof J.ParameterizedType)) {
                    return initializer;
                }
                J.ParameterizedType constructorParamType = (J.ParameterizedType) constructorClazz;

                List<Expression> constructorTypeParams = constructorParamType.getTypeParameters();
                boolean nullEmptyOrDiamondOperator = constructorTypeParams == null ||
                        constructorTypeParams.isEmpty() ||
                        constructorTypeParams.stream().allMatch(J.Empty.class::isInstance);
                if (nullEmptyOrDiamondOperator) {
                    return initializer.withClazz(constructorParamType.withTypeParameters(declaredTypeParams));
                }

                return initializer;
            }
        });
    }
}
