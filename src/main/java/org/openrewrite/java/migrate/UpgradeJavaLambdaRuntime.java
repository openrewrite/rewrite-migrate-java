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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.yaml.JsonPathMatcher;
import org.openrewrite.yaml.YamlIsoVisitor;
import org.openrewrite.yaml.tree.Yaml;

@Value
@EqualsAndHashCode(callSuper = false)
public class UpgradeJavaLambdaRuntime extends Recipe {

    private static final Pattern JAVA_RUNTIME = Pattern.compile("java(\\d+)(?:\\.al2(?:023)?)?");
    private static final Pattern SERVERLESS_FILE = Pattern.compile("serverless[^/]*\\.ya?ml");

    private static final JsonPathMatcher SERVERLESS_RUNTIME = new JsonPathMatcher("$.provider.runtime");
    private static final JsonPathMatcher SERVERLESS_FUNCTION_RUNTIME = new JsonPathMatcher("$.functions.*.runtime");
    private static final JsonPathMatcher SERVERLESS_LAYER_RUNTIMES = new JsonPathMatcher("$.layers.*.compatibleRuntimes");

    private static final String INDIRECTION = "INDIRECTION";

    @Option(displayName = "Java version",
            description = "The Java version to upgrade to.",
            example = "21")
    Integer version;

    String displayName = "Upgrade Java Lambda runtimes";
    String description = "Upgrade Java Lambda runtimes such as `java11` to the runtime of the target Java version in " +
            "CloudFormation and SAM templates, including the SAM `Globals` section and `CompatibleRuntimes` of layer " +
            "versions, and in `serverless.yml` files, at `provider.runtime` and `functions.*.runtime`. " +
            "A YAML anchor aliased from a runtime is upgraded where it is defined, and a parameter referenced with " +
            "`!Ref` or `Ref:` has its `Default` and `AllowedValues` upgraded. " +
            "CloudFormation templates are recognized by their content rather than their file name. " +
            "Runtimes are never downgraded, and are left unchanged where AWS Lambda offers no runtime for the target " +
            "version.";

    /// What the runtime values of a template point at, which therefore has to be upgraded where it is defined.
    private static final class Indirection {
        final boolean serverless;
        final Set<String> anchors = new HashSet<>();
        final Set<String> parameters = new HashSet<>();

