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
package org.openrewrite.java.migrate;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.FindSourceFiles;
import org.openrewrite.Option;
import org.openrewrite.Preconditions;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.yaml.YamlIsoVisitor;
import org.openrewrite.yaml.tree.Yaml;

@Value
@EqualsAndHashCode(callSuper = false)
public class UpgradeJavaHelmValuesImages extends ScanningRecipe<Set<String>> {

    @Option(displayName = "Java version",
            description = "The Java version to upgrade to.",
            example = "21")
    Integer version;

    String displayName = "Upgrade Java container images in Helm values";
    String description = "Upgrade the Java version of the images in the `values*.yaml` files of Helm charts, given either " +
            "as `repository` and `tag` under `image`, or as a single `image: repository:tag`. " +
            "Images are upgraded as by `UpgradeDockerImageVersion`, which also moves deprecated `openjdk` images to " +
            "`eclipse-temurin`; a `digest` is dropped when its image is upgraded. Only values files with a `Chart.yaml` " +
            "in the same or a parent directory are changed. Images that are not Java images, and templated values, " +
            "are left untouched.";

    @Override
    public Set<String> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<String> chartDirectories) {
        return Preconditions.check(new FindSourceFiles("**/Chart.yaml"), new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof Yaml.Documents) {
                    chartDirectories.add(directory(((Yaml.Documents) tree).getSourcePath()));
                }
                return tree;
            }
        });
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<String> chartDirectories) {
        return Preconditions.check(new FindSourceFiles("**/values*.yaml;**/values*.yml"), new YamlIsoVisitor<ExecutionContext>() {
            @Override
            public Yaml.Documents visitDocuments(Yaml.Documents documents, ExecutionContext ctx) {
                if (isInChart(documents.getSourcePath(), chartDirectories)) {
                    return super.visitDocuments(documents, ctx);
                }
                return documents;
            }

            @Override
            public Yaml.Mapping.Entry visitMappingEntry(Yaml.Mapping.Entry entry, ExecutionContext ctx) {
                Yaml.Mapping.Entry e = super.visitMappingEntry(entry, ctx);
                if (!"image".equals(e.getKey().getValue())) {
                    return e;
                }
                if (e.getValue() instanceof Yaml.Scalar) {
                    Yaml.Scalar reference = (Yaml.Scalar) e.getValue();
                    String upgraded = isTemplated(reference.getValue()) ? null :
                            JavaImageReference.upgrade(reference.getValue(), version);
                    return upgraded == null ? e : e.withValue(reference.withValue(upgraded));
                }
                if (e.getValue() instanceof Yaml.Mapping) {
                    return e.withValue(upgradedImage((Yaml.Mapping) e.getValue()));
                }
                return e;
            }

            private Yaml.Mapping upgradedImage(Yaml.Mapping image) {
                Yaml.Scalar repository = scalar(image, "repository");
                Yaml.Scalar tag = scalar(image, "tag");
                if (repository == null || tag == null || isTemplated(repository.getValue()) || isTemplated(tag.getValue()) ||
                    JavaImageReference.splitReference(repository.getValue()) != null) {
                    return image;
                }
                String upgraded = JavaImageReference.upgrade(repository.getValue() + ':' + tag.getValue(), version);
                String[] repositoryAndTag = upgraded == null ? null : JavaImageReference.splitReference(upgraded);
                if (repositoryAndTag == null) {
                    return image;
                }
                return image.withEntries(ListUtils.map(image.getEntries(), entry -> {
                    String key = entry.getKey().getValue();
                    if ("digest".equals(key)) {
                        return null;
                    }
                    if ("repository".equals(key)) {
                        return entry.withValue(repository.withValue(repositoryAndTag[0]));
                    }
                    if ("tag".equals(key)) {
                        return entry.withValue(tag.withValue(repositoryAndTag[1]));
                    }
                    return entry;
                }));
            }
        });
    }

    private static Yaml.@Nullable Scalar scalar(Yaml.Mapping mapping, String key) {
        for (Yaml.Mapping.Entry entry : mapping.getEntries()) {
            if (key.equals(entry.getKey().getValue()) && entry.getValue() instanceof Yaml.Scalar) {
                return (Yaml.Scalar) entry.getValue();
            }
        }
        return null;
    }

    private static boolean isTemplated(String value) {
        return value.contains("{{");
    }

    private static boolean isInChart(Path valuesFile, Set<String> chartDirectories) {
        for (Path directory = valuesFile.getParent(); directory != null; directory = directory.getParent()) {
            if (chartDirectories.contains(directory.toString())) {
                return true;
            }
        }
        return chartDirectories.contains("");
    }

    private static String directory(Path file) {
        Path parent = file.getParent();
        return parent == null ? "" : parent.toString();
    }
}
