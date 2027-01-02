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

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.FindAnnotations;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.marker.SearchResult;

@EqualsAndHashCode(callSuper = false)
@Value
public class AddTransientAnnotationToEntity extends ScanningRecipe<AddTransientAnnotationToEntity.EntityAccumulator> {

    String displayName = "Add `@Transient` to unannotated entity attributes";

    String description = "In OpenJPA, attributes that are themselves entity classes are not persisted by default. EclipseLink has " +
               "a different default behavior and tries to persist these attributes to the database. To keep the OpenJPA " +
               "behavior of ignoring unannotated entity attributes, add the `javax.persistence.Transient` annotation to " +
               "these attributes in EclipseLink.";

    private static final List<AnnotationMatcher> PERSISTENT_CLASS = Arrays.asList(
            new AnnotationMatcher("@javax.persistence.Entity"),
            new AnnotationMatcher("@javax.persistence.MappedSuperclass"),
            new AnnotationMatcher("@javax.persistence.Embeddable"));

    static class EntityAccumulator {
        private final Set<JavaType> entityClasses = new HashSet<>();

        public void addEntity(JavaType type) {
            entityClasses.add(type);
        }
        public boolean isEntity(JavaType type) {
            return entityClasses.contains(type);
        }
        public boolean isUsedIn(JavaSourceFile sourceFile) {
            return sourceFile.getTypesInUse().getTypesInUse().stream().anyMatch(entityClasses::contains);
        }
    }

    @Override
    public EntityAccumulator getInitialValue(ExecutionContext ctx) {
        return new EntityAccumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(EntityAccumulator acc) {
        return Preconditions.check(
                new UsesType<>("javax.persistence.Entity", true),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                        if (FindAnnotations.find(classDecl, "javax.persistence.Entity").isEmpty()) {
                            return classDecl;
                        }
                        // Collect @Entity classes
                        JavaType type = classDecl.getType();
                        if (type != null) {
                            acc.addEntity(type);
                        }
                        return classDecl;
                    }
                }
        );
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(EntityAccumulator acc) {
        TreeVisitor<?, ExecutionContext> usesEntity = new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J preVisit(J tree, ExecutionContext ctx) {
                stopAfterPreVisit();
                return tree instanceof JavaSourceFile && acc.isUsedIn((JavaSourceFile) tree) ? SearchResult.found(tree) : tree;
            }
        };
        return Preconditions.check(usesEntity, new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                // Exit if not an attribute of a persistent class
                if (!isPersistentAttribute()) {
                    return super.visitVariableDeclarations(multiVariable, ctx);
                }
                // Exit if attribute is not an Entity class
                if (!acc.isEntity(multiVariable.getType())) {
                    return multiVariable;
                }
                // Exit if attribute is already JPA annotated
                if (multiVariable.getLeadingAnnotations().stream()
                        .anyMatch(anno -> anno.getType().toString().contains("javax.persistence"))) {
                    return multiVariable;
                }
                // Add @Transient annotation
                maybeAddImport("javax.persistence.Transient");
                return JavaTemplate.builder("@Transient")
                        .contextSensitive()
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "javax.persistence-api-2.2"))
                        .imports("javax.persistence.Transient")
                        .build()
                        .apply(getCursor(), multiVariable.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)));
            }

            private boolean isPersistentAttribute() {
                Cursor parent = getCursor().getParentTreeCursor();
                if (!(parent.getValue() instanceof J.Block) || !(parent.getParentTreeCursor().getValue() instanceof J.ClassDeclaration)) {
                    return false;
                }
                AnnotationService annotations = service(AnnotationService.class);
                return PERSISTENT_CLASS.stream().anyMatch(matcher -> annotations.matches(parent.getParentTreeCursor(), matcher));
            }
        });
    }
}
