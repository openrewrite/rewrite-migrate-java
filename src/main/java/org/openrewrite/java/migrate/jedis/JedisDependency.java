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

import org.jspecify.annotations.Nullable;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.marker.Markers;
import org.openrewrite.maven.tree.GroupArtifact;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.ResolvedDependency;
import org.openrewrite.semver.VersionComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the Jedis a module compiles against where the migration can upgrade it: a dependency the module declares, or
 * one it reaches only through other modules of the same build that declare it. A Jedis that comes from a library,
 * such as a Redis module client built on Jedis 3, keeps its version, so the code using it is left alone.
 */
final class JedisDependency {

    static final String GROUP = "redis.clients";
    static final String ARTIFACT = "jedis";

    private static final int MAX_DEPTH = 8;
    private static final int MAX_PATHS = 64;

    private JedisDependency() {
    }

    /**
     * The dependencies a module reaches Jedis through, one list for each way, empty where it declares Jedis itself.
     */
    static Set<List<GroupArtifact>> pathsToJedis(Markers markers, @Nullable VersionComparator versions) {
        Set<List<GroupArtifact>> paths = new HashSet<>();
        Optional<MavenResolutionResult> mrr = markers.findFirst(MavenResolutionResult.class);
        if (mrr.isPresent()) {
            for (List<ResolvedDependency> dependencies : mrr.get().getDependencies().values()) {
                for (ResolvedDependency dependency : dependencies) {
                    // The resolved dependencies of a scope include the transitive ones, so start from the direct ones
                    if (dependency.getDepth() == 0) {
                        collect(dependency, new ArrayList<>(), versions, paths);
                    }
                }
            }
        } else {
            markers.findFirst(GradleProject.class).ifPresent(gp -> {
                for (GradleDependencyConfiguration configuration : gp.getConfigurations()) {
                    for (ResolvedDependency dependency : configuration.getDirectResolved()) {
                        collect(dependency, new ArrayList<>(), versions, paths);
                    }
                }
            });
        }
        return paths;
    }

    /**
     * Whether one of the ways a module reaches Jedis passes only through modules of the build.
     */
    static boolean upgradable(Collection<List<GroupArtifact>> paths, Set<GroupArtifact> projects) {
        for (List<GroupArtifact> path : paths) {
            if (projects.containsAll(path)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The group and artifact a module is depended on by, from its build marker.
     */
    static @Nullable GroupArtifact project(Markers markers) {
        Optional<MavenResolutionResult> mrr = markers.findFirst(MavenResolutionResult.class);
        if (mrr.isPresent()) {
            return new GroupArtifact(mrr.get().getPom().getGroupId(), mrr.get().getPom().getArtifactId());
        }
        return markers.findFirst(GradleProject.class)
                .map(gp -> new GroupArtifact(gp.getGroup() == null ? "" : gp.getGroup(), gp.getName()))
                .orElse(null);
    }

    private static void collect(ResolvedDependency dependency, List<GroupArtifact> through,
                                @Nullable VersionComparator versions, Set<List<GroupArtifact>> paths) {
        if (paths.size() >= MAX_PATHS || through.size() > MAX_DEPTH) {
            return;
        }
        if (GROUP.equals(dependency.getGroupId()) && ARTIFACT.equals(dependency.getArtifactId())) {
            if (versions == null || versions.isValid(null, dependency.getVersion())) {
                paths.add(new ArrayList<>(through));
            }
            return;
        }
        GroupArtifact ga = new GroupArtifact(dependency.getGroupId(), dependency.getArtifactId());
        if (through.contains(ga)) {
            return;
        }
        through.add(ga);
        for (ResolvedDependency child : dependency.getDependencies()) {
            collect(child, through, versions, paths);
        }
        through.remove(through.size() - 1);
    }
}
