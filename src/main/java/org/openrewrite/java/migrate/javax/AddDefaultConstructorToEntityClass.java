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

import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.openrewrite.*;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.tree.J;

@EqualsAndHashCode(callSuper = false)
public class AddDefaultConstructorToEntityClass extends Recipe {
    @Getter
    final String displayName = "Add a default constructor to `@Entity` and `@MappedSuperclass` classes";

    @Getter
    final String description = "When a Java Persistence API (JPA) entity class has a constructor with arguments, the class must also " +
            "have a default, no-argument constructor. The OpenJPA implementation automatically generates the " +
            "no-argument constructor, but the EclipseLink implementation does not.";

    private static final AnnotationMatcher ENTITY = new AnnotationMatcher("@javax.persistence.Entity");
    private static final AnnotationMatcher MAPPED_SUPERCLASS = new AnnotationMatcher("@javax.persistence.MappedSuperclass");

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.or(
                        new UsesType<>("javax.persistence.Entity", true),
                        new UsesType<>("javax.persistence.MappedSuperclass", true)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                        // Exit if class not annotated with either @Entity or @MappedSuperclass
                        AnnotationService annotations = service(AnnotationService.class);
                        if (!annotations.matches(getCursor(), ENTITY) && !annotations.matches(getCursor(), MAPPED_SUPERCLASS)) {
                            return super.visitClassDeclaration(classDecl, ctx);
                        }

                        // Exit if class already has default no-arg constructor
                        if (classDecl.getBody().getStatements().stream()
                                .filter(statement -> statement instanceof J.MethodDeclaration)
                                .map(J.MethodDeclaration.class::cast)
                                .filter(J.MethodDeclaration::isConstructor)
                                .anyMatch(constructor -> constructor.getParameters().get(0) instanceof J.Empty)) {
                            return super.visitClassDeclaration(classDecl, ctx);
                        }

                        // Add default constructor with empty body
                        J.ClassDeclaration c = super.visitClassDeclaration(classDecl, ctx);
                        return c.withBody(JavaTemplate.builder("public #{}(){}")
                                .contextSensitive()
                                .build()
                                .apply(new Cursor(updateCursor(c), c.getBody()),
                                        c.getBody().getCoordinates().firstStatement(),
                                        c.getSimpleName()
                                )
                        );
                    }
                }
        );
    }
}
