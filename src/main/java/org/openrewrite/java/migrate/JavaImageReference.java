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

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyMap;
import static java.util.Collections.singleton;

/// Upgrades the Java version of a container image reference, as found in a Dockerfile `FROM` or the
 /// `image` of a CI configuration, independent of the file it was read from.
final class JavaImageReference {

    private static final String NEW_IMAGE = "eclipse-temurin";
    private static final Set<String> DEPRECATED_IMAGES = new HashSet<>(asList("openjdk", "adoptopenjdk"));
    private static final Set<String> CURRENT_IMAGES = new HashSet<>(asList(
            "eclipse-temurin", "amazoncorretto", "azul/zulu-openjdk",
            "bellsoft/liberica-openjdk-debian", "bellsoft/liberica-openjdk-alpine",
            "bellsoft/liberica-openjdk-centos", "bellsoft/liberica-openjdk-rocky", "ibm-semeru-runtimes", "sapmachine"
    ));
    /// BellSoft stopped building Liberica on CentOS after Java 22, and builds it on Rocky Linux, its successor, instead.
    private static final String LIBERICA_CENTOS = "bellsoft/liberica-openjdk-centos";
    private static final String LIBERICA_ROCKY = "bellsoft/liberica-openjdk-rocky";
    private static final int LAST_LIBERICA_CENTOS = 22;

    private static final Set<String> BUILD_IMAGES = new HashSet<>(asList("maven", "gradle", "cimg/openjdk"));
    /// The Microsoft Build of OpenJDK, as `mcr.microsoft.com/openjdk/jdk`, is published for long-term support
    /// releases only, and on a different set of operating systems for each.
    private static final String MICROSOFT_OPENJDK = "openjdk/jdk";
    private static final Set<String> MICROSOFT_OPENJDK_TAGS = new HashSet<>(asList(
            "8-azurelinux", "8-distroless", "8-mariner", "8-mariner-cm2",
            "11-azurelinux", "11-cbld", "11-distroless", "11-mariner", "11-mariner-cm1", "11-mariner-cm2", "11-ubuntu",
            "17-azurelinux", "17-cbld", "17-distroless", "17-mariner", "17-mariner-cm1", "17-mariner-cm2", "17-ubuntu",
            "21-azurelinux", "21-distroless", "21-mariner", "21-mariner-cm1", "21-mariner-cm2", "21-ubuntu",
            "25-azurelinux", "25-distroless", "25-mariner", "25-ubuntu"));
    /// Amazon publishes the same Corretto images to ECR Public as `amazoncorretto/amazoncorretto`, except the Alpine ones.
    private static final String CORRETTO_ON_ECR = "amazoncorretto/amazoncorretto";
    /// Beyond its last Java version a JRE gives way to the JDK, as `8-alpine-jre` becomes `25-alpine`.
    private static final Map<String, RetiredPart> CORRETTO_PARTS = retiredParts(
            new RetiredPart("jre", 8, ""),
            new RetiredPart("al2", 21, "al2023"),
            new RetiredPart("al2022", 17, "al2023"),
            new RetiredPart("native", 17, ""),
            new RetiredPart("RC", 17, ""),
            new RetiredPart("amd64", 21, ""),
            new RetiredPart("arm64", 21, ""));
    /// Distroless and Red Hat UBI images carry the Java version in their name, and are published for a few
    /// combinations of Java version and operating system release only.
    private static final Pattern DISTROLESS = Pattern.compile("distroless/java(\\d+)-debian(\\d+)");
    private static final Set<String> DISTROLESS_IMAGES = new HashSet<>(asList(
            "distroless/java11-debian10", "distroless/java11-debian11", "distroless/java17-debian11",
            "distroless/java17-debian12", "distroless/java17-debian13", "distroless/java21-debian12",
            "distroless/java21-debian13", "distroless/java25-debian13"));
    /// Distroless tags other than these name a single build of the image.
    private static final Pattern DISTROLESS_TAG = Pattern.compile(
            "(?:(?:latest|nonroot|debug|debug-nonroot)(?:-(?:amd64|arm64|ppc64le|s390x|riscv64))?)?");
    /// The newest Debian or UBI release a distroless or UBI image is looked for on.
    private static final int LAST_RELEASE_TRIED = 20;
    private static final Pattern UBI_OPENJDK = Pattern.compile("(ubi\\d+)/openjdk-(\\d+)(-runtime)?");
    private static final Set<String> UBI_OPENJDK_IMAGES = new HashSet<>(asList(
            "ubi8/openjdk-8", "ubi8/openjdk-11", "ubi8/openjdk-17", "ubi8/openjdk-21",
            "ubi9/openjdk-11", "ubi9/openjdk-17", "ubi9/openjdk-21", "ubi9/openjdk-25",
            "ubi10/openjdk-21", "ubi10/openjdk-25"));
    private static final Set<String> DOCKER_HUB = new HashSet<>(asList(
            "docker.io", "index.docker.io", "registry-1.docker.io", "registry.hub.docker.com"));
    /// Registries that host images of their own rather than mirror Docker Hub, where a namespace names an
    /// organisation, as `container-registry.oracle.com/java/openjdk` is Oracle's own build.
    private static final Set<String> HOSTING_REGISTRIES = new HashSet<>(asList(
            "gcr.io", "us.gcr.io", "eu.gcr.io", "asia.gcr.io", "ghcr.io", "quay.io", "registry.gitlab.com",
            "container-registry.oracle.com", "icr.io", "mcr.microsoft.com", "registry.access.redhat.com", "registry.redhat.io"));
    private static final Set<String> MICROSOFT_REGISTRIES = singleton("mcr.microsoft.com");
    private static final Set<String> GOOGLE_REGISTRIES = new HashSet<>(asList("gcr.io", "us.gcr.io", "eu.gcr.io", "asia.gcr.io"));
    private static final Set<String> RED_HAT_REGISTRIES = new HashSet<>(asList("registry.access.redhat.com", "registry.redhat.io"));

