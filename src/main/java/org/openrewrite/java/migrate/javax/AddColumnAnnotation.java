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

import java.util.Comparator;
import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AddOrUpdateAnnotationAttribute;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaCoordinates;
import org.openrewrite.java.tree.TypeUtils;

@EqualsAndHashCode(callSuper = false)
@Value
public class AddColumnAnnotation extends Recipe {
    private static final String COLUMN = "javax.persistence.Column";
    private static final Comparator<J.Annotation> BY_NAME = Comparator.comparing(J.Annotation::getSimpleName);

    String displayName = "Set `@Column(name = \"element\")` on `@ElementCollection` attributes";

    String description = "When an attribute is annotated with `@ElementCollection`, a separate table is created for the attribute that includes the attribute " +
               "ID and value. In OpenJPA, the column for the annotated attribute is named `element`, whereas EclipseLink names the column based on " +
               "the name of the attribute. To remain compatible with tables that were created with OpenJPA, add a `@Column` annotation with the `name` " +
               "attribute set to `element`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {

        return Preconditions.check(
                new UsesType<>("javax.persistence.ElementCollection", true),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        J.VariableDeclarations v = super.visitVariableDeclarations(multiVariable, ctx);
                        return isElementCollection(v.getLeadingAnnotations()) ?
                                addColumn(v, v.getLeadingAnnotations(), v.getCoordinates().addAnnotation(BY_NAME), ctx) : v;
                    }

                    @Override
                    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                        J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                        return isElementCollection(m.getLeadingAnnotations()) ?
                                addColumn(m, m.getLeadingAnnotations(), m.getCoordinates().addAnnotation(BY_NAME), ctx) : m;
                    }

                    private boolean isElementCollection(List<J.Annotation> annotations) {
                        return has(annotations, "javax.persistence.ElementCollection") &&
                               !has(annotations, "javax.persistence.Transient") &&
                               getCursor().getPathAsStream(J.ClassDeclaration.class::isInstance)
                                       .map(c -> ((J.ClassDeclaration) c).getLeadingAnnotations())
                                       .anyMatch(onClass -> has(onClass, "javax.persistence.Entity") ||
                                                            has(onClass, "javax.persistence.MappedSuperclass") ||
                                                            has(onClass, "javax.persistence.Embeddable"));
                    }

                    private boolean has(List<J.Annotation> annotations, String type) {
                        return annotations.stream().anyMatch(annotation -> TypeUtils.isOfClassType(annotation.getType(), type));
                    }

                    private <T extends J> T addColumn(T attribute, List<J.Annotation> annotations, JavaCoordinates coordinates, ExecutionContext ctx) {
                        if (!has(annotations, COLUMN)) {
                            maybeAddImport(COLUMN);
                            return JavaTemplate.builder("@Column(name = \"element\")")
                                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "javax.persistence-api-2.2"))
                                    .imports(COLUMN)
                                    .build()
                                    .apply(updateCursor(attribute), coordinates);
                        }
                        //noinspection unchecked
                        return (T) new AddOrUpdateAnnotationAttribute(COLUMN, "name", "element", null, true, null)
                                .getVisitor().visitNonNull(attribute, ctx, getCursor().getParentTreeCursor());
                    }
                }
        );
    }
}
