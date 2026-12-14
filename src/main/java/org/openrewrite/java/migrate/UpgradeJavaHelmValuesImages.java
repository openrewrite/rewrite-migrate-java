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

import java.math.BigInteger;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
import org.openrewrite.marker.Markers;
import org.openrewrite.yaml.YamlIsoVisitor;
import org.openrewrite.yaml.tree.Yaml;

import static java.util.Arrays.asList;
import static org.openrewrite.Tree.randomId;

@Value
@EqualsAndHashCode(callSuper = false)
public class UpgradeJavaHelmValuesImages extends ScanningRecipe<UpgradeJavaHelmValuesImages.Accumulator> {

    private static final String CHART = "**/Chart.yaml";
    private static final String VALUES = "**/values*.yaml;**/values*.yml";
    private static final Pattern CHART_VERSION = Pattern.compile("(\\d+\\.\\d+\\.)(\\d+)");

    private static final Set<String> YAML_NULLS = new HashSet<>(asList("~", "null", "Null", "NULL"));

    @Option(displayName = "Java version",
            description = "The Java version to upgrade to.",
            example = "21")
    Integer version;

    @Option(displayName = "Bump chart version",
            description = "Whether to increment the patch version of a chart whose values change, so that it is " +
                    "published as a new release. Defaults to `true`.",
            required = false)
    @Nullable
    Boolean bumpChartVersion;

    String displayName = "Upgrade Java container images in Helm values";
    String description = "Upgrade the Java version of the images in the `values*.yaml` files of Helm charts, given either " +
            "as a mapping holding `repository` and `tag`, whatever its key, or as a single `repository:tag` under " +
            "a key ending in `image` or `Image`, such as `image` or `javaImage`. A `registry` next to `repository` is " +
            "used to recognise the image, but is left as written. Images are upgraded as by `UpgradeDockerImageVersion`, " +
            "which also moves deprecated `openjdk` images to `eclipse-temurin`; a `digest` is emptied when its image " +
            "is upgraded, rather than removed, as templates and values schemas may expect the key. Only values " +
            "files with a `Chart.yaml` in the same or a parent directory are changed, and the patch component of the " +
            "`version` of the nearest such chart is incremented, so that the chart is published as a new release; " +
            "a `version` that is not a plain `X.Y.Z` is left as written. Images that are not Java images, " +
            "and templated values, are left untouched.";

    public static class Accumulator {
        /// The `version` of each chart as scanned, by the directory holding its `Chart.yaml`.
        final Map<String, @Nullable String> chartVersions = new HashMap<>();
        final Set<Path> upgradedValuesFiles = new HashSet<>();
        private @Nullable Map<String, String> upgradedChartVersions;