    /// Variants of `openjdk` and `adoptopenjdk` images that `eclipse-temurin` never published.
    private static final Set<String> UNPUBLISHED_TEMURIN_VARIANTS = new HashSet<>(asList(
            "hotspot", "openj9", "slim", "stretch", "buster", "bullseye", "bookworm", "trixie", "bionic", "xenial",
            "oracle", "oraclelinux7", "oraclelinux8", "ea"));
    private static final Map<String, RetiredPart> TEMURIN_RETIRED_PARTS = retiredParts(
            new RetiredPart("focal", 17, ""),
            new RetiredPart("centos7", 19, ""),
            new RetiredPart("ubi9", 24, "ubi10"),
            new RetiredPart("1809", 24, "ltsc2022"),
            new RetiredPart("ltsc2016", 17, "ltsc2022"));
    private static final Map<String, RetiredPart> SEMERU_PARTS = retiredParts(
            new RetiredPart("centos7", 22, ""),
            new RetiredPart("focal", 23, ""));
    /// IBM Semeru Runtimes tag its open edition images as `open-17-jre`.
    private static final String SEMERU_OPEN_EDITION = "open-";
    private static final Map<String, RetiredPart> SAPMACHINE_PARTS = retiredParts(
            new RetiredPart("focal", 24, ""),
            new RetiredPart("20.04", 24, ""));
    private static final Map<String, RetiredPart> ZULU_PARTS = retiredParts(
            new RetiredPart("distroless", 17, ""));
    private static final Map<String, RetiredPart> LIBERICA_PARTS = retiredParts(
            new RetiredPart("armv7l", 11, ""));
    private static final Map<String, RetiredPart> GRADLE_PARTS = retiredParts(
            new RetiredPart("focal", 19, ""),
            new RetiredPart("jammy", 23, ""),
            new RetiredPart("ubi9", 21, "ubi10"),
            new RetiredPart("hotspot", 0, ""),
            new RetiredPart("openj9", 0, ""),
            new RetiredPart("slim", 0, ""));
    /// The operating system releases each JDK of the `maven` images is built on, up to some Java version.
    private static final Map<String, Map<String, RetiredPart>> MAVEN_PARTS = new HashMap<>();

