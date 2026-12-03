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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.maven.MavenIsoVisitor;
import org.openrewrite.xml.XPathMatcher;
import org.openrewrite.xml.tree.Content;
import org.openrewrite.xml.tree.Xml;

import static java.util.Collections.emptyMap;

@EqualsAndHashCode(callSuper = false)
@Value
public class UpgradeMavenPluginJavaVersion extends Recipe {

    private static final XPathMatcher ENFORCER_RULE =
            new XPathMatcher("//plugin[artifactId='maven-enforcer-plugin']//configuration/rules/requireJavaVersion");
    private static final XPathMatcher ENFORCER_VERSION =
            new XPathMatcher("//plugin[artifactId='maven-enforcer-plugin']//configuration/rules/requireJavaVersion/version");
    private static final XPathMatcher TOOLCHAINS_VERSION =
            new XPathMatcher("//plugin[artifactId='maven-toolchains-plugin']//configuration/toolchains/jdk/version");
    private static final XPathMatcher SELECT_JDK_TOOLCHAIN_VERSION =
            new XPathMatcher("//plugin[artifactId='maven-toolchains-plugin']//configuration/version");
    private static final XPathMatcher JDK_TOOLCHAIN_VERSION =
            new XPathMatcher("//plugin//configuration/jdkToolchain/version");

