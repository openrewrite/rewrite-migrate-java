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
package org.openrewrite.java.migrate.lombok;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.marker.CompactConstructor;
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import static java.util.Collections.nCopies;
import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.joining;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseNoArgsConstructor extends LombokAnnotationRecipe {

    String displayName = "Use `@NoArgsConstructor` where applicable";

    String description = "Prefer the Lombok `@NoArgsConstructor` annotation over explicitly written out constructors.";

    @Override
    protected boolean isSupported(Settings settings) {
        return !settings.isForbidden("anyConstructor", "noArgsConstructor", "onX");
    }

    @Override
    protected Set<String> getWrittenTypeNames() {
        return new HashSet<>(Arrays.asList("AccessLevel", "NoArgsConstructor"));
    }

    @Override
    protected TreeVisitor<?, ExecutionContext> getAnnotatingVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.@Nullable MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
				if (method.isConstructor() &&
						!method.getMarkers().findFirst(CompactConstructor.class).isPresent() &&
						method.getParameters().get(0) instanceof J.Empty &&
                        method.getBody() != null && method.getBody().getStatements().isEmpty() &&
                        method.getBody().getEnd().getComments().isEmpty() &&
                        (method.getThrows() == null || method.getThrows().isEmpty())) {
                    J.ClassDeclaration enclosing = getCursor().firstEnclosing(J.ClassDeclaration.class);
                    AccessLevel accessLevel = LombokUtils.getAccessLevel(method);
                    List<J.Annotation> constructorAnnotations = service(AnnotationService.class).getAllAnnotations(getCursor());
                    doAfterVisit(new JavaIsoVisitor<ExecutionContext>() {
                        @Override
                        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                            if (TypeUtils.isOfType(classDecl.getType(), enclosing.getType())) {
                                // `@Deprecated` holds the place of each annotation, as the template can't resolve their types
                                String arguments = Stream.of(
                                        accessLevel == AccessLevel.PUBLIC ? "" : "access = AccessLevel." + accessLevel.name(),
                                        constructorAnnotations.isEmpty() ? "" : "onConstructor_ = {" +
                                                String.join(", ", nCopies(constructorAnnotations.size(), "@Deprecated")) + "}")
                                        .filter(argument -> !argument.isEmpty())
                                        .collect(joining(", "));
                                String template = "@NoArgsConstructor" + (arguments.isEmpty() ? "" : "(" + arguments + ")");
                                maybeAddImport("lombok.AccessLevel");
                                maybeAddImport("lombok.NoArgsConstructor");
                                J.ClassDeclaration annotated = JavaTemplate.builder(template)
                                        .imports("lombok.*")
                                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "lombok"))
                                        .build()
                                        .apply(getCursor(), classDecl.getCoordinates().addAnnotation(comparing(J.Annotation::getSimpleName)));
                                return annotated.withLeadingAnnotations(ListUtils.map(annotated.getLeadingAnnotations(), annotation ->
                                        "NoArgsConstructor".equals(annotation.getSimpleName()) ? withAnnotations(annotation, constructorAnnotations) : annotation));
                            }
                            return super.visitClassDeclaration(classDecl, ctx);
                        }
                    });
                    return null;
                }
                return super.visitMethodDeclaration(method, ctx);
            }

            private J.Annotation withAnnotations(J.Annotation noArgsConstructor, List<J.Annotation> constructorAnnotations) {
                return noArgsConstructor.withArguments(ListUtils.map(noArgsConstructor.getArguments(), argument -> {
                    if (argument instanceof J.Assignment && ((J.Assignment) argument).getAssignment() instanceof J.NewArray) {
                        J.NewArray onConstructor = (J.NewArray) ((J.Assignment) argument).getAssignment();
                        return ((J.Assignment) argument).withAssignment(onConstructor.withInitializer(ListUtils.map(onConstructor.getInitializer(),
                                (i, placeholder) -> constructorAnnotations.get(i).<J.Annotation>withPrefix(placeholder.getPrefix()))));
                    }
                    return argument;
                }));
            }
        };
    }
}