    static {
        MAVEN_PARTS.put("eclipse-temurin", retiredParts(
                new RetiredPart("focal", 19, ""),
                new RetiredPart("jammy", 22, "")));
        MAVEN_PARTS.put("amazoncorretto", retiredParts(
                new RetiredPart("bullseye", 20, ""),
                new RetiredPart("bookworm", 24, "")));
        // Its tags always name an Ubuntu release
        MAVEN_PARTS.put("ibm-semeru", retiredParts(
                new RetiredPart("focal", 17, "noble"),
                new RetiredPart("jammy", 23, "noble")));
        MAVEN_PARTS.put("sapmachine", emptyMap());
    }

    /// A pinned Alpine release, as Corretto's `17-alpine3.15` or Temurin's `17-jre-alpine-3.20`, is dropped.
    private static final Pattern ALPINE_RELEASE = Pattern.compile("alpine\\d+(?:\\.\\d+)*");
    private static final Pattern RELEASE_NUMBER = Pattern.compile("\\d+(?:\\.\\d+)*");
    /// The `adoptopenjdk/openjdk11` images carry the Java version in their name rather than their tag. The OpenJ9
    /// and architecture or release specific variants have no `eclipse-temurin` counterpart and are not matched.
    private static final Pattern VERSIONED_ADOPTOPENJDK = Pattern.compile("adoptopenjdk/openjdk(\\d{1,3})");
    private static final Map<String, String> ADOPTOPENJDK_VARIANTS = new HashMap<>();

    static {
        ADOPTOPENJDK_VARIANTS.put("", "");
        ADOPTOPENJDK_VARIANTS.put("latest", "");
        ADOPTOPENJDK_VARIANTS.put("jdk", "-jdk");
        ADOPTOPENJDK_VARIANTS.put("jre", "-jre");
        ADOPTOPENJDK_VARIANTS.put("alpine", "-alpine");
        ADOPTOPENJDK_VARIANTS.put("alpine-slim", "-alpine");
        ADOPTOPENJDK_VARIANTS.put("alpine-jre", "-jre-alpine");
    }

    private static final int OLDEST_VERSION = 8;
    /// The feature version, then any patch or update version as published by the various vendors, such as
    /// `.0.9_9` and `u392-b08` of Temurin, `.0.20.1-17.68` of Zulu or `.0.19-11` of Liberica, then the variant.
    private static final Pattern VERSIONED_TAG = Pattern.compile(
            "(\\d{1,3})(?:u\\d+(?:-b\\d+)?|(?:\\.\\d+)+(?:_\\d+)?(?:-\\d+(?:\\.\\d+)*)?)?(\\D.*)?");
    private static final Pattern MAVEN_TAG = Pattern.compile(
            "3((?:\\.\\d+){0,2})-(eclipse-temurin|amazoncorretto|ibm-semeru|sapmachine)-(\\d+)(.*)");
    /// The OpenJDK based Maven images are no longer published, and move to their `eclipse-temurin` based counterpart.
    private static final Pattern DEPRECATED_MAVEN_TAG = Pattern.compile("3(?:\\.\\d+){0,2}-(?:open)?jdk-(\\d+)(-.*)?");
    /// CircleCI publishes its convenience images for a feature version as `25.0`.
    private static final Pattern CIRCLECI_TAG = Pattern.compile("(\\d+)\\.\\d+(?:\\.\\d+)?(-[a-z0-9-]+)?");
    private static final Pattern GRADLE_TAG = Pattern.compile("(?:(\\d+(?:\\.\\d+){0,2})-)?jdk(\\d+)(.*)");