        Indirection(boolean serverless) {
            this.serverless = serverless;
        }
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        if (!hasLambdaRuntime(version)) {
            return TreeVisitor.noop();
        }
        return new YamlIsoVisitor<ExecutionContext>() {
            @Override
            public Yaml.Documents visitDocuments(Yaml.Documents documents, ExecutionContext ctx) {
                boolean serverless = SERVERLESS_FILE.matcher(documents.getSourcePath().getFileName().toString()).matches();
                if (!serverless && !isCloudFormation(documents)) {
                    return documents;
                }
                Indirection indirection = new YamlIsoVisitor<Indirection>() {
                    @Override
                    public Yaml.Mapping.Entry visitMappingEntry(Yaml.Mapping.Entry entry, Indirection found) {
                        if (isRuntime(entry, serverless, getCursor())) {
                            recordIndirection(entry.getValue(), found);
                        } else if (isRuntimeList(entry, serverless, getCursor()) && entry.getValue() instanceof Yaml.Sequence) {
                            for (Yaml.Sequence.Entry runtime : ((Yaml.Sequence) entry.getValue()).getEntries()) {
                                recordIndirection(runtime.getBlock(), found);
                            }
                        }
                        return super.visitMappingEntry(entry, found);
                    }
                }.reduce(documents, new Indirection(serverless), getCursor().getParentOrThrow());
                getCursor().putMessage(INDIRECTION, indirection);
                return super.visitDocuments(documents, ctx);
            }

            @Override
            public Yaml.Scalar visitScalar(Yaml.Scalar scalar, ExecutionContext ctx) {
                Yaml.Scalar s = super.visitScalar(scalar, ctx);
                return isAliased(s) ? upgraded(s) : s;
            }

            @Override
            public Yaml.Mapping.Entry visitMappingEntry(Yaml.Mapping.Entry entry, ExecutionContext ctx) {
                Yaml.Mapping.Entry e = super.visitMappingEntry(entry, ctx);
                boolean serverless = indirection().serverless;
                if (isRuntime(e, serverless, getCursor()) && e.getValue() instanceof Yaml.Scalar) {
                    return e.withValue(upgradedUnlessAliased((Yaml.Scalar) e.getValue()));
                }
                if (isRuntimeList(e, serverless, getCursor()) && e.getValue() instanceof Yaml.Sequence) {
                    return e.withValue(upgradedList((Yaml.Sequence) e.getValue()));
                }
                if (!serverless && !indirection().parameters.isEmpty() &&
                    "Parameters".equals(e.getKey().getValue()) && e.getValue() instanceof Yaml.Mapping &&
                    getCursor().getPathAsStream(Yaml.Mapping.Entry.class::isInstance).count() == 1) {
                    Yaml.Mapping parameters = (Yaml.Mapping) e.getValue();
                    return e.withValue(parameters.withEntries(ListUtils.map(parameters.getEntries(), parameter ->
                            indirection().parameters.contains(parameter.getKey().getValue()) ?
                                    upgradedParameter(parameter) : parameter)));
                }
                return e;
            }

            private Yaml.Mapping.Entry upgradedParameter(Yaml.Mapping.Entry parameter) {
                if (!(parameter.getValue() instanceof Yaml.Mapping)) {
                    return parameter;
                }
                Yaml.Mapping attributes = (Yaml.Mapping) parameter.getValue();
                return parameter.withValue(attributes.withEntries(ListUtils.map(attributes.getEntries(), attribute -> {
                    if ("Default".equals(attribute.getKey().getValue()) && attribute.getValue() instanceof Yaml.Scalar) {
                        return attribute.withValue(upgradedUnlessAliased((Yaml.Scalar) attribute.getValue()));
                    }
                    if ("AllowedValues".equals(attribute.getKey().getValue()) && attribute.getValue() instanceof Yaml.Sequence) {
                        return attribute.withValue(upgradedList((Yaml.Sequence) attribute.getValue()));
                    }
                    return attribute;
                })));
            }

            /// Upgrades each Java runtime of a list, dropping an entry that ends up a duplicate of an earlier one.
            private Yaml.Sequence upgradedList(Yaml.Sequence runtimes) {
                Set<String> seen = new HashSet<>();
                List<Yaml.Sequence.Entry> original = runtimes.getEntries();
                List<Yaml.Sequence.Entry> mapped = ListUtils.map(original, entry -> {
                    if (!(entry.getBlock() instanceof Yaml.Scalar)) {
                        return entry;
                    }
                    Yaml.Scalar runtime = upgradedUnlessAliased((Yaml.Scalar) entry.getBlock());
                    boolean isJava = JAVA_RUNTIME.matcher(runtime.getValue()).matches();
                    return isJava && !seen.add(runtime.getValue()) ? null : entry.withBlock(runtime);
                });
                // In a flow sequence, dropping the last entry must not leave a comma behind on the new last one
                if (mapped != original && !mapped.isEmpty() &&
                    original.get(original.size() - 1).getTrailingCommaPrefix() == null) {
                    mapped = ListUtils.mapLast(mapped, e -> e.withTrailingCommaPrefix(null));
                }
                return runtimes.withEntries(mapped);
            }

            private boolean isAliased(Yaml.Scalar scalar) {
                return scalar.getAnchor() != null && indirection().anchors.contains(scalar.getAnchor().getKey());
            }

            /// A runtime that is aliased has been upgraded already, by `visitScalar`.
            private Yaml.Scalar upgradedUnlessAliased(Yaml.Scalar runtime) {
                return isAliased(runtime) ? runtime : upgraded(runtime);
            }

            private Yaml.Scalar upgraded(Yaml.Scalar runtime) {
                Matcher matcher = JAVA_RUNTIME.matcher(runtime.getValue());
                if (!matcher.matches() || Integer.parseInt(matcher.group(1)) >= version) {
                    return runtime;
                }
                return runtime.withValue("java" + version);
            }

            private Indirection indirection() {
                return getCursor().getNearestMessage(INDIRECTION, new Indirection(false));
            }
        };
    }

