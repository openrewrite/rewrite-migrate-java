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
package org.openrewrite.java.migrate.lombok;

import java.time.Duration;
import java.util.Set;
import lombok.Getter;
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.MaybeUsesImport;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import static java.util.Collections.emptyList;
import static java.util.Collections.singleton;

public class LombokValToFinalVar extends Recipe {

    private static final String LOMBOK_VAL = "lombok.val";
    private static final String LOMBOK_VAR = "lombok.var";

    @Getter
    final String displayName = "Prefer `final var` over `lombok.val`";

    @Getter
    final String description = "Prefer the Java standard library's `final var` and `var` over third-party usage of Lombok's `lombok.val` and `lombok.var` in Java 10 or higher.";

    @Getter
    final Set<String> tags = singleton( "lombok" );

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes( 1 );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> check = Preconditions.or(
                new UsesType<>(LOMBOK_VAL, false),
                // The parser does not recognize `var` as coming from Lombok, which happens to align with what we want
                new MaybeUsesImport<>(LOMBOK_VAR));
        // `var` is a type only since Java 10
        return Preconditions.check(Preconditions.and(new UsesJavaVersion<>(10), check), new LombokValToFinalVarVisitor());
    }

    private static class LombokValToFinalVarVisitor extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.CompilationUnit visitCompilationUnit(J.CompilationUnit compilationUnit, ExecutionContext ctx) {
            for (J.Import imp : compilationUnit.getImports()) {
                if (!imp.isStatic() && LOMBOK_VAR.equals(imp.getTypeName()) &&
                        !"*".equals(imp.getQualid().getSimpleName())) {
                    maybeRemoveImport(LOMBOK_VAR);
                    break;
                }
            }
            return super.visitCompilationUnit(compilationUnit, ctx);
        }

        @Override
        public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations mv, ExecutionContext ctx) {
            J.VariableDeclarations varDecls = super.visitVariableDeclarations(mv, ctx);

            if (TypeUtils.isOfClassType(varDecls.getType(), LOMBOK_VAL) ||
                    (varDecls.getTypeExpression() instanceof J.Identifier && "val".equals(((J.Identifier) varDecls.getTypeExpression()).getSimpleName()))) {
                maybeRemoveImport(LOMBOK_VAL);

                // Manually transform to `var`, rather than using a JavaTemplate, so that the initializer
                // is carried over untouched; reprinting it can lose type information, such as the type
                // variable in a cast like `(T) o`.
                J.VariableDeclarations.NamedVariable nv = varDecls.getVariables().get(0);
                TypeTree typeExpression = varDecls.getTypeExpression();
                J.Identifier varType = new J.Identifier(Tree.randomId(),
                        typeExpression.getPrefix(),
                        typeExpression.getMarkers(),
                        typeExpression instanceof J.Identifier ? ((J.Identifier) typeExpression).getAnnotations() : emptyList(),
                        "var",
                        nv.getType(),
                        null);
                if (nv.getInitializer() == null) {
                    // `val` in this case has no sufficient type information, so it becomes a plain `var`,
                    // see https://github.com/openrewrite/rewrite/pull/5637
                    return varDecls.withTypeExpression(varType);
                }

                // Resources of a try-with-resources statement are implicitly final
                boolean implicitlyFinal = getCursor().getParentTreeCursor().getValue() instanceof J.Try.Resource;
                if (!implicitlyFinal && varDecls.getModifiers().stream().noneMatch(m -> m.getType() == J.Modifier.Type.Final)) {
                    varDecls = varDecls.withModifiers(ListUtils.concat(
                            new J.Modifier(Tree.randomId(), typeExpression.getPrefix(), Markers.EMPTY,
                                    null, J.Modifier.Type.Final, emptyList()),
                            varDecls.getModifiers()));
                    varType = varType.withPrefix(Space.SINGLE_SPACE);
                }
                varDecls = varDecls.withTypeExpression(varType);
            }
            return varDecls;
        }
    }
}
