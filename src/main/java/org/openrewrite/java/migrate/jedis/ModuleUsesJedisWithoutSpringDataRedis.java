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
package org.openrewrite.java.migrate.jedis;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.Validated;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.marker.Markers;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.tree.GroupArtifact;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.ResolvedDependency;
import org.openrewrite.maven.tree.ResolvedManagedDependency;
import org.openrewrite.semver.Semver;
import org.openrewrite.semver.VersionComparator;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static java.util.Collections.emptySet;

@EqualsAndHashCode(callSuper = false)
@Value
public class ModuleUsesJedisWithoutSpringDataRedis extends ScanningRecipe<ModuleUsesJedisWithoutSpringDataRedis.Accumulator> {

    private static final String SPRING_DATA_GROUP = "org.springframework.data";
    private static final String SPRING_DATA_REDIS_ARTIFACT = "spring-data-redis";

    @Option(displayName = "Jedis version",
            description = "The versions of `redis.clients:jedis` a module resolves for its files to be marked. " +
                    "Node-style [version selectors](https://docs.openrewrite.org/reference/dependency-version-selectors) may be used.",
            example = "[3,4)")
    String version;

    String displayName = "Module uses Jedis, in a repository without Spring Data Redis";

    String description = "Marks the files of each module that depends on `redis.clients:jedis` in the given versions, " +
            "itself or through other modules of the same build, together with the build files of the repository, such as " +
            "a parent pom whose `dependencyManagement` declares the Jedis version, `gradle.properties` or a version " +
            "catalog. A module that gets Jedis only from a library, which keeps its Jedis version, is not marked, nor is " +
            "a Maven module whose Jedis version a BOM from outside the build manages, such as Spring Boot's " +
            "`spring-boot-dependencies`, as raising Jedis there means upgrading that BOM. Marks " +
            "nothing in a repository where any module resolves `org.springframework.data:spring-data-redis`, as its " +
            "Jedis version follows Spring Boot's. Intended as a precondition for the Jedis migrations.";

    @Override
    public Validated<Object> validate() {
        return super.validate().and(Semver.validate(version, null));
    }

    public static class Accumulator {
        final Set<GroupArtifact> projects = new HashSet<>();
        final Map<JavaProject, Set<List<GroupArtifact>>> candidates = new HashMap<>();
        final Map<JavaProject, Set<Path>> parentPoms = new HashMap<>();
        final Map<JavaProject, Set<GroupArtifact>> managingBoms = new HashMap<>();
        boolean springDataRedis;

        @Nullable
        Set<JavaProject> modules;
        final Set<Path> upgradedParentPoms = new HashSet<>();

        Set<JavaProject> modules() {
            if (modules == null) {
                modules = new HashSet<>();
                for (Map.Entry<JavaProject, Set<List<GroupArtifact>>> candidate : candidates.entrySet()) {
                    if (JedisDependency.upgradable(candidate.getValue(), projects) &&
                        projects.containsAll(managingBoms.getOrDefault(candidate.getKey(), emptySet()))) {
                        modules.add(candidate.getKey());
                        upgradedParentPoms.addAll(parentPoms.getOrDefault(candidate.getKey(), emptySet()));
                    }
                }
            }
            return modules;
        }
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        VersionComparator versionComparator = Semver.validate(version, null).getValue();
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof SourceFile)) {
                    return tree;
                }
                Markers markers = tree.getMarkers();
                GroupArtifact project = JedisDependency.project(markers);
                if (project != null) {
                    acc.projects.add(project);
                }
                if (resolves(markers, SPRING_DATA_GROUP, SPRING_DATA_REDIS_ARTIFACT, null)) {
                    acc.springDataRedis = true;
                }
                Optional<JavaProject> javaProject = markers.findFirst(JavaProject.class);
                if (javaProject.isPresent() && resolves(markers, JedisDependency.GROUP, JedisDependency.ARTIFACT, versionComparator)) {
                    acc.candidates.computeIfAbsent(javaProject.get(), k -> new HashSet<>())
                            .addAll(JedisDependency.pathsToJedis(markers, versionComparator));
                    markers.findFirst(MavenResolutionResult.class).ifPresent(mrr -> {
                        for (ResolvedDependency jedis : mrr.findDependencies(JedisDependency.GROUP, JedisDependency.ARTIFACT, null)) {
                            ResolvedManagedDependency managed = mrr.getPom().getManagedDependency(
                                    jedis.getGroupId(), jedis.getArtifactId(), jedis.getType(), jedis.getClassifier());
                            if (managed != null && managed.getBomGav() != null) {
                                acc.managingBoms.computeIfAbsent(javaProject.get(), k -> new HashSet<>()).add(
                                        new GroupArtifact(managed.getBomGav().getGroupId(), managed.getBomGav().getArtifactId()));
                            }
                        }
                        for (MavenResolutionResult p = mrr; p.parentPomIsProjectPom() && p.getParent() != null; p = p.getParent()) {
                            Path parentPath = p.getParent().getPom().getRequested().getSourcePath();
                            if (parentPath == null) {
                                break;
                            }
                            acc.parentPoms.computeIfAbsent(javaProject.get(), k -> new HashSet<>()).add(parentPath);
                        }
                    });
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        Set<JavaProject> modules = acc.modules();
        if (acc.springDataRedis || modules.isEmpty()) {
            return TreeVisitor.noop();
        }
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof SourceFile)) {
                    return tree;
                }
                Markers markers = tree.getMarkers();
                Optional<JavaProject> jp = markers.findFirst(JavaProject.class);
                if (jp.isPresent() && modules.contains(jp.get())) {
                    return SearchResult.found(tree, "Module uses Jedis " + version);
                }
                if (acc.upgradedParentPoms.contains(((SourceFile) tree).getSourcePath())) {
                    return SearchResult.found(tree, "Build file of a repository using Jedis " + version);
                }
                // The build files of a module that resolves Jedis but is left alone keep its version too
                if (!markers.findFirst(JavaSourceSet.class).isPresent() &&
                    !(jp.isPresent() && acc.candidates.containsKey(jp.get()))) {
                    return SearchResult.found(tree, "Build file of a repository using Jedis " + version);
                }
                return tree;
            }
        };
    }

    private static boolean resolves(Markers markers, String groupId, String artifactId, @Nullable VersionComparator versionComparator) {
        Optional<MavenResolutionResult> mrr = markers.findFirst(MavenResolutionResult.class);
        if (mrr.isPresent()) {
            for (ResolvedDependency dependency : mrr.get().findDependencies(groupId, artifactId, null)) {
                if (inRange(versionComparator, dependency.getVersion())) {
                    return true;
                }
            }
            return false;
        }
        Optional<GradleProject> gp = markers.findFirst(GradleProject.class);
        if (gp.isPresent()) {
            for (GradleDependencyConfiguration configuration : gp.get().getConfigurations()) {
                ResolvedDependency resolved = configuration.findResolvedDependency(groupId, artifactId);
                if (resolved != null && inRange(versionComparator, resolved.getVersion())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean inRange(@Nullable VersionComparator versionComparator, @Nullable String version) {
        return versionComparator == null || version != null && versionComparator.isValid(null, version);
    }
}
