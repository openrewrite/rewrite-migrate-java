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
package org.openrewrite.java.migrate.javax;

import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.ChangeType;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RemoveAnnotationAttribute;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

@EqualsAndHashCode(callSuper = false)
public class UseJoinColumnForMapping extends Recipe {
    private static final String JOIN_COLUMN = "javax.persistence.JoinColumn";
    private static final String COLUMN = "javax.persistence.Column";

    @Getter
    final String displayName = "Replace `@Column` with `@JoinColumn` on relationship mappings";

    @Getter
    final String description = "In OpenJPA, when a relationship attribute has either a `@OneToOne` or a `@ManyToOne` annotation with a " +
            "`@Column` annotation, the `@Column` annotation is treated as a `@JoinColumn` annotation. EclipseLink " +
            "throws an exception that indicates that the entity class must use `@JoinColumn` instead of `@Column` " +
            "to map a relationship attribute.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(
                        new UsesType<>("javax.persistence.Entity", true),
                        new UsesType<>(COLUMN, true),
                        Preconditions.or(
                                new UsesType<>("javax.persistence.OneToOne", true),
                                new UsesType<>("javax.persistence.ManyToOne", true)
                        )
                ),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        return isMappedByColumn(multiVariable.getLeadingAnnotations()) ? useJoinColumn(multiVariable, ctx) : multiVariable;
                    }

                    @Override
                    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                        J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                        if (!isMappedByColumn(m.getLeadingAnnotations())) {
                            return m;
                        }
                        // Without the body, so that only the annotations of the getter change
                        return useJoinColumn(m.withBody(null), ctx).withBody(m.getBody());
                    }

                    private boolean isMappedByColumn(List<J.Annotation> annotations) {
                        return has(annotations, COLUMN) &&
                               (has(annotations, "javax.persistence.OneToOne") || has(annotations, "javax.persistence.ManyToOne"));
                    }

                    private boolean has(List<J.Annotation> annotations, String type) {
                        return annotations.stream().anyMatch(annotation -> TypeUtils.isOfClassType(annotation.getType(), type));
                    }

                    private <T extends J> T useJoinColumn(T attribute, ExecutionContext ctx) {
                        // The javax.persistence.Column attributes length, precision, and scale are not kept.
                        maybeRemoveImport(COLUMN);
                        maybeAddImport(JOIN_COLUMN);
                        J joinColumn = (J) new ChangeType(COLUMN, JOIN_COLUMN, false).getVisitor().visitNonNull(attribute, ctx, getCursor().getParentOrThrow());
                        for (String dropped : new String[]{"length", "precision", "scale"}) {
                            joinColumn = (J) new RemoveAnnotationAttribute(JOIN_COLUMN, dropped).getVisitor().visitNonNull(joinColumn, ctx, getCursor().getParentOrThrow());
                        }
                        //noinspection unchecked
                        return (T) joinColumn;
                    }
                }
        );
    }
}
