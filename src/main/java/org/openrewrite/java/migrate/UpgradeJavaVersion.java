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
package org.openrewrite.java.migrate;

import java.time.Duration;
import java.util.*;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.marker.JavaVersion;
import org.openrewrite.java.migrate.search.FindObsoleteJvmOptions;
import org.openrewrite.java.tree.J;
import org.openrewrite.maven.UpdateMavenProjectPropertyJavaVersion;
import org.openrewrite.maven.UseMavenCompilerPluginReleaseConfiguration;

@EqualsAndHashCode(callSuper = false)
@Value
public class UpgradeJavaVersion extends Recipe {

    @Option(displayName = "Java version",
            description = "The Java version to upgrade to.",
            example = "11")
    Integer version;

    String displayName = "Upgrade Java version";

    String description = "Upgrade build plugin configuration to use the specified Java version. " +
            "This recipe changes `java.toolchain.languageVersion` in `build.gradle(.kts)` of Gradle projects, " +
            "Java-authored Gradle compiler release configuration, `maven-compiler-plugin` target version and related settings, " +
            "the Java version of Maven toolchains and of the `maven-enforcer-plugin` `requireJavaVersion` rule, or Eclipse JDT project metadata. " +
            "Also upgrades the Java version of the base images in Dockerfiles, of the Jib base image, and of the container images " +
            "in CI pipelines, Docker Compose files, Kubernetes manifests, Helm values and Kustomize files, as well as Java Lambda runtimes. " +
            "Images pulled through a private registry or mirror keep their registry, so check that it publishes the new image. " +
            "Removes JVM options that are obsolete at the specified version, and reports those that still need a migration. " +
            "Will not downgrade if the version is newer than the specified version.";

    @Override
    public List<Recipe> getRecipeList() {
        return Arrays.asList(
                new UseMavenCompilerPluginReleaseConfiguration(version),
                new UpgradeMavenPluginJavaVersion(version),
                new UpdateMavenProjectPropertyJavaVersion(version),
                new UpgradeUnmodeledMavenJavaVersion(version),
                new org.openrewrite.jenkins.UpgradeJavaVersion(version, null),
                new UpgradeGradleJavaVersion(version),
                new UpgradeJavaGradleReleaseVersion(version),
                new UpdateSdkMan(String.valueOf(version), null),
                new UpgradeJavaContainerImages(version),
                new UpgradeJavaLambdaRuntime(version),
                new org.openrewrite.gitlab.UpgradeJavaVersion(version),
                new UpgradeDockerImageVersion(version),
                new UpgradeJibBaseImage(version),
                new UpgradeKotlinJvmTargetVersion(version),
                new UpgradeEclipseJavaVersion(version),
                new RemoveObsoleteJvmOptions(version),
                new FindObsoleteJvmOptions(version)
        );
    }

    // Only updates markers, which does not correspond to human manual effort
    Duration estimatedEffortPerOccurrence = Duration.ofMinutes(0);

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        String newVersion = version.toString();
        Map<JavaVersion, JavaVersion> updatedMarkers = new HashMap<>();
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J preVisit(J tree, ExecutionContext ctx) {
                Optional<JavaVersion> maybeJavaVersion = tree.getMarkers().findFirst(JavaVersion.class);
                if (maybeJavaVersion.isPresent() && maybeJavaVersion.get().getMajorVersion() < version) {
                    return tree.withMarkers(tree.getMarkers().setByType(updatedMarkers.computeIfAbsent(maybeJavaVersion.get(),
                            m -> m.withSourceCompatibility(newVersion).withTargetCompatibility(newVersion))));
                }
                return tree;
            }
        };
    }
}
