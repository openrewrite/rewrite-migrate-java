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

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.tree.GroupArtifact;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.Pom;
import org.openrewrite.maven.tree.ResolvedManagedDependency;
import org.openrewrite.maven.tree.Version;
import org.openrewrite.xml.tree.Xml;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

public class ModuleManagesOldCommonsPool2 extends Recipe {

    private static final Version JEDIS_4_MINIMUM = new Version("2.10.0");

    @Getter
    final String displayName = "Maven module manages a `commons-pool2` older than Jedis 4 needs";

    @Getter
    final String description = "Marks the pom of each Maven module that depends on Jedis, itself or through other modules of the build, and whose dependency management, " +
            "its own or one inherited from a parent or imported from a BOM such as Spring Boot's, sets " +
            "`org.apache.commons:commons-pool2` below 2.10.0, which keeps the version Jedis asks for from applying. " +
            "Intended as a precondition for the Jedis migrations.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof Xml.Document)) {
                    return tree;
                }
                Optional<MavenResolutionResult> mrr = tree.getMarkers().findFirst(MavenResolutionResult.class);
                if (!mrr.isPresent()) {
                    return tree;
                }
                Set<GroupArtifact> projects = new HashSet<>();
                for (Pom pom : mrr.get().getProjectPoms().values()) {
                    projects.add(new GroupArtifact(pom.getGroupId(), pom.getArtifactId()));
                }
                if (!JedisDependency.upgradable(JedisDependency.pathsToJedis(tree.getMarkers(), null), projects)) {
                    return tree;
                }
                for (ResolvedManagedDependency managed : mrr.get().getPom().getDependencyManagement()) {
                    if ("org.apache.commons".equals(managed.getGroupId()) && "commons-pool2".equals(managed.getArtifactId()) &&
                        managed.getVersion() != null && new Version(managed.getVersion()).compareTo(JEDIS_4_MINIMUM) < 0) {
                        return SearchResult.found(tree, "Manages commons-pool2 " + managed.getVersion());
                    }
                }
                return tree;
            }
        };
    }
}