    /// AWS Lambda only adds runtimes for LTS releases, as `java8.al2`, `java11`, `java17`, `java21` and `java25` so
    /// far, so there is none for versions such as 22 through 24. Since Java 17 an LTS release comes every four
    /// feature releases, which anticipates the runtimes Lambda adds next.
    /// See https://docs.aws.amazon.com/lambda/latest/dg/lambda-runtimes.html.
    private static boolean hasLambdaRuntime(int javaVersion) {
        return javaVersion == 8 || javaVersion == 11 || javaVersion >= 17 && (javaVersion - 17) % 4 == 0;
    }

    private static boolean isRuntime(Yaml.Mapping.Entry entry, boolean serverless, Cursor cursor) {
        String key = entry.getKey().getValue();
        return serverless ?
                "runtime".equals(key) && (SERVERLESS_RUNTIME.matches(cursor) || SERVERLESS_FUNCTION_RUNTIME.matches(cursor)) :
                "Runtime".equals(key);
    }

    private static boolean isRuntimeList(Yaml.Mapping.Entry entry, boolean serverless, Cursor cursor) {
        String key = entry.getKey().getValue();
        return serverless ?
                "compatibleRuntimes".equals(key) && SERVERLESS_LAYER_RUNTIMES.matches(cursor) :
                "CompatibleRuntimes".equals(key);
    }

    private static void recordIndirection(Yaml.Block runtime, Indirection found) {
        if (runtime instanceof Yaml.Alias) {
            found.anchors.add(((Yaml.Alias) runtime).getAnchor().getKey());
        } else if (runtime instanceof Yaml.Scalar) {
            Yaml.Scalar scalar = (Yaml.Scalar) runtime;
            if (scalar.getTag() != null && isRefTag(scalar.getTag().getName())) {
                found.parameters.add(scalar.getValue().trim());
            }
        } else if (runtime instanceof Yaml.Mapping) {
            List<Yaml.Mapping.Entry> entries = ((Yaml.Mapping) runtime).getEntries();
            if (entries.size() == 1 && "Ref".equals(entries.get(0).getKey().getValue()) &&
                entries.get(0).getValue() instanceof Yaml.Scalar) {
                found.parameters.add(((Yaml.Scalar) entries.get(0).getValue()).getValue().trim());
            }
        }
    }

    private static boolean isRefTag(String name) {
        return "Ref".equals(name) || "!Ref".equals(name);
    }

    /// A CloudFormation or SAM template declares an `AWSTemplateFormatVersion`, an `AWS::` `Transform`, or
    /// `Resources` of `AWS::` types.
    private static boolean isCloudFormation(Yaml.Documents documents) {
        for (Yaml.Document document : documents.getDocuments()) {
            if (!(document.getBlock() instanceof Yaml.Mapping)) {
                continue;
            }
            for (Yaml.Mapping.Entry entry : ((Yaml.Mapping) document.getBlock()).getEntries()) {
                String key = entry.getKey().getValue();
                if ("AWSTemplateFormatVersion".equals(key) ||
                    "Transform".equals(key) && mentionsAws(entry.getValue()) ||
                    "Resources".equals(key) && declaresAwsResource(entry.getValue())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean mentionsAws(Yaml.Block transform) {
        if (transform instanceof Yaml.Sequence) {
            for (Yaml.Sequence.Entry entry : ((Yaml.Sequence) transform).getEntries()) {
                if (mentionsAws(entry.getBlock())) {
                    return true;
                }
            }
            return false;
        }
        return transform instanceof Yaml.Scalar && ((Yaml.Scalar) transform).getValue().startsWith("AWS::");
    }

    private static boolean declaresAwsResource(Yaml.Block resources) {
        if (!(resources instanceof Yaml.Mapping)) {
            return false;
        }
        for (Yaml.Mapping.Entry resource : ((Yaml.Mapping) resources).getEntries()) {
            if (resource.getValue() instanceof Yaml.Mapping) {
                for (Yaml.Mapping.Entry attribute : ((Yaml.Mapping) resource.getValue()).getEntries()) {
                    if ("Type".equals(attribute.getKey().getValue()) && attribute.getValue() instanceof Yaml.Scalar &&
                        ((Yaml.Scalar) attribute.getValue()).getValue().startsWith("AWS::")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