        Map<String, String> upgradedChartVersions() {
            if (upgradedChartVersions == null) {
                upgradedChartVersions = new HashMap<>();
                for (Path valuesFile : upgradedValuesFiles) {
                    String chart = nearestChart(valuesFile, chartVersions.keySet());
                    String version = chart == null ? null : chartVersions.get(chart);
                    if (version != null) {
                        upgradedChartVersions.put(chart, version);
                    }
                }
            }
            return upgradedChartVersions;
        }
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        TreeVisitor<?, ExecutionContext> charts = Preconditions.check(new FindSourceFiles(CHART), new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof Yaml.Documents) {
                    Yaml.Documents chart = (Yaml.Documents) tree;
                    acc.chartVersions.put(directory(chart.getSourcePath()), chartVersion(chart));
                }
                return tree;
            }
        });
        TreeVisitor<?, ExecutionContext> values = Preconditions.check(new FindSourceFiles(VALUES), new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (bumpsChartVersion() && tree instanceof Yaml.Documents && new ValuesVisitor().visit(tree, ctx) != tree) {
                    acc.upgradedValuesFiles.add(((Yaml.Documents) tree).getSourcePath());
                }
                return tree;
            }
        });
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                charts.visit(tree, ctx);
                values.visit(tree, ctx);
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        TreeVisitor<?, ExecutionContext> values = Preconditions.check(new FindSourceFiles(VALUES), new ValuesVisitor() {
            @Override
            public Yaml.Documents visitDocuments(Yaml.Documents documents, ExecutionContext ctx) {
                return nearestChart(documents.getSourcePath(), acc.chartVersions.keySet()) == null ?
                        documents : super.visitDocuments(documents, ctx);
            }
        });
        TreeVisitor<?, ExecutionContext> charts = bumpsChartVersion() ?
                Preconditions.check(new FindSourceFiles(CHART), new ChartVersionVisitor(acc.upgradedChartVersions())) :
                TreeVisitor.noop();
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                return charts.visit(values.visit(tree, ctx), ctx);
            }
        };
    }

    /// Composites upgrade through several Java versions in one run, as `UpgradeToJava21` does through
    /// `UpgradeJavaVersion(17)` and `UpgradeJavaVersion(21)`, and each scans the chart as it was before the run. A chart
    /// is only bumped while its `version` is still the one scanned, so that it is released once per run.
    private static class ChartVersionVisitor extends YamlIsoVisitor<ExecutionContext> {
        private final Map<String, String> scannedVersions;

        ChartVersionVisitor(Map<String, String> scannedVersions) {
            this.scannedVersions = scannedVersions;
        }

        @Override
        public Yaml.Documents visitDocuments(Yaml.Documents documents, ExecutionContext ctx) {
            return scannedVersions.containsKey(directory(documents.getSourcePath())) ?
                    super.visitDocuments(documents, ctx) : documents;
        }

        @Override
        public Yaml.Mapping.Entry visitMappingEntry(Yaml.Mapping.Entry entry, ExecutionContext ctx) {
            Yaml.Mapping.Entry e = super.visitMappingEntry(entry, ctx);
            if (!"version".equals(e.getKey().getValue()) || !(e.getValue() instanceof Yaml.Scalar) ||
                !(getCursor().getParentTreeCursor().getParentTreeCursor().getValue() instanceof Yaml.Document)) {
                return e;
            }
            Yaml.Scalar version = (Yaml.Scalar) e.getValue();
            Matcher semver = CHART_VERSION.matcher(version.getValue());
            String chart = directory(getCursor().firstEnclosingOrThrow(Yaml.Documents.class).getSourcePath());
            if (!semver.matches() || !version.getValue().equals(scannedVersions.get(chart))) {
                return e;
            }
            return e.withValue(version.withValue(semver.group(1) + new BigInteger(semver.group(2)).add(BigInteger.ONE)));
        }
    }

    private static @Nullable String chartVersion(Yaml.Documents chart) {
        if (chart.getDocuments().isEmpty() || !(chart.getDocuments().get(0).getBlock() instanceof Yaml.Mapping)) {
            return null;
        }
        Yaml.Scalar version = scalar((Yaml.Mapping) chart.getDocuments().get(0).getBlock(), "version");
        return version == null ? null : version.getValue();
    }

    private boolean bumpsChartVersion() {
        return !Boolean.FALSE.equals(bumpChartVersion);
    }

    private class ValuesVisitor extends YamlIsoVisitor<ExecutionContext> {
        @Override
        public Yaml.Mapping.Entry visitMappingEntry(Yaml.Mapping.Entry entry, ExecutionContext ctx) {
            Yaml.Mapping.Entry e = super.visitMappingEntry(entry, ctx);
            if (!isImageKey(e.getKey().getValue()) || !(e.getValue() instanceof Yaml.Scalar)) {
                return e;
            }
            Yaml.Scalar reference = (Yaml.Scalar) e.getValue();
            String upgraded = isTemplated(reference.getValue()) ? null :
                    JavaImageReference.upgrade(reference.getValue(), version);
            return upgraded == null ? e : e.withValue(reference.withValue(upgraded));
        }

        @Override
        public Yaml.Mapping visitMapping(Yaml.Mapping mapping, ExecutionContext ctx) {
            return upgradedImage(super.visitMapping(mapping, ctx));
        }

        private Yaml.Mapping upgradedImage(Yaml.Mapping image) {
            Yaml.Scalar repository = scalar(image, "repository");
            Yaml.Scalar tag = scalar(image, "tag");
            if (repository == null || tag == null || isTemplated(repository.getValue()) || isTemplated(tag.getValue()) ||
                JavaImageReference.splitReference(repository.getValue()) != null) {
                return image;
            }
            String registry = registryPrefix(scalar(image, "registry"));
            String upgraded = JavaImageReference.upgrade(registry + repository.getValue() + ':' + tag.getValue(), version);
            String[] repositoryAndTag = upgraded == null ? null : JavaImageReference.splitReference(upgraded);
            if (repositoryAndTag == null) {
                return image;
            }
            String newRepository = repositoryAndTag[0].substring(registry.length());
            return image.withEntries(ListUtils.map(image.getEntries(), entry -> {
                String key = entry.getKey().getValue();
                if ("digest".equals(key)) {
                    Yaml.Block digest = entry.getValue();
                    if (digest instanceof Yaml.Scalar) {
                        return entry.withValue(emptied((Yaml.Scalar) digest));
                    }
                    if (digest instanceof Yaml.Alias) {
                        return entry.withValue(new Yaml.Scalar(randomId(), digest.getPrefix(), Markers.EMPTY,
                                Yaml.Scalar.Style.DOUBLE_QUOTED, null, null, ""));
                    }
                }
                if ("repository".equals(key)) {
                    return entry.withValue(repository.withValue(newRepository));
                }
                if ("tag".equals(key)) {
                    return entry.withValue(tag.withValue(repositoryAndTag[1]));
                }
                return entry;
            }));
        }
    }

    private static Yaml.@Nullable Scalar scalar(Yaml.Mapping mapping, String key) {
        for (Yaml.Mapping.Entry entry : mapping.getEntries()) {
            if (key.equals(entry.getKey().getValue()) && entry.getValue() instanceof Yaml.Scalar) {
                return (Yaml.Scalar) entry.getValue();
            }
        }
        return null;
    }

    private static boolean isImageKey(String key) {
        return key.endsWith("image") || key.endsWith("Image");
    }

    /// A templated registry can not be resolved, so the image is recognised by its repository alone, as it
    /// would be without a registry.
    private static String registryPrefix(Yaml.@Nullable Scalar registry) {
        if (registry == null || isNull(registry) || isTemplated(registry.getValue())) {
            return "";
        }
        String value = registry.getValue().replaceAll("/+$", "");
        return value.isEmpty() ? "" : value + '/';
    }

    /// A digest pins the old image, but the key is kept, as a values schema or a template may require it. A null or
    /// templated digest pins nothing this file decides, so it is left as written.
    private static Yaml.Scalar emptied(Yaml.Scalar digest) {
        if (digest.getValue().isEmpty() || isNull(digest) || isTemplated(digest.getValue())) {
            return digest;
        }
        return digest.getStyle() == Yaml.Scalar.Style.SINGLE_QUOTED ? digest.withValue("") :
                digest.withStyle(Yaml.Scalar.Style.DOUBLE_QUOTED).withValue("");
    }

    private static boolean isNull(Yaml.Scalar scalar) {
        return scalar.getStyle() == Yaml.Scalar.Style.PLAIN && YAML_NULLS.contains(scalar.getValue());
    }

    private static boolean isTemplated(String value) {
        return value.contains("{{");
    }

    private static @Nullable String nearestChart(Path valuesFile, Set<String> chartDirectories) {
        for (Path directory = valuesFile.getParent(); directory != null; directory = directory.getParent()) {
            if (chartDirectories.contains(directory.toString())) {
                return directory.toString();
            }
        }
        return chartDirectories.contains("") ? "" : null;
    }

    private static String directory(Path file) {
        Path parent = file.getParent();
        return parent == null ? "" : parent.toString();
    }
}