    /// The oldest Gradle release able to run on each Java version, as the `gradle` images run Gradle on the
    /// JDK they ship. See https://docs.gradle.org/current/userguide/compatibility.html.
    private static final Map<Integer, int[]> OLDEST_GRADLE = new HashMap<>();

    static {
        OLDEST_GRADLE.put(11, new int[]{5, 0});
        OLDEST_GRADLE.put(17, new int[]{7, 3});
        OLDEST_GRADLE.put(18, new int[]{7, 5});
        OLDEST_GRADLE.put(19, new int[]{7, 6});
        OLDEST_GRADLE.put(20, new int[]{8, 3});
        OLDEST_GRADLE.put(21, new int[]{8, 5});
        OLDEST_GRADLE.put(22, new int[]{8, 8});
        OLDEST_GRADLE.put(23, new int[]{8, 10});
        OLDEST_GRADLE.put(24, new int[]{8, 14});
        OLDEST_GRADLE.put(25, new int[]{9, 1, 0});
        OLDEST_GRADLE.put(26, new int[]{9, 4, 0});
        OLDEST_GRADLE.put(27, new int[]{9, 8, 0});
    }

    private JavaImageReference() {
    }

    /// @param reference an image reference such as `docker.io/openjdk:11-jre@sha256:...`
    /// @return the reference to an image for `version`, or `null` where `reference` names no Java image
    /// this knows to upgrade, or one already at or beyond `version`. A digest is dropped, as it pins the old image.
    static @Nullable String upgrade(String reference, int version) {
        String[] nameAndTag = splitReference(reference);
        if (nameAndTag == null) {
            int at = reference.indexOf('@');
            String name = at == -1 ? reference : reference.substring(0, at);
            if (!hasVersionInName(name, repository(name))) {
                return null;
            }
            nameAndTag = new String[]{name, ""};
        }
        String newImageName = upgradedImageName(nameAndTag[0], version);
        String newTag = upgradedTag(nameAndTag[0], nameAndTag[1], version);
        return newImageName == null || newTag == null ? null : reference(newImageName, newTag);
    }

    static String reference(String imageName, String tag) {
        return tag.isEmpty() ? imageName : imageName + ':' + tag;
    }

    static @Nullable String upgradedImageName(String imageName, int version) {
        String repository = repository(imageName);
        String registryAndPrefix = imageName.substring(0, imageName.length() - repository.length());
        if (DEPRECATED_IMAGES.contains(repository) || VERSIONED_ADOPTOPENJDK.matcher(repository).matches()) {
            return registryAndPrefix + NEW_IMAGE;
        }
        if (hasVersionInName(imageName, repository)) {
            String renamed = repositoryForVersion(repository, version);
            return renamed == null ? null : registryAndPrefix + renamed;
        }
        if (LIBERICA_CENTOS.equals(repository) && version > LAST_LIBERICA_CENTOS) {
            return registryAndPrefix + LIBERICA_ROCKY;
        }
        return CURRENT_IMAGES.contains(repository) || BUILD_IMAGES.contains(repository) ||
               isVendorImage(imageName, repository) ? imageName : null;
    }

    private static boolean hasVersionInName(String imageName, String repository) {
        return VERSIONED_ADOPTOPENJDK.matcher(repository).matches() ||
               (!MICROSOFT_OPENJDK.equals(repository) && isVendorImage(imageName, repository));
    }