    /// A message that names the newest Java version allowed, as in `JDK 8 or lower`, rather than the oldest.
    private static final Pattern UPPER_LIMIT = Pattern.compile(
            "\\b(?:or\\s+(?:lower|older|below|earlier|less)|at\\s+most|up\\s+to|no\\s+(?:more|newer|later)\\s+than|maximum|max)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final String VERSION_PROPERTIES = "VERSION_PROPERTIES";
    private static final String[] COMPILER_SETTINGS = {"release", "source", "target", "testRelease", "testSource", "testTarget"};
    /// A property that holds a feature release, as in `${jdk}` or the `${jdk}.0` of `[${jdk}.0,)`.
    private static final Pattern PROPERTY_REFERENCE = Pattern.compile("\\$\\{([^}]+)}(?:\\.0)*");
    /// A Java version such as `17`, `17.0.2`, `1.8` or `1.8.0_292`, whose first group is its feature release.
    private static final Pattern JAVA_VERSION = Pattern.compile("(?:1\\.)?(\\d{1,3})(?:[._-]\\d+)*");
    /// A Java version that is no more specific than its feature release, such as `18`, `1.9` or `18.0`.
    private static final Pattern FEATURE_RELEASE = Pattern.compile("(?:1\\.)?\\d{1,3}(?:\\.0)*");
    /// A single version range such as `[17,)`, `[17,18)` or `[17]`, as a lower bound, an optional
    /// comma followed by an upper bound, and the closing bracket.
    private static final Pattern RANGE = Pattern.compile("[\\[(]\\s*([^,\\[\\]()\\s]*)\\s*(?:(,)\\s*([^,\\[\\]()\\s]*)\\s*)?([\\])])");

    @Option(displayName = "Java version",
            description = "The Java version to upgrade to.",
            example = "25")
    Integer version;

    String displayName = "Upgrade Java version required by Maven plugins";
    String description = "Upgrade the Java version that Maven plugins select or require beside the one the compiler " +
            "targets: the `jdkToolchain` of plugins such as `maven-compiler-plugin` and `maven-surefire-plugin`, the " +
            "`jdk` toolchain that `maven-toolchains-plugin` requires or selects, and the `requireJavaVersion` rule of `maven-enforcer-plugin`. " +
            "Left behind, these make the build fail on, or keep it away from, the JDK it was just upgraded to. " +
            "A version or the lower bound of a version range is raised, as is an exclusive upper bound that would " +
            "rule out the new version, and so is a property of the same `pom.xml` that the version or an open-ended range refers to. " +
            "A `requireJavaVersion` message that names the old version alone, as in `Java 17` or `JDK 17+`, is updated to " +
            "match, while one that names several versions, as in `JDK 8 to 12`, is left for a person to reword. " +
            "Ranges that cap the Java version in any other way are left untouched, as is a `jdkToolchain` beside " +
            "a `release`, `source` or `target` that stays on an older version, such as one layer of a multi-release jar, " +
            "and versions that are already at or beyond the new version.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new MavenIsoVisitor<ExecutionContext>() {
            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                Map<String, String> propertyValues = new HashMap<>();
                Set<String> referenced = new HashSet<>();
                Set<String> referencedByOlderLayer = new HashSet<>();
                new MavenIsoVisitor<ExecutionContext>() {
                    @Override
                    public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                        if (isPropertyTag() || isProfilePropertyTag()) {
                            tag.getValue().ifPresent(value -> propertyValues.put(tag.getName(), value.trim()));
                        } else if (isJavaVersionRequirement(getCursor())) {
                            String property = tag.getValue().map(value -> referencedProperty(value.trim())).orElse(null);
                            if (property != null) {
                                (compilesForOlderJava(getCursor(), version) ? referencedByOlderLayer : referenced).add(property);
                            }
                        }
                        return super.visitTag(tag, ctx);
                    }
                }.visit(document, ctx);
                propertyValues.keySet().retainAll(referenced);
                propertyValues.keySet().removeAll(referencedByOlderLayer);
                getCursor().putMessage(VERSION_PROPERTIES, propertyValues);
                return super.visitDocument(document, ctx);
            }

            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                Xml.Tag t = super.visitTag(tag, ctx);
                if (ENFORCER_RULE.matches(getCursor())) {
                    String oldRequirement = tag.getChildValue("version").map(String::trim).orElse(null);
                    String newRequirement = t.getChildValue("version").map(String::trim).orElse(null);
                    String property = oldRequirement == null ? null : referencedProperty(oldRequirement);
                    String oldPropertyValue = property == null ? null : versionProperties().get(property);
                    if (oldPropertyValue != null) {
                        oldRequirement = oldPropertyValue;
                        newRequirement = upgrade(oldPropertyValue, version);
                    }
                    return withMessageNaming(t, oldRequirement, newRequirement);
                }
                boolean versionProperty = isVersionProperty(t);
                if (!versionProperty && !isJavaVersionRequirement(getCursor())) {
                    return t;
                }
                String upgraded = t.getValue().map(value -> upgrade(value.trim(), version)).orElse(null);
                if (upgraded == null || compilesForOlderJava(getCursor(), version)) {
                    return t;
                }
                if (versionProperty) {
                    maybeUpdateModel();
                }
                return t.withValue(upgraded);
            }

            private boolean isVersionProperty(Xml.Tag tag) {
                return (isPropertyTag() || isProfilePropertyTag()) && versionProperties().containsKey(tag.getName());
            }

            private Map<String, String> versionProperties() {
                return getCursor().getNearestMessage(VERSION_PROPERTIES, emptyMap());
            }
        };
    }

    /// The upgraded form of a Java version or version range, or `null` when there is nothing to upgrade
    /// or no way to tell what the upgraded requirement should be.
    static @Nullable String upgrade(String requirement, int version) {
        if (JAVA_VERSION.matcher(requirement).matches()) {
            return featureRelease(requirement) < version ? String.valueOf(version) : null;
        }
        Matcher range = RANGE.matcher(requirement);
        if (!range.matches() || !JAVA_VERSION.matcher(range.group(1)).matches() || featureRelease(range.group(1)) >= version) {
            return null;
        }
        StringBuilder upgraded = new StringBuilder(requirement);
        String upperBound = range.group(3);
        if (upperBound != null && !upperBound.isEmpty()) {
            if (!JAVA_VERSION.matcher(upperBound).matches()) {
                return null;
            }
            boolean exclusive = ")".equals(range.group(4));
            if (exclusive ? featureRelease(upperBound) <= version : featureRelease(upperBound) < version) {
                // The range ends before the new version: only a range of whole feature releases,
                // like `[17,18)` or `[1.8,1.9)`, says where it should end instead
                if (!exclusive || !FEATURE_RELEASE.matcher(upperBound).matches()) {
                    return null;
                }
                upgraded.replace(range.start(3), range.end(3), String.valueOf(version + 1));
            }
        }
        upgraded.replace(range.start(1), range.end(1), String.valueOf(version));
        // `(17,)` admits any Java 17 beyond its first build, where `(25,)` would turn away Java 25 itself
        upgraded.setCharAt(0, '[');
        return upgraded.toString();
    }

    private static boolean isJavaVersionRequirement(Cursor cursor) {
        return ENFORCER_VERSION.matches(cursor) ||
               TOOLCHAINS_VERSION.matches(cursor) ||
               SELECT_JDK_TOOLCHAIN_VERSION.matches(cursor) ||
               JDK_TOOLCHAIN_VERSION.matches(cursor);
    }

    /// Whether this is the `jdkToolchain` of a configuration that still names an older Java version as its
    /// `release`, `source` or `target`, as one layer of a multi-release jar does. The compiler settings that
    /// follow the upgrade have been raised by the time this recipe runs, so what remains is meant to stay.
    private static boolean compilesForOlderJava(Cursor versionCursor, int version) {
        if (!JDK_TOOLCHAIN_VERSION.matches(versionCursor)) {
            return false;
        }
        Xml.Tag configuration = versionCursor.getParentTreeCursor().getParentTreeCursor().getValue();
        for (String setting : COMPILER_SETTINGS) {
            String value = configuration.getChildValue(setting).orElse("").trim();
            if (JAVA_VERSION.matcher(value).matches() && featureRelease(value) < version) {
                return true;
            }
        }
        return false;
    }

    private static int featureRelease(String javaVersion) {
        Matcher matcher = JAVA_VERSION.matcher(javaVersion);
        return matcher.matches() ? Integer.parseInt(matcher.group(1)) : Integer.MAX_VALUE;
    }

    /// The property that is a requirement's version, as in `${jdk}`, or the lower bound of its range, as in `[${jdk},)`.
    /// A range that also has an upper bound is passed over, as raising the property alone could leave it empty.
    private static @Nullable String referencedProperty(String requirement) {
        Matcher range = RANGE.matcher(requirement);
        if (range.matches() && range.group(3) != null && !range.group(3).isEmpty()) {
            return null;
        }
        Matcher reference = PROPERTY_REFERENCE.matcher(range.matches() ? range.group(1) : requirement);
        return reference.matches() ? reference.group(1) : null;
    }

    /// Replaces the old Java version in the message of a `requireJavaVersion` rule whose version was upgraded.
    private Xml.Tag withMessageNaming(Xml.Tag rule, @Nullable String oldRequirement, @Nullable String newRequirement) {
        if (oldRequirement == null || newRequirement == null || oldRequirement.equals(newRequirement) || rule.getContent() == null) {
            return rule;
        }
        Matcher oldVersion = JAVA_VERSION.matcher(oldRequirement);
        if (!oldVersion.find()) {
            return rule;
        }
        // Not a file name such as `src/main/java17`, a patch release such as `Java 17.0.2`, one that is
        // qualified, as in `Java 8 (Update 151)`, nor one of several versions, as in `JDK 8 to 12` or
        // `Java 17, 18 or 19`, which say more than the new minimum
        Pattern named = Pattern.compile("(?<![\\w/.\\\\-])(Java|JDK)(\\s*)(?:1\\.)?" + oldVersion.group(1) +
                "\\b(?!\\.\\d|\\s*\\(|\\s*(?:,|-|to\\b|and\\b|or\\b|through\\b)\\s*\\d)", Pattern.CASE_INSENSITIVE);
        return rule.withContent(ListUtils.<Content>map(new ArrayList<>(rule.getContent()), content -> {
            if (!(content instanceof Xml.Tag) || !"message".equals(((Xml.Tag) content).getName())) {
                return content;
            }
            Xml.Tag message = (Xml.Tag) content;
            String value = message.getValue().orElse("");
            if (UPPER_LIMIT.matcher(value).find()) {
                return message;
            }
            String renamed = named.matcher(value).replaceAll("$1$2" + version);
            return renamed.equals(value) ? message : message.withValue(renamed);
        }));
    }
}
