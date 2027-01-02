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

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import static java.util.Collections.singleton;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseLombokGetter extends LombokAnnotationRecipe {

    String displayName = "Convert getter methods to annotations";

    String description = "Convert trivial getter methods to `@Getter` annotations on their respective fields.";

    Set<String> tags = singleton( "lombok" );

    @Override
    protected boolean isSupported(Settings settings) {
        return settings.hasDefaultAccessors() && !settings.isForbidden("getter", "onX") && !settings.copiesUsedAnnotation();
    }

    @Override
    protected Set<String> getWrittenTypeNames() {
        return new HashSet<>(Arrays.asList("AccessLevel", "Getter"));
    }

    @Override
    protected TreeVisitor<?, ExecutionContext> getAnnotatingVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.@Nullable MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                if (LombokUtils.isGetter(getCursor()) && LombokUtils.canLombokGenerate(getCursor())) {
                    Expression returnExpression = ((J.Return) method.getBody().getStatements().get(0)).getExpression();
					List<J.Annotation> onMethodAnnotations = service(AnnotationService.class).getAllAnnotations(getCursor());
					if (returnExpression instanceof J.Identifier &&
                            ((J.Identifier) returnExpression).getFieldType() != null) {
                        doAfterVisit(new FieldAnnotator(
                                Getter.class,
                                ((J.Identifier) returnExpression).getFieldType(),
                                LombokUtils.getAccessLevel(method),
								onMethodAnnotations));
                        return null;
                    }
                    if (returnExpression instanceof J.FieldAccess &&
                            ((J.FieldAccess) returnExpression).getName().getFieldType() != null) {
                        doAfterVisit(new FieldAnnotator(
                                Getter.class,
                                ((J.FieldAccess) returnExpression).getName().getFieldType(),
                                LombokUtils.getAccessLevel(method),
								onMethodAnnotations));
                        return null;
                    }
                }
                return method;
            }
        };
    }
}