    /// The images of Microsoft, Google and Red Hat are published on their own registries only, and pulled through a
    /// mirror from there. On Docker Hub, or any other registry that hosts images of its own, a namespace such as
    /// `distroless` belongs to someone else.
    private static boolean isVendorImage(String imageName, String repository) {
        Set<String> vendorRegistries = MICROSOFT_OPENJDK.equals(repository) ? MICROSOFT_REGISTRIES :
                DISTROLESS.matcher(repository).matches() ? GOOGLE_REGISTRIES :
                UBI_OPENJDK.matcher(repository).matches() ? RED_HAT_REGISTRIES : null;
        String registry = registry(imageName);
        return vendorRegistries != null && isOutsideDockerHub(imageName) &&
               (vendorRegistries.contains(registry) || !HOSTING_REGISTRIES.contains(registry));
    }

    private static boolean isOutsideDockerHub(String imageName) {
        String registry = registry(imageName);
        return registry != null && !DOCKER_HUB.contains(registry);
    }

    /// @return The distroless or UBI repository for `version` on the same operating system release as `repository`,
    /// or else the oldest later release it is published on, or `null` where none is published.
    private static @Nullable String repositoryForVersion(String repository, int version) {
        Matcher distroless = DISTROLESS.matcher(repository);
        if (distroless.matches()) {
            if (!isUpgrade(Integer.parseInt(distroless.group(1)), version)) {
                return null;
            }
            for (int debian = Integer.parseInt(distroless.group(2)); debian <= LAST_RELEASE_TRIED; debian++) {
                String renamed = "distroless/java" + version + "-debian" + debian;
                if (DISTROLESS_IMAGES.contains(renamed)) {
                    return renamed;
                }
            }
            return null;
        }
        Matcher ubi = UBI_OPENJDK.matcher(repository);
        if (ubi.matches()) {
            if (!isUpgrade(Integer.parseInt(ubi.group(2)), version)) {
                return null;
            }
            int ubiRelease = Integer.parseInt(ubi.group(1).substring("ubi".length()));
            for (int release = ubiRelease; release <= LAST_RELEASE_TRIED; release++) {
                String renamed = "ubi" + release + "/openjdk-" + version;
                if (UBI_OPENJDK_IMAGES.contains(renamed)) {
                    return renamed + (ubi.group(3) == null ? "" : ubi.group(3));
                }
            }
        }
        return null;
    }

    static @Nullable String upgradedTag(String imageName, String tag, int version) {
        String repository = repository(imageName);
        Matcher adoptOpenJdk = VERSIONED_ADOPTOPENJDK.matcher(repository);
        if (adoptOpenJdk.matches()) {
            String variant = ADOPTOPENJDK_VARIANTS.get(tag);
            return variant != null && isUpgrade(Integer.parseInt(adoptOpenJdk.group(1)), version) ?
                    version + variant : null;
        }
        if ("maven".equals(repository)) {
            return upgradedMavenTag(tag, version);
        }
        if ("gradle".equals(repository)) {
            return upgradedGradleTag(tag, version);
        }
        boolean vendorImage = isVendorImage(imageName, repository);
        if (vendorImage && DISTROLESS.matcher(repository).matches()) {
            return repositoryForVersion(repository, version) != null && DISTROLESS_TAG.matcher(tag).matches() ? tag : null;
        }
        // UBI tags name a release of the image itself, which differs between Java versions
        if (vendorImage && UBI_OPENJDK.matcher(repository).matches()) {
            return repositoryForVersion(repository, version) != null && (tag.isEmpty() || "latest".equals(tag)) ? tag : null;
        }
        if ("cimg/openjdk".equals(repository)) {
            Matcher circleCiTag = CIRCLECI_TAG.matcher(tag);
            return circleCiTag.matches() && isUpgrade(Integer.parseInt(circleCiTag.group(1)), version) ?
                    version + ".0" + (circleCiTag.group(2) == null ? "" : circleCiTag.group(2)) : null;
        }
        String edition = "ibm-semeru-runtimes".equals(repository) && tag.startsWith(SEMERU_OPEN_EDITION) ?
                SEMERU_OPEN_EDITION : "";
        Matcher matcher = VERSIONED_TAG.matcher(tag.substring(edition.length()));
        if (!matcher.matches() || !isUpgrade(Integer.parseInt(matcher.group(1)), version)) {
            return null;
        }
        String variant = publishedVariant(imageName, repository, matcher.group(2) == null ? "" : matcher.group(2), version);
        return variant == null ? null : edition + version + variant;
    }

