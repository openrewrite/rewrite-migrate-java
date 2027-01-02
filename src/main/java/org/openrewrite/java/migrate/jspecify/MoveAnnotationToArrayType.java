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
package org.openrewrite.java.migrate.jspecify;

import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.TypeMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;

import static java.util.Collections.singletonList;

@EqualsAndHashCode(callSuper = false)
@Value
public class MoveAnnotationToArrayType extends Recipe {

    @Option(displayName = "Annotation type",
            description = "The type of annotation to move to the array type. " +
                          "Should target the pre-migration annotation type to avoid changing the semantics " +
                          "of pre-existing type-use annotations on object arrays.",
            example = "javax.annotation.*ull*")
    String annotationType;

    String displayName = "Move annotation to array type";

    String description = "When an annotation like `@Nullable` is applied to an array type in declaration position, " +
                         "this recipe moves it to the array brackets. " +
                         "For example, `@Nullable byte[]` becomes `byte @Nullable[]`. " +
                         "Best used before `ChangeType` in a migration pipeline, targeting the pre-migration annotation type.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(annotationType, null), new JavaIsoVisitor<ExecutionContext>() {
            final TypeMatcher typeMatcher = new TypeMatcher(annotationType);

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);

                if (md.getReturnTypeExpression() instanceof J.AnnotatedType) {
                    TypeTree moved = moveAfterModifier((J.AnnotatedType) md.getReturnTypeExpression());
                    return moved == md.getReturnTypeExpression() ? md :
                            autoFormat(md.withReturnTypeExpression(moved), moved, ctx, getCursor().getParentOrThrow());
                }
                if (!(md.getReturnTypeExpression() instanceof J.ArrayType)) {
                    return md;
                }

                J.@Nullable Annotation[] match = {null};
                List<J.Annotation> leading = ListUtils.map(md.getLeadingAnnotations(), a -> {
                    if (match[0] == null && matchesType(a)) {
                        match[0] = a;
                        return null;
                    }
                    return a;
                });
                if (leading == md.getLeadingAnnotations()) {
                    return md;
                }
                md = md.withLeadingAnnotations(leading);

                J.ArrayType arrayType = (J.ArrayType) md.getReturnTypeExpression();
                arrayType = arrayType.withAnnotations(
                        singletonList(match[0].withPrefix(Space.SINGLE_SPACE)));
                md = md.withReturnTypeExpression(arrayType);
                if (md.getLeadingAnnotations().isEmpty()) {
                    md = md.withReturnTypeExpression(arrayType.withPrefix(
                            arrayType.getPrefix().withWhitespace("")));
                }
                return autoFormat(md, arrayType, ctx, getCursor().getParentOrThrow());
            }

            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                J.VariableDeclarations mv = super.visitVariableDeclarations(multiVariable, ctx);

                if (mv.getTypeExpression() instanceof J.AnnotatedType) {
                    TypeTree moved = moveAfterModifier((J.AnnotatedType) mv.getTypeExpression());
                    return moved == mv.getTypeExpression() ? mv :
                            autoFormat(mv.withTypeExpression(moved), moved, ctx, getCursor().getParentOrThrow());
                }
                if (!(mv.getTypeExpression() instanceof J.ArrayType)) {
                    return mv;
                }

                J.@Nullable Annotation[] match = {null};
                List<J.Annotation> leading = ListUtils.map(mv.getLeadingAnnotations(), a -> {
                    if (match[0] == null && matchesType(a)) {
                        match[0] = a;
                        return null;
                    }
                    return a;
                });
                if (leading == mv.getLeadingAnnotations()) {
                    return mv;
                }
                mv = mv.withLeadingAnnotations(leading);

                J.ArrayType arrayType = (J.ArrayType) mv.getTypeExpression();
                arrayType = arrayType.withAnnotations(
                        singletonList(match[0].withPrefix(Space.SINGLE_SPACE)));
                if (mv.getLeadingAnnotations().isEmpty()) {
                    arrayType = arrayType.withPrefix(arrayType.getPrefix().withWhitespace(""));
                }
                mv = mv.withTypeExpression(arrayType);
                return autoFormat(mv, arrayType, ctx, getCursor().getParentOrThrow());
            }

            /**
             * An annotation that follows a modifier, as in {@code public @Nullable String[] bar()}, belongs to the type
             * in the LST, and not to the leading annotations.
             */
            private TypeTree moveAfterModifier(J.AnnotatedType annotated) {
                if (!(annotated.getTypeExpression() instanceof J.ArrayType)) {
                    return annotated;
                }
                J.@Nullable Annotation[] match = {null};
                List<J.Annotation> others = ListUtils.map(annotated.getAnnotations(), a -> {
                    if (match[0] == null && matchesType(a)) {
                        match[0] = a;
                        return null;
                    }
                    return a;
                });
                if (match[0] == null) {
                    return annotated;
                }
                J.ArrayType arrayType = ((J.ArrayType) annotated.getTypeExpression())
                        .withAnnotations(singletonList(match[0].withPrefix(Space.SINGLE_SPACE)));
                return others.isEmpty() ? arrayType.withPrefix(annotated.getPrefix()) :
                        annotated.withAnnotations(ListUtils.mapFirst(others, a -> a.withPrefix(annotated.getAnnotations().get(0).getPrefix())))
                                .withTypeExpression(arrayType);
            }

            private boolean matchesType(J.Annotation ann) {
                JavaType.FullyQualified fq = TypeUtils.asFullyQualified(ann.getType());
                return fq != null && typeMatcher.matches(fq);
            }
        });
    }
}
