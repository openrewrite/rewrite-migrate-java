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
package org.openrewrite.java.migrate.jakarta;

import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.java.dependencies.ChangeDependency;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.semver.Semver;
import org.openrewrite.semver.VersionComparator;

@Value
@EqualsAndHashCode(callSuper = false)
public class ChangeJaxbApiDependency extends ScanningRecipe<ChangeJaxbApiDependency.Accumulator> {
    private static final ChangeDependency CHANGE = new ChangeDependency(
            "javax.xml.bind", "jaxb-api", "jakarta.xml.bind", "jakarta.xml.bind-api", "3.0.x", null, null, null);
    private static final VersionComparator LEGACY_JJWT = Objects.requireNonNull(Semver.validate("[0,0.10)", null).getValue());

    String displayName = "Migrate the JAXB API dependency unless Recorder, Jackson or `jjwt` still needs it";
    String description = "Migrate JAXB API coordinates while preserving the legacy API needed alongside Jakarta JAXB " +
                         "by external Arquillian Recorder 1.x binaries, by Jackson's JAXB annotations module or by " +
                         "`jjwt` 0.9 and earlier. Recorder modules migrated in the same reactor are excluded.";

    static class Accumulator {
        final Set<String> projects = new HashSet<>();
        final ChangeDependency.Accumulator dependency;

        Accumulator(ChangeDependency.Accumulator dependency) {
            this.dependency = dependency;
        }
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator(CHANGE.getInitialValue(ctx));
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        TreeVisitor<?, ExecutionContext> delegate = CHANGE.getScanner(acc.dependency);
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public Tree preVisit(Tree tree, ExecutionContext ctx) {
                stopAfterPreVisit();
                tree.getMarkers().findFirst(MavenResolutionResult.class).map(currentMrr -> MavenExecutionContextView.view(ctx).getResolutionResult(currentMrr))
                        .ifPresent(model -> acc.projects.add(RetainJaxbApiForArquillianRecorder.projectKey(model)));
                if (tree instanceof SourceFile && delegate.isAcceptable((SourceFile) tree, ctx)) {
                    delegate.visit(tree, ctx);
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        TreeVisitor<?, ExecutionContext> delegate = CHANGE.getVisitor(acc.dependency);
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public Tree preVisit(Tree tree, ExecutionContext ctx) {
                stopAfterPreVisit();
                MavenResolutionResult model = tree.getMarkers().findFirst(MavenResolutionResult.class).map(mrr -> MavenExecutionContextView.view(ctx).getResolutionResult(mrr)).orElse(null);
                if (model != null && RetainJaxbApiForArquillianRecorder.hasJakartaApi(model) &&
                    model.getDependencies().values().stream().flatMap(Collection::stream)
                            .anyMatch(d -> RetainJaxbApiForArquillianRecorder.externalRecorder(d, acc.projects))) {
                    return tree;
                }
                if (retainedForJackson(tree, ctx) || retainedForJjwt(tree, ctx)) {
                    return tree;
                }
                if (tree instanceof SourceFile && delegate.isAcceptable((SourceFile) tree, ctx)) {
                    return delegate.visitNonNull(tree, ctx);
                }
                return tree;
            }
        };
    }

    /**
     * Once the Jakarta API is present, a JAXB 2 API next to Jackson's JAXB module is the one
     * {@code RetainJaxbApiForJackson} keeps, so migrating it again would only have it re-added.
     */
    private static boolean retainedForJackson(Tree tree, ExecutionContext ctx) {
        MavenResolutionResult maven = tree.getMarkers().findFirst(MavenResolutionResult.class).map(mrr -> MavenExecutionContextView.view(ctx).getResolutionResult(mrr)).orElse(null);
        if (maven != null) {
            return RetainJaxbApiForArquillianRecorder.hasJakartaApi(maven) &&
                   !maven.findDependencies("com.fasterxml.jackson.module", "jackson-module-jaxb-annotations", null).isEmpty();
        }
        GradleProject gradle = tree.getMarkers().findFirst(GradleProject.class).orElse(null);
        if (gradle != null) {
            return gradle.getConfigurations().stream().anyMatch(c -> c.findRequestedDependency("jakarta.xml.bind", "jakarta.xml.bind-api") != null) &&
                   gradle.getConfigurations().stream().anyMatch(c -> c.findResolvedDependency("com.fasterxml.jackson.module", "jackson-module-jaxb-annotations") != null);
        }
        return false;
    }

    private static boolean retainedForJjwt(Tree tree, ExecutionContext ctx) {
        MavenResolutionResult maven = tree.getMarkers().findFirst(MavenResolutionResult.class).map(mrr -> MavenExecutionContextView.view(ctx).getResolutionResult(mrr)).orElse(null);
        if (maven != null) {
            return maven.findDependencies("io.jsonwebtoken", "jjwt", null).stream()
                    .anyMatch(d -> LEGACY_JJWT.isValid(null, d.getVersion()));
        }
        GradleProject gradle = tree.getMarkers().findFirst(GradleProject.class).orElse(null);
        if (gradle != null) {
            return gradle.getConfigurations().stream()
                    .map(c -> c.findResolvedDependency("io.jsonwebtoken", "jjwt"))
                    .anyMatch(d -> d != null && LEGACY_JJWT.isValid(null, d.getVersion()));
        }
        return false;
    }
}