    /// @return The published variant for `version` nearest to `variant`, or `null` where none is published.
    private static @Nullable String publishedVariant(String imageName, String repository, String variant, int version) {
        if (DEPRECATED_IMAGES.contains(repository) || NEW_IMAGE.equals(repository)) {
            return temurinVariant(variant, version);
        }
        if (isVendorImage(imageName, repository) && MICROSOFT_OPENJDK.equals(repository)) {
            return microsoftVariant(variant, version);
        }
        if ("amazoncorretto".equals(repository)) {
            return correttoVariant(variant, version, path(imageName).endsWith(CORRETTO_ON_ECR));
        }
        if ("ibm-semeru-runtimes".equals(repository)) {
            return retire(variant, version, SEMERU_PARTS);
        }
        if ("sapmachine".equals(repository)) {
            return retire(variant, version, SAPMACHINE_PARTS);
        }
        if ("azul/zulu-openjdk".equals(repository)) {
            return retire(variant, version, ZULU_PARTS);
        }
        if (repository.startsWith("bellsoft/liberica-openjdk-")) {
            // A bare number, as in `17-35`, names the build of a release
            StringBuilder published = new StringBuilder();
            for (String part : retire(variant, version, LIBERICA_PARTS).split("-")) {
                if (!part.isEmpty() && !RELEASE_NUMBER.matcher(part).matches()) {
                    published.append('-').append(part);
                }
            }
            return published.toString();
        }
        return variant;
    }

    private static @Nullable String microsoftVariant(String variant, int version) {
        if (MICROSOFT_OPENJDK_TAGS.contains(version + variant)) {
            return variant;
        }
        return variant.startsWith("-mariner") && MICROSOFT_OPENJDK_TAGS.contains(version + "-mariner") ? "-mariner" : null;
    }

    private static @Nullable String correttoVariant(String variant, int version, boolean onEcr) {
        List<String> parts = new ArrayList<>(asList(retire(variant, version, CORRETTO_PARTS).split("-")));
        parts.remove("");
        if (onEcr && parts.contains("alpine")) {
            return null;
        }
        if (!isLongTermSupport(version)) {
            parts.replaceAll(part -> "al2027".equals(part) ? "al2023" : part);
        }
        if (!parts.contains("al2")) {
            parts.remove("generic");
            if (!parts.contains("alpine")) {
                parts.remove("full");
            }
        }
        StringBuilder published = new StringBuilder();
        for (String part : new LinkedHashSet<>(parts)) {
            published.append('-').append(part);
        }
        return published.toString();
    }

    private static boolean isLongTermSupport(int version) {
        return version == 8 || version == 11 || version == 17 || (version >= 21 && (version - 21) % 4 == 0);
    }

    /// As `11-jre-hotspot` becomes `25-jre`, and `21-jre-ubi9-minimal` becomes `25-jre-ubi10-minimal`.
    private static String temurinVariant(String variant, int version) {
        if (!variant.startsWith("-")) {
            return variant;
        }
        StringBuilder supported = new StringBuilder();
        for (String part : retire(variant, version, TEMURIN_RETIRED_PARTS).split("-")) {
            if (!part.isEmpty() && !UNPUBLISHED_TEMURIN_VARIANTS.contains(part)) {
                supported.append('-').append(part);
            }
        }
        return supported.toString();
    }

    /// A part of a tag's variant, such as the `jre` of Corretto's `8-alpine-jre`, published up to a Java version only.
    private static final class RetiredPart {
        final String part;
        final int last;
        /// The part that takes its place beyond the last Java version, or empty where the part is dropped.
        final String successor;

