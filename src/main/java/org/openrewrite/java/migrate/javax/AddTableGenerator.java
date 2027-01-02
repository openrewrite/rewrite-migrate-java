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
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

@EqualsAndHashCode(callSuper = false)
@Value
public class AddTableGenerator extends Recipe {
    private static final AnnotationMatcher GENERATED_VALUE = new AnnotationMatcher("@javax.persistence.GeneratedValue");
    private static final AnnotationMatcher GENERATED_VALUE_AUTO = new AnnotationMatcher("@javax.persistence.GeneratedValue(strategy=javax.persistence.GenerationType.AUTO)");

    String displayName = "Add a `@TableGenerator` to automatically generated `@GeneratedValue` attributes";

    String description = "Adds missing `@TableGenerator` annotation and updates the `@GeneratedValue` annotation values when it uses automatically generated values.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new UsesType<>("javax.persistence.GeneratedValue", false),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        if (multiVariable.getLeadingAnnotations().stream().noneMatch(this::isAutomatic)) {
                            return super.visitVariableDeclarations(multiVariable, ctx);
                        }

                        J.VariableDeclarations updatedVariable = tableGenerator(ctx)
                                .apply(getCursor(), multiVariable.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)));
                        return super.visitVariableDeclarations(updatedVariable, ctx);
                    }

                    @Override
                    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                        if (method.getLeadingAnnotations().stream().noneMatch(this::isAutomatic)) {
                            return super.visitMethodDeclaration(method, ctx);
                        }

                        J.MethodDeclaration updatedMethod = tableGenerator(ctx)
                                .apply(getCursor(), method.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)));
                        return super.visitMethodDeclaration(updatedMethod, ctx);
                    }

                    private JavaTemplate tableGenerator(ExecutionContext ctx) {
                        return JavaTemplate.builder(
                                        "@javax.persistence.TableGenerator(name = \"OPENJPA_SEQUENCE_TABLE\", table = \"OPENJPA_SEQUENCE_TABLE\", pkColumnName = \"ID\", valueColumnName = \"SEQUENCE_VALUE\", pkColumnValue = \"0\")")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "javax.persistence-api-2.2"))
                                .build();
                    }

                    private boolean isAutomatic(J.Annotation annotation) {
                        // `GENERATED_VALUE` matches whatever the arguments are
                        List<Expression> args = annotation.getArguments();
                        return GENERATED_VALUE.matches(annotation) && (args == null || args.isEmpty()) ||
                                GENERATED_VALUE_AUTO.matches(annotation);
                    }

                    @Override
                    public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext ctx) {
                        if (!isAutomatic(annotation)) {
                            return annotation;
                        }
                        maybeAddImport("javax.persistence.GenerationType");
                        return JavaTemplate.builder("strategy = GenerationType.TABLE, generator = \"OPENJPA_SEQUENCE_TABLE\"")
                                .contextSensitive()
                                .imports("javax.persistence.GenerationType")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "javax.persistence-api-2.2"))
                                .build()
                                .apply(getCursor(), annotation.getCoordinates().replaceArguments());
                    }
                }
        );
    }
}
