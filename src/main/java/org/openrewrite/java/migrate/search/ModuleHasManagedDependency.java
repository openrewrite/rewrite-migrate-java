/*
 * Copyright 2026 the original author or authors.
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.marker.Markers;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.tree.GroupArtifact;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.Scope;

@EqualsAndHashCode(callSuper = false)
@Value
public class ModuleHasManagedDependency extends ScanningRecipe<Set<JavaProject>> {

    @Option(displayName = "Group",
            description = "The groupId of the managed dependency.",
            example = "org.springframework.boot")
    String groupId;

    @Option(displayName = "Artifact",
            description = "The artifactId of the managed dependency.",
            example = "spring-boot")
    String artifactId;

    @Option(displayName = "Or on the runtime classpath",
            description = "If `true`, also marks modules that resolve the dependency on their main runtime classpath, " +
                    "directly or transitively, whether or not anything manages its version. Test-only dependencies don't count. " +
                    "Defaults to `false`.",
            required = false)
    @Nullable
    Boolean orOnRuntimeClasspath;

    @Option(displayName = "Invert marking",
            description = "If `true`, marks files in modules whose dependency management does *not* cover the dependency. Defaults to `false`.",
            required = false)
    @Nullable
    Boolean invertMarking;

    String displayName = "Module has managed dependency";

    String description = "Marks all files in modules whose dependency management covers the given dependency, whether or not " +
            "the module depends on it. On Maven that is the effective dependency management, including what parent POMs " +
            "and imported BOMs supply. On Gradle it is a platform the main compile or runtime classpath imports, or the " +
            "Spring dependency management plugin. A module that manages `org.springframework.boot:spring-boot`, for example, " +
            "takes its versions from the Spring Boot platform, while one that only depends on a Spring Boot artifact does not. " +
            "With `orOnRuntimeClasspath`, a module that resolves the dependency on its main runtime classpath counts too, " +
            "such as an application that declares Spring Boot starters with explicit versions instead of importing the Boot BOM.";

    @Override
    public String getInstanceNameSuffix() {
        // Null when rendering the descriptor of an unconfigured recipe
        if (groupId == null || artifactId == null) {
            return "";
        }
        return String.format("`%s:%s`", groupId, artifactId);
    }

    @Override
    public Set<JavaProject> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<JavaProject> acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree == null) {
                    return null;
                }
                Optional<JavaProject> jp = tree.getMarkers().findFirst(JavaProject.class);
                if (jp.isPresent() && !acc.contains(jp.get()) && hasManagedDependency(tree.getMarkers(), ctx)) {
                    acc.add(jp.get());
                }
                return tree;
            }
        };
    }

    private boolean hasManagedDependency(Markers markers, ExecutionContext ctx) {
        Optional<MavenResolutionResult> mrr = markers.findFirst(MavenResolutionResult.class)
                .map(model -> MavenExecutionContextView.view(ctx).getResolutionResult(model));
        if (mrr.isPresent()) {
            return mrr.get().getPom().getManagedVersion(groupId, artifactId, null, null) != null ||
                   Boolean.TRUE.equals(orOnRuntimeClasspath) &&
                   !mrr.get().findDependencies(groupId, artifactId, Scope.Runtime).isEmpty();
        }
        Optional<GradleProject> maybeGp = markers.findFirst(GradleProject.class);
        if (!maybeGp.isPresent()) {
            return false;
        }
        GradleProject gp = maybeGp.get();
        if (Boolean.TRUE.equals(orOnRuntimeClasspath)) {
            GradleDependencyConfiguration runtimeClasspath = gp.getConfiguration("runtimeClasspath");
            if (runtimeClasspath != null && runtimeClasspath.findResolvedDependency(groupId, artifactId) != null) {
                return true;
            }
        }
        if (gp.getSpringDependencyManagementPlugin() != null) {
            Map<String, String> managed = gp.getSpringDependencyManagementPlugin().getManagedVersions();
            if (managed.containsKey(groupId + ":" + artifactId)) {
                return true;
            }
        }
        GroupArtifact ga = new GroupArtifact(groupId, artifactId);
        Set<String> visited = new HashSet<>();
        for (String classpath : new String[]{"compileClasspath", "runtimeClasspath"}) {
            GradleDependencyConfiguration configuration = gp.getConfiguration(classpath);
            if (configuration == null) {
                continue;
            }
            if (importsPlatformManaging(configuration, ga, gp, visited, ctx)) {
                return true;
            }
            for (GradleDependencyConfiguration extended : configuration.allExtendsFrom()) {
                if (importsPlatformManaging(extended, ga, gp, visited, ctx)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean importsPlatformManaging(GradleDependencyConfiguration configuration, GroupArtifact ga,
                                                   GradleProject gp, Set<String> visited, ExecutionContext ctx) {
        return visited.add(configuration.getName()) &&
               configuration.getPlatformManagedVersion(ga, gp.getMavenRepositories(), ctx) != null;
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<JavaProject> acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree == null) {
                    return null;
                }
                boolean shouldInvert = Boolean.TRUE.equals(invertMarking);
                String ga = groupId + ":" + artifactId;
                Optional<JavaProject> maybeJp = tree.getMarkers().findFirst(JavaProject.class);
                if (!maybeJp.isPresent()) {
                    return shouldInvert ? SearchResult.found(tree, "This file isn't part of a module, so nothing manages the version of `" + ga + "` for it.") : tree;
                }
                boolean managed = acc.contains(maybeJp.get());
                boolean orRuntime = Boolean.TRUE.equals(orOnRuntimeClasspath);
                if (shouldInvert && !managed) {
                    return SearchResult.found(tree, orRuntime ?
                            "This module neither manages the version of `" + ga + "` nor has it on its runtime classpath." :
                            "This module doesn't manage the version of `" + ga + "`.");
                }
                if (!shouldInvert && managed) {
                    return SearchResult.found(tree, orRuntime ?
                            "This module manages the version of `" + ga + "` or has it on its runtime classpath." :
                            "This module manages the version of `" + ga + "`.");
                }
                return tree;
            }
        };
    }
}
