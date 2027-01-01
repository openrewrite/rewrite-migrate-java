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
import java.util.Collection;
import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.*;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.tree.Dependency;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.ResolvedDependency;
import org.openrewrite.maven.tree.ResolvedPom;
import org.openrewrite.maven.tree.Scope;

@Value
@EqualsAndHashCode(callSuper = false)
public class DoesNotHaveProvidedApiDependency extends Recipe {
    String displayName = "Build does not declare a provided API dependency";

    String description = "Find build files without an explicitly provided or compile-only API, " +
            "so adding a compile dependency does not promote a container-provided API to runtime scope.";

    @Option(displayName = "API coordinates",
            description = "Legacy and Jakarta groupId:artifactId coordinates whose provided scope must be preserved.",
            example = "javax.enterprise:cdi-api, jakarta.enterprise:jakarta.enterprise.cdi-api")
    List<String> coordinates;

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public Tree preVisit(Tree tree, ExecutionContext ctx) {
                stopAfterPreVisit();
                MavenResolutionResult maven = tree.getMarkers().findFirst(MavenResolutionResult.class).map(currentMrr -> MavenExecutionContextView.view(ctx).getResolutionResult(currentMrr)).orElse(null);
                if (maven != null && maven.getDependencies().values().stream().flatMap(Collection::stream)
                        .anyMatch(d -> d.getDepth() == 0 &&
                                isProvided(maven.getPom(), d) &&
                                coordinates.contains(d.getGroupId() + ":" + d.getArtifactId()))) {
                    return tree;
                }
                GradleProject gradle = tree.getMarkers().findFirst(GradleProject.class).orElse(null);
                if (gradle != null) {
                    // The war plugin's `providedCompile` is not part of `compileOnly`
                    for (String name : Arrays.asList("compileOnly", "providedCompile")) {
                        GradleDependencyConfiguration configuration = gradle.getConfiguration(name);
                        if (configuration != null) {
                            for (String coordinate : coordinates) {
                                String[] ga = coordinate.split(":", 2);
                                if (ga.length == 2 && configuration.findRequestedDependency(ga[0], ga[1]) != null) {
                                    return tree;
                                }
                            }
                        }
                    }
                }
                return SearchResult.found(tree);
            }

            private boolean isProvided(ResolvedPom pom, ResolvedDependency dependency) {
                Dependency requested = dependency.getRequested();
                String scope = pom.getValue(requested.getScope());
                if (scope == null) {
                    return pom.getManagedScope(dependency.getGroupId(), dependency.getArtifactId(),
                            requested.getType(), requested.getClassifier()) == Scope.Provided;
                }
                return "provided".equals(scope);
            }
        };
    }

}