        RetiredPart(String part, int last, String successor) {
            this.part = part;
            this.last = last;
            this.successor = successor;
        }
    }

    private static Map<String, RetiredPart> retiredParts(RetiredPart... parts) {
        Map<String, RetiredPart> byPart = new HashMap<>();
        for (RetiredPart part : parts) {
            byPart.put(part.part, part);
        }
        return byPart;
    }

    /// As Corretto's `-alpine3.15-jre` becomes `-alpine` for Java 25.
    private static String retire(String variant, int version, Map<String, RetiredPart> retired) {
        if (!variant.startsWith("-")) {
            return variant;
        }
        Set<String> published = new LinkedHashSet<>();
        String previous = "";
        for (String part : variant.substring(1).split("-")) {
            String replacement = part;
            RetiredPart retiredPart = retired.get(part);
            if (ALPINE_RELEASE.matcher(part).matches()) {
                replacement = "alpine";
            } else if ("alpine".equals(previous) && RELEASE_NUMBER.matcher(part).matches()) {
                replacement = "";
            } else if (retiredPart != null && version > retiredPart.last) {
                replacement = retiredPart.successor;
            }
            if (!replacement.isEmpty()) {
                published.add(replacement);
            }
            previous = part;
        }
        StringBuilder result = new StringBuilder();
        for (String part : published) {
            result.append('-').append(part);
        }
        return result.toString();
    }

    private static @Nullable String upgradedMavenTag(String tag, int version) {
        Matcher mavenTag = MAVEN_TAG.matcher(tag);
        if (mavenTag.matches()) {
            // Old Maven releases are not rebuilt with newer JDKs, so a pinned one moves to the maintained 3.9 line
            String maven = mavenTag.group(1).isEmpty() ? "3" : "3.9";
            String jdk = mavenTag.group(2);
            return isUpgrade(Integer.parseInt(mavenTag.group(3)), version) ?
                    maven + '-' + jdk + '-' + version + retire(mavenTag.group(4), version, MAVEN_PARTS.get(jdk)) : null;
        }
        Matcher deprecatedTag = DEPRECATED_MAVEN_TAG.matcher(tag);
        if (!deprecatedTag.matches() || !isUpgrade(Integer.parseInt(deprecatedTag.group(1)), version)) {
            return null;
        }
        String variant = deprecatedTag.group(2) == null ? "" : deprecatedTag.group(2);
        if (asList(variant.split("-")).contains("onbuild")) {
            return null;
        }
        return "3.9-eclipse-temurin-" + version + (asList(variant.split("-")).contains("alpine") ? "-alpine" : "");
    }

    private static @Nullable String upgradedGradleTag(String tag, int version) {
        Matcher gradleTag = GRADLE_TAG.matcher(tag);
        int[] oldestGradle = OLDEST_GRADLE.get(version);
        if (!gradleTag.matches() || oldestGradle == null || !isUpgrade(Integer.parseInt(gradleTag.group(2)), version)) {
            return null;
        }
        String gradleVersion = gradleTag.group(1);
        String newGradleVersion = gradleVersion == null ? "" : atLeast(gradleVersion, oldestGradle) + '-';
        return newGradleVersion + "jdk" + version + retire(gradleTag.group(3), version, GRADLE_PARTS);
    }

    /// @return `gradleVersion` if each release it may resolve to runs on the Java version `oldest` is the
    /// oldest Gradle for, else `oldest` written to the same precision, so that `8-jdk17` moves to `9-jdk25`.
    private static String atLeast(String gradleVersion, int[] oldest) {
        String[] parts = gradleVersion.split("\\.");
        StringJoiner oldestAtSamePrecision = new StringJoiner(".");
        for (int i = 0; i < parts.length; i++) {
            oldestAtSamePrecision.add(String.valueOf(i < oldest.length ? oldest[i] : 0));
        }
        for (int i = 0; i < parts.length; i++) {
            int difference = Integer.parseInt(parts[i]) - (i < oldest.length ? oldest[i] : 0);
            if (difference != 0) {
                return difference > 0 ? gradleVersion : oldestAtSamePrecision.toString();
            }
        }
        return gradleVersion;
    }

