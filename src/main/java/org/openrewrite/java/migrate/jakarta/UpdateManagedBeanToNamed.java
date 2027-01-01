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
package org.openrewrite.java.migrate.jakarta;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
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
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.trait.Annotated;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

@EqualsAndHashCode(callSuper = false)
@Value
public class UpdateManagedBeanToNamed extends Recipe {

    String displayName = "Update Faces `@ManagedBean` to use CDI `@Named`";

    String description = "Faces `@ManagedBean` was deprecated in JSF 2.3 (EE8) and removed in Jakarta Faces 4.0 (EE10). " +
                "Replace `@ManagedBean` with `@Named` for CDI-based bean management. " +
                "Beans without a scope also get `@RequestScoped` as that was their default scope.";

    Set<String> tags = new HashSet<>( Arrays.asList( "jakarta", "faces", "jsf" ) );

    private static final AnnotationMatcher MANAGED_BEAN_MATCHER = new AnnotationMatcher("*.faces.bean.ManagedBean");

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new Preconditions.Check(new UsesType<>("*.faces.bean.ManagedBean", false),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                        boolean addScope = service(AnnotationService.class).matches(getCursor(), MANAGED_BEAN_MATCHER) && !hasScope(classDecl);
                        J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                        if (!addScope) {
                            return cd;
                        }
                        // Without a scope, a managed bean is request scoped, whereas a CDI bean is `@Dependent`
                        maybeAddImport("jakarta.enterprise.context.RequestScoped");
                        return JavaTemplate.builder("@RequestScoped")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jakarta.enterprise.cdi-api-3.0.1"))
                                .imports("jakarta.enterprise.context.RequestScoped")
                                .build()
                                .apply(updateCursor(cd), cd.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)));
                    }

                    private boolean hasScope(J.ClassDeclaration classDecl) {
                        if (classDecl.getLeadingAnnotations().stream().anyMatch(a -> isScope(a.getSimpleName()))) {
                            return true;
                        }
                        // The scope annotations of Faces and CDI are inherited
                        JavaType.FullyQualified type = classDecl.getType() == null ? null : classDecl.getType().getSupertype();
                        while (type != null) {
                            if (type.getAnnotations().stream().anyMatch(a -> isScope(a.getClassName()))) {
                                return true;
                            }
                            type = type.getSupertype();
                        }
                        return false;
                    }

                    private boolean isScope(String simpleName) {
                        return simpleName.endsWith("Scoped") || "Dependent".equals(simpleName);
                    }

                    @Override
                    public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext ctx) {
                        Optional<Annotated> annotated = new Annotated.Matcher(MANAGED_BEAN_MATCHER).get(getCursor());
                        if (annotated.isPresent()) {
                            maybeRemoveImport("javax.faces.bean.ManagedBean");
                            maybeRemoveImport("jakarta.faces.bean.ManagedBean");
                            maybeAddImport("jakarta.inject.Named");
                            // Get the name from the @ManagedBean annotation
                            String beanName = annotated
                                    .flatMap(a -> a.getDefaultAttribute("name"))
                                    .map(name -> name.getValue(String.class))
                                    .orElse(null);
                            // Replace the @ManagedBean annotation with @Named
                            if (beanName != null) {
                                return JavaTemplate.builder("@Named(\"#{}\")")
                                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jakarta.inject-api-2.0.1"))
                                        .imports("jakarta.inject.Named")
                                        .build()
                                        .apply(getCursor(), annotation.getCoordinates().replace(), beanName);
                            }
                            return JavaTemplate.builder("@Named")
                                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jakarta.inject-api-2.0.1"))
                                    .imports("jakarta.inject.Named")
                                    .build()
                                    .apply(getCursor(), annotation.getCoordinates().replace());
                        }
                        return annotation;
                    }
                });
    }
}
