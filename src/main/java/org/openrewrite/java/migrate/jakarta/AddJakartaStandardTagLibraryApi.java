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
package org.openrewrite.java.migrate.jakarta;

import java.util.LinkedHashSet;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.gradle.AddDependencyVisitor;
import org.openrewrite.gradle.IsBuildGradle;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.gradle.trait.GradleDependency;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.maven.MavenIsoVisitor;
import org.openrewrite.xml.tree.Xml;

@Value
@EqualsAndHashCode(callSuper = false)
public class AddJakartaStandardTagLibraryApi extends Recipe {
    private static final String IMPLEMENTATION_GROUP_ID = "org.glassfish.web";
    private static final String IMPLEMENTATION_ARTIFACT_ID = "jakarta.servlet.jsp.jstl";
    private static final String API_GROUP_ID = "jakarta.servlet.jsp.jstl";
    private static final String API_ARTIFACT_ID = "jakarta.servlet.jsp.jstl-api";
    private static final String API_VERSION = "3.0.x";

    String displayName = "Add the Jakarta Standard Tag Library API beside its implementation";

    String description = "`org.glassfish.web:jakarta.servlet.jsp.jstl:3.0.1` no longer brings in the API its tag handlers extend, so " +
            "an application that declares only the implementation fails on the first JSTL tag of a JSP with a " +
            "`NoClassDefFoundError`. This adds `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api` in the same Maven " +
            "scope or Gradle configuration as the implementation, unless the project already has it.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof Xml.Document) {
                    MavenIsoVisitor<ExecutionContext> addToMaven = addToMaven();
                    return addToMaven.isAcceptable((Xml.Document) tree, ctx) ? addToMaven.visit(tree, ctx) : tree;
                }
                if (tree instanceof JavaSourceFile && new IsBuildGradle<ExecutionContext>(true).visit(tree, ctx) != tree) {
                    return addToGradle((JavaSourceFile) tree, ctx);
                }
                return tree;
            }
        };
    }

    private static MavenIsoVisitor<ExecutionContext> addToMaven() {
        return new MavenIsoVisitor<ExecutionContext>() {
            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                if (isDependencyTag(IMPLEMENTATION_GROUP_ID, IMPLEMENTATION_ARTIFACT_ID) &&
                    getResolutionResult().findDependencies(API_GROUP_ID, API_ARTIFACT_ID, null).isEmpty()) {
                    String scope = getResolutionResult().getPom().getValue(tag.getChildValue("scope").orElse(null));
                    doAfterVisit(new org.openrewrite.maven.AddDependencyVisitor(API_GROUP_ID, API_ARTIFACT_ID, API_VERSION,
                            null, scope, null, null, null, null, null));
                }
                return super.visitTag(tag, ctx);
            }
        };
    }

    private static JavaSourceFile addToGradle(JavaSourceFile buildFile, ExecutionContext ctx) {
        GradleProject gradleProject = buildFile.getMarkers().findFirst(GradleProject.class).orElse(null);
        if (gradleProject == null) {
            return buildFile;
        }
        for (GradleDependencyConfiguration configuration : gradleProject.getConfigurations()) {
            if (configuration.findRequestedDependency(API_GROUP_ID, API_ARTIFACT_ID) != null ||
                configuration.findResolvedDependency(API_GROUP_ID, API_ARTIFACT_ID) != null) {
                return buildFile;
            }
        }
        Set<String> configurations = new LinkedHashSet<>();
        new GradleDependency.Matcher()
                .groupId(IMPLEMENTATION_GROUP_ID)
                .artifactId(IMPLEMENTATION_ARTIFACT_ID)
                .asVisitor((GradleDependency dependency, Set<String> names) -> {
                    names.add(dependency.getConfigurationName());
                    return dependency.getTree();
                })
                .visit(buildFile, configurations);
        JavaSourceFile result = buildFile;
        for (String configuration : configurations) {
            result = (JavaSourceFile) new AddDependencyVisitor(API_GROUP_ID, API_ARTIFACT_ID, API_VERSION, null,
                    configuration, null, null, null, null, null).visitNonNull(result, ctx);
        }
        return result;
    }
}