    private static boolean isUpgrade(int currentVersion, int version) {
        return OLDEST_VERSION <= currentVersion && currentVersion < version;
    }

    /// @return The registry `imageName` is pulled from, or `null` where it names no registry.
    /// A variable reference is left in the component that holds it, so `${REGISTRY}/app` is
    /// pulled from `${REGISTRY}`.
    static @Nullable String registry(String imageName) {
        int slash = imageName.indexOf('/');
        return slash >= 0 && isRegistry(imageName.substring(0, slash)) ? imageName.substring(0, slash) : null;
    }

    /// @return The path of `imageName` within its registry, as `library/ubuntu` of
    /// `docker.io/library/ubuntu`.
    static String path(String imageName) {
        String registry = registry(imageName);
        return registry == null ? imageName : imageName.substring(registry.length() + 1);
    }

    /// @return The repository `imageName` names on Docker Hub, without the `library/` namespace Docker Hub keeps its
    /// official images in. Behind any registry other than Docker Hub, a known Java image is recognised as the last one
    /// or two components of the path, so that `artifactory.example.com/docker-remote/library/openjdk`, pulled through
    /// a mirror or proxy, names `openjdk`. On Docker Hub itself, and on registries that host images of their own, a
    /// leading namespace is an organisation, so `myorg/eclipse-temurin` is not the official image.
    private static String repository(String imageName) {
        String path = path(imageName);
        if (isOutsideDockerHub(imageName) && !HOSTING_REGISTRIES.contains(registry(imageName))) {
            String mirrored = mirroredRepository(path);
            if (mirrored != null) {
                return mirrored;
            }
        }
        return path.startsWith("library/") ? path.substring("library/".length()) : path;
    }

    private static @Nullable String mirroredRepository(String path) {
        String[] components = path.split("/", -1);
        if (asList(components).contains("")) {
            return null;
        }
        int last = components.length - 1;
        if (last >= 1 && isKnownRepository(components[last - 1] + '/' + components[last])) {
            return components[last - 1] + '/' + components[last];
        }
        return isKnownRepository(components[last]) ? components[last] : null;
    }

    private static boolean isKnownRepository(String repository) {
        return DEPRECATED_IMAGES.contains(repository) || CURRENT_IMAGES.contains(repository) ||
               BUILD_IMAGES.contains(repository) || MICROSOFT_OPENJDK.equals(repository) ||
               VERSIONED_ADOPTOPENJDK.matcher(repository).matches() || DISTROLESS.matcher(repository).matches() ||
               UBI_OPENJDK.matcher(repository).matches();
    }

    /// Registry-ness cannot be told from the syntax: `mcr.microsoft.com/windows/servercore` names a
    /// registry, while `redhat/ubi9-minimal` names an organisation on Docker Hub. This is the rule
    /// Docker itself settles that by; the last clause holds because a path component may not carry
    /// an uppercase character.
    private static boolean isRegistry(String component) {
        return component.indexOf('.') >= 0 ||
                component.indexOf(':') >= 0 ||
                "localhost".equals(component) ||
                !component.equals(component.toLowerCase(Locale.ROOT));
    }

    /// @return The image name and tag of `reference`, without any digest, or `null` where it has no tag.
    static String @Nullable [] splitReference(String reference) {
        int at = reference.indexOf('@');
        String withoutDigest = at == -1 ? reference : reference.substring(0, at);
        int colon = withoutDigest.indexOf(':', withoutDigest.lastIndexOf('/') + 1);
        if (colon == -1) {
            return null;
        }
        return new String[]{withoutDigest.substring(0, colon), withoutDigest.substring(colon + 1)};
    }
}
