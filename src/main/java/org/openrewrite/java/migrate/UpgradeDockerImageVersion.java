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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.docker.DockerIsoVisitor;
import org.openrewrite.docker.trait.DockerFrom;
import org.openrewrite.docker.tree.Docker;
import org.openrewrite.internal.ListUtils;

import static java.util.Collections.emptyMap;
import static java.util.Objects.requireNonNull;
import static org.openrewrite.java.migrate.JavaImageReference.*;

@EqualsAndHashCode(callSuper = false)
@Value
public class UpgradeDockerImageVersion extends Recipe {

    @Option(displayName = "Java version",
            description = "The Java version to upgrade to.",
            example = "11")
    Integer version;

    private static final String ARG_DEFAULTS = "argDefaults";
    private static final String ARG_UPGRADES = "argUpgrades";

    String displayName = "Upgrade Docker image Java version";
    String description = "Upgrade Docker image tags to use the specified Java version. " +
            "Updates common Java Docker images including `eclipse-temurin`, `amazoncorretto`, `azul/zulu-openjdk`, " +
            "and others. Also migrates deprecated images (`openjdk`, `adoptopenjdk`) to `eclipse-temurin`, " +
            "preserving any tag suffix such as `-jre-alpine`. Images pulled through a registry mirror or proxy, such as " +
            "`artifactory.example.com/docker-remote/eclipse-temurin`, are recognised by the last components of their " +
            "path, while the registry and any prefix are kept as written. The Microsoft Build of OpenJDK on " +
            "`mcr.microsoft.com`, Corretto on Docker Hub and ECR Public, and the distroless and Red Hat UBI images " +
            "that carry the Java version in their name, such as `gcr.io/distroless/java17-debian12` and " +
            "`ubi9/openjdk-17`, are upgraded only where an image is published for the new Java version, on the same " +
            "operating system release where there is one, or else the oldest later one. Where no image is published " +
            "for the new Java version with the same variant, the tag moves to the nearest one that is, on the same " +
            "operating system: Corretto's `8-alpine-jre` becomes the JDK image `25-alpine`, as Corretto publishes no " +
            "JRE images beyond Java 8, `17-al2-jdk` becomes `25-al2023-jdk`, and an operating system release a vendor " +
            "stopped building on, such as Ubuntu 20.04, or a pinned Alpine release, is dropped or moves to its " +
            "successor. The `eclipse-temurin` and `amazoncorretto` based `maven` build images move to " +
            "the `3` or maintained `3.9` line, including from the deprecated `maven:3-jdk-8`, " +
            "while the `gradle` build images " +
            "move to a Gradle release that runs on the new Java version where the old one can not, as in `gradle:8-jdk17` " +
            "becoming `gradle:9-jdk25`. A pinned patch or update version is dropped, as in " +
            "`17.0.9_9-jdk` becoming `25-jdk`, as images are not published for that patch of the new version. " +
            "When a `FROM` is built from a build argument, the default value of the corresponding global `ARG` is " +
            "upgraded instead, such that `ARG java_version=17` used as `FROM eclipse-temurin:${java_version}` " +
            "becomes `ARG java_version=25`. Image references built " +
            "from arguments without a default value are left untouched, as their value can not be determined " +
            "statically. A digest pin is dropped when the tag is upgraded, as the stale digest would otherwise " +
            "keep resolving to the old image.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        if (version == null) {
            return TreeVisitor.noop();
        }
        return new DockerIsoVisitor<ExecutionContext>() {

            @Override
            public Docker.File visitFile(Docker.File file, ExecutionContext ctx) {
                Map<String, String> defaults = new HashMap<>();
                for (Docker.Arg arg : file.getGlobalArgs()) {
                    String value = arg.getValue() == null ? null : text(arg.getValue());
                    if (value != null) {
                        defaults.put(arg.getName().getText(), unquoted(value));
                    }
                }

                Map<String, String> upgrades = new HashMap<>();
                getCursor().putMessage(ARG_DEFAULTS, defaults);
                getCursor().putMessage(ARG_UPGRADES, upgrades);
                Docker.File f = super.visitFile(file, ctx);
                if (upgrades.isEmpty()) {
                    return f;
                }
                return f.withGlobalArgs(ListUtils.map(f.getGlobalArgs(), arg -> {
                    String name = arg.getName().getText();
                    String upgraded = upgrades.get(name);
                    // A name may be declared more than once; only the declaration the default was read from moves
                    String value = arg.getValue() == null ? null : text(arg.getValue());
                    if (upgraded == null || value == null || !defaults.get(name).equals(unquoted(value))) {
                        return arg;
                    }
                    return arg.withValue(withText(requireNonNull(arg.getValue()), requoted(value, upgraded)));
                }));
            }

            @Override
            public Docker.From visitFrom(Docker.From from, ExecutionContext ctx) {
                if (containsVariable(from.getImageName()) || containsVariable(from.getTag())) {
                    return upgradeThroughArgs(from,
                            getCursor().getNearestMessage(ARG_DEFAULTS, emptyMap()),
                            getCursor().getNearestMessage(ARG_UPGRADES, new HashMap<>()));
                }

                DockerFrom image = new DockerFrom(getCursor());
                String newTag = upgradedTag(image.getImageName().orElse(""), image.getTag().orElse(""), version);
                if (newTag == null) {
                    return from;
                }
                String imageName = image.getImageName().orElse("");
                String newImageName = upgradedImageName(imageName, version);
                if (newImageName == null) {
                    return from;
                }
                if (!newImageName.equals(imageName)) {
                    return image.withImageReference(reference(newImageName, newTag));
                }
                return image.withTag(newTag).withDigest(null);
            }
        };
    }

    private Docker.From upgradeThroughArgs(Docker.From from, Map<String, String> defaults, Map<String, String> upgrades) {
        String imageVariable = soleVariable(from.getImageName());
        String tagVariable = from.getTag() == null ? null : leadingVariable(from.getTag());
        String imageName = imageVariable == null ?
                textWithVariables(from.getImageName()) :
                defaults.get(imageVariable);
        if (imageName == null) {
            return from;
        }

        String tag;
        // The literal text after a variable at the start of the tag, as `-jre` of `${JAVA_VERSION}-jre`
        String tagSuffix = "";
        boolean wholeReference = from.getTag() == null;
        if (wholeReference) {
            // A single argument holding the whole reference, as in `FROM ${BASE_IMAGE}`
            if (imageVariable == null) {
                return from;
            }
            String[] reference = splitReference(imageName);
            if (reference == null) {
                // An image with the Java version in its name, such as `gcr.io/distroless/java17-debian12`, needs no tag
                String upgraded = upgrade(imageName, version);
                if (upgraded == null) {
                    return from;
                }
                upgrades.put(imageVariable, upgraded);
                return from.withDigest(null);
            }
            imageName = reference[0];
            tag = reference[1];
        } else if (tagVariable == null) {
            tag = text(from.getTag());
        } else {
            tag = defaults.get(tagVariable);
            String suffix = textAfterLeadingVariable(from.getTag());
            if (suffix == null) {
                return from;
            }
            tagSuffix = suffix;
        }
        if (tag == null) {
            return from;
        }

        String newImageName = upgradedImageName(imageName, version);
        String newTag = upgradedTag(imageName, tag + tagSuffix, version);
        if (newImageName == null || newTag == null) {
            return from;
        }
        String newTagSuffix = tagSuffix;
        if (tagVariable != null) {
            if (newTag.endsWith(tagSuffix)) {
                newTag = newTag.substring(0, newTag.length() - tagSuffix.length());
            } else {
                // As `${JAVA_VERSION}-alpine-jre` of Corretto, whose suffix becomes `-alpine`
                String newVariableTag = upgradedTag(imageName, tag, version);
                if (newVariableTag == null || !newTag.startsWith(newVariableTag) ||
                    requireNonNull(from.getTag()).getContents().size() != 2) {
                    return from;
                }
                newTagSuffix = newTag.substring(newVariableTag.length());
                newTag = newVariableTag;
            }
        }

        if (wholeReference) {
            upgrades.put(requireNonNull(imageVariable), reference(newImageName, newTag));
            return from.withDigest(null);
        }
        if (tagVariable == null) {
            from = from.withTag(withText(requireNonNull(from.getTag()), newTag));
        } else {
            upgrades.put(tagVariable, newTag);
            if (!newTagSuffix.equals(tagSuffix)) {
                from = from.withTag(withText(requireNonNull(from.getTag()), newTagSuffix));
            }
        }
        if (!newImageName.equals(imageName)) {
            if (imageVariable == null) {
                from = from.withImageName(withRepository(from.getImageName(), imageName, newImageName));
            } else {
                upgrades.put(imageVariable, newImageName);
            }
        }
        return from.withDigest(null);
    }

    private static boolean containsVariable(Docker.@Nullable Argument argument) {
        if (argument == null) {
            return false;
        }
        for (Docker.ArgumentContent content : argument.getContents()) {
            if (content instanceof Docker.EnvironmentVariable) {
                return true;
            }
        }
        return false;
    }

    /// @return The text of every content of `argument`, or `null` if an environment variable
    /// reference makes it impossible to resolve statically.
    private static @Nullable String text(Docker.Argument argument) {
        StringBuilder text = new StringBuilder();
        for (Docker.ArgumentContent content : argument.getContents()) {
            if (content instanceof Docker.EnvironmentVariable) {
                return null;
            }
            if (content instanceof Docker.Literal) {
                text.append(((Docker.Literal) content).getText());
            }
        }
        return text.toString();
    }

    /// @return As [#text], but rendering environment variable references in their original
    /// `$VAR` or `${VAR}` form rather than giving up.
    private static String textWithVariables(Docker.Argument argument) {
        StringBuilder text = new StringBuilder();
        for (Docker.ArgumentContent content : argument.getContents()) {
            if (content instanceof Docker.Literal) {
                text.append(((Docker.Literal) content).getText());
            } else if (content instanceof Docker.EnvironmentVariable) {
                Docker.EnvironmentVariable env = (Docker.EnvironmentVariable) content;
                text.append(env.isBraced() ? "${" + env.getName() + "}" : "$" + env.getName());
            }
        }
        return text.toString();
    }

    private static @Nullable String soleVariable(Docker.Argument argument) {
        List<Docker.ArgumentContent> contents = argument.getContents();
        return contents.size() == 1 && contents.get(0) instanceof Docker.EnvironmentVariable ?
                ((Docker.EnvironmentVariable) contents.get(0)).getName() : null;
    }

    private static @Nullable String textAfterLeadingVariable(Docker.Argument argument) {
        StringBuilder text = new StringBuilder();
        List<Docker.ArgumentContent> contents = argument.getContents();
        for (int i = 1; i < contents.size(); i++) {
            if (!(contents.get(i) instanceof Docker.Literal)) {
                return null;
            }
            text.append(((Docker.Literal) contents.get(i)).getText());
        }
        return text.toString();
    }

    private static @Nullable String leadingVariable(Docker.Argument argument) {
        List<Docker.ArgumentContent> contents = argument.getContents();
        if (contents.isEmpty() || !(contents.get(0) instanceof Docker.EnvironmentVariable)) {
            return null;
        }
        for (int i = 1; i < contents.size(); i++) {
            if (!(contents.get(i) instanceof Docker.Literal)) {
                return null;
            }
        }
        return ((Docker.EnvironmentVariable) contents.get(0)).getName();
    }

    /// The registry and any path prefix an image is pulled through are left as written, and may hold a variable,
    /// so only the trailing repository is rewritten.
    private static Docker.Argument withRepository(Docker.Argument imageName, String from, String to) {
        int common = 0;
        while (common < from.length() && common < to.length() && from.charAt(common) == to.charAt(common)) {
            common++;
        }
        String oldPath = from.substring(common);
        String newPath = to.substring(common);
        return imageName.withContents(ListUtils.mapLast(imageName.getContents(), content -> {
            if (!(content instanceof Docker.Literal)) {
                return content;
            }
            Docker.Literal literal = (Docker.Literal) content;
            String text = literal.getText();
            return text.endsWith(oldPath) ?
                    literal.withText(text.substring(0, text.length() - oldPath.length()) + newPath) :
                    literal;
        }));
    }

    /// `rewrite-docker` leaves the quotes of an `ARG` default value inside the text of its literal
    /// rather than in the literal's quote style, so they are taken off on read and put back on write.
    /// Both are no-ops against a version that models the quotes, which keeps this working either way.
    private static String unquoted(String value) {
        char quote = value.isEmpty() ? 0 : value.charAt(0);
        return (quote == '"' || quote == '\'') && value.length() > 1 && value.charAt(value.length() - 1) == quote ?
                value.substring(1, value.length() - 1) : value;
    }

    private static String requoted(String value, String upgraded) {
        return value.equals(unquoted(value)) ? upgraded : value.charAt(0) + upgraded + value.charAt(0);
    }

    private static Docker.Argument withText(Docker.Argument argument, String text) {
        return argument.withContents(ListUtils.mapLast(argument.getContents(),
                content -> content instanceof Docker.Literal ? ((Docker.Literal) content).withText(text) : content));
    }

}
