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
package org.openrewrite.java.migrate.search;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.marker.SearchResult;

import static org.openrewrite.internal.StringUtils.uncapitalize;

@EqualsAndHashCode(callSuper = false)
@Value
public class FindDtoOverfetching extends Recipe {
    @Option(displayName = "DTO type",
            description = "The fully qualified name of the DTO.",
            example = "com.example.dto.*")
    String dtoType;

    String displayName = "Find methods that only use one DTO data element";

    String description = "Find methods that have 'opportunities' for improvement.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        MethodMatcher dtoFields = new MethodMatcher(dtoType + " get*()");
        return Preconditions.check(new UsesMethod<>(dtoFields), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                for (Statement parameter : method.getParameters()) {
                    if (parameter instanceof J.VariableDeclarations) {
                        for (J.VariableDeclarations.NamedVariable variable : ((J.VariableDeclarations) parameter).getVariables()) {
                            String value = onlyValueRead(variable.getSimpleName(), method);
                            if (value != null) {
                                return SearchResult.found(m, "The only value this method reads from the DTO is `" + value + "`. " +
                                        "Pass just that value if nothing else here needs the DTO.");
                            }
                        }
                    }
                }
                return m;
            }

            /**
             * @return The one value that the method reads from the parameter, or null if it reads none or several,
             * or uses the parameter in any other way, such as by passing it on.
             */
            private @Nullable String onlyValueRead(String parameter, J.MethodDeclaration method) {
                Set<String> values = new HashSet<>();
                AtomicBoolean otherwiseUsed = new AtomicBoolean();
                new JavaIsoVisitor<Set<String>>() {
                    @Override
                    public J.Identifier visitIdentifier(J.Identifier identifier, Set<String> found) {
                        JavaType.Variable variable = identifier.getFieldType();
                        if (!identifier.getSimpleName().equals(parameter) ||
                            variable == null || variable.getOwner() instanceof JavaType.FullyQualified) {
                            return identifier;
                        }
                        J parent = getCursor().getParentTreeCursor().getValue();
                        if (parent instanceof J.MethodInvocation &&
                            ((J.MethodInvocation) parent).getSelect() == identifier && dtoFields.matches((J.MethodInvocation) parent)) {
                            found.add(uncapitalize(((J.MethodInvocation) parent).getSimpleName().replaceAll("^get", "")));
                        } else {
                            otherwiseUsed.set(true);
                        }
                        return identifier;
                    }
                }.visit(method.getBody(), values);
                return values.size() == 1 && !otherwiseUsed.get() ? values.iterator().next() : null;
            }
        });
    }
}
