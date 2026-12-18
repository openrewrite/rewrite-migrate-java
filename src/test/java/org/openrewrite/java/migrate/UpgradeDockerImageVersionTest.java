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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.docker.Assertions.docker;

class UpgradeDockerImageVersionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeDockerImageVersion(25));
    }

    @DocumentExample
    @Test
    void upgradeMavenBuilderJavaVersion() {
        rewriteRun(
          docker(
            "FROM maven:3.9.9-eclipse-temurin-23 AS builder",
            "FROM maven:3.9-eclipse-temurin-25 AS builder"
          )
        );
    }

    @CsvSource({
      // Deprecated images migrate to eclipse-temurin
      "openjdk, 8, eclipse-temurin, 17, 17",
      "openjdk, 11, eclipse-temurin, 17, 17",
      "adoptopenjdk, 8, eclipse-temurin, 17, 17",
      "adoptopenjdk, 11, eclipse-temurin, 17, 17",
      // Deprecated images preserve common suffixes when migrating
      "openjdk, 11-jdk, eclipse-temurin, 17-jdk, 17",
      "openjdk, 11-jdk-alpine, eclipse-temurin, 17-jdk-alpine, 17",
      "adoptopenjdk, 8-jre, eclipse-temurin, 17-jre, 17",
      // Current images update tag only
      "eclipse-temurin, 8, eclipse-temurin, 17, 17",
      "eclipse-temurin, 11, eclipse-temurin, 17, 17",
      "amazoncorretto, 8, amazoncorretto, 17, 17",
      "amazoncorretto, 11, amazoncorretto, 17, 17",
      // Current images preserve common suffixes
      "eclipse-temurin, 11-jdk, eclipse-temurin, 17-jdk, 17",
      "eclipse-temurin, 11-jre, eclipse-temurin, 17-jre, 17",
      "eclipse-temurin, 11-jdk-alpine, eclipse-temurin, 17-jdk-alpine, 17",
      "eclipse-temurin, 11-jre-alpine, eclipse-temurin, 17-jre-alpine, 17",
      "eclipse-temurin, 11-jdk-jammy, eclipse-temurin, 17-jdk-jammy, 17",
      "eclipse-temurin, 11-jdk-focal, eclipse-temurin, 17-jdk-focal, 17",
      "amazoncorretto, 11-alpine, amazoncorretto, 17-alpine, 17",
      "azul/zulu-openjdk, 11-jdk, azul/zulu-openjdk, 17-jdk, 17",
      // Arbitrary suffix preserved via $1 capture (previously lost through wildcard fallback)
      "openjdk, 11-jdk-custom-suffix, eclipse-temurin, 17-jdk-custom-suffix, 17",
      "eclipse-temurin, 11-jdk-custom-suffix, eclipse-temurin, 17-jdk-custom-suffix, 17",
      // Variants that eclipse-temurin never published, or no longer publishes, are dropped so that the tag exists
      "adoptopenjdk, 11-jre-hotspot, eclipse-temurin, 25-jre, 25",
      "openjdk, 11-jre-slim-stretch, eclipse-temurin, 25-jre, 25",
      "openjdk, 17-jdk-slim-buster, eclipse-temurin, 25-jdk, 25",
      "openjdk, 8-jre-slim, eclipse-temurin, 25-jre, 25",
      "openjdk, 17-slim, eclipse-temurin, 25, 25",
      "openjdk, 17-alpine, eclipse-temurin, 25-alpine, 25",
      "eclipse-temurin, 17-jre-focal, eclipse-temurin, 25-jre, 25",
      "eclipse-temurin, 11-jre-focal, eclipse-temurin, 17-jre-focal, 17",
      // The adoptopenjdk/openjdkN images carry their Java version in the name rather than the tag
      "adoptopenjdk/openjdk11, alpine-jre, eclipse-temurin, 25-jre-alpine, 25",
      "adoptopenjdk/openjdk11, alpine-slim, eclipse-temurin, 25-alpine, 25",
      "adoptopenjdk/openjdk8, alpine, eclipse-temurin, 25-alpine, 25",
      "adoptopenjdk/openjdk11, jre, eclipse-temurin, 25-jre, 25",
      "adoptopenjdk/openjdk8, latest, eclipse-temurin, 25, 25",
      // A pinned patch or update version is dropped, as it is not published for the new version
      "eclipse-temurin, 17.0.9_9-jdk, eclipse-temurin, 25-jdk, 25",
      "eclipse-temurin, 17.0.20.1_1-jre-alpine, eclipse-temurin, 25-jre-alpine, 25",
      "eclipse-temurin, 8u504-b01-jre, eclipse-temurin, 25-jre, 25",
      "openjdk, 8u342-jre, eclipse-temurin, 25-jre, 25",
      "openjdk, 11.0.16, eclipse-temurin, 25, 25",
      "amazoncorretto, 17.0.9, amazoncorretto, 25, 25",
      "amazoncorretto, 17.0.21-al2023, amazoncorretto, 25-al2023, 25",
      // Amazon Linux 2 images are published up to Java 21
      "amazoncorretto, 17-al2-jdk, amazoncorretto, 21-al2-jdk, 21",
      // Corretto publishes JRE images for Java 8 only, so the JDK image on the same operating system takes their place
      "amazoncorretto, 8-alpine-jre, amazoncorretto, 25-alpine, 25",
      "amazoncorretto, 8-alpine-jre, amazoncorretto, 21-alpine, 21",
      "amazoncorretto, 8-alpine-jre, amazoncorretto, 11-alpine, 11",
      "amazoncorretto, 8u392-alpine-jre, amazoncorretto, 25-alpine, 25",
      "amazoncorretto, 8-jre, amazoncorretto, 25, 25",
      "amazoncorretto, 8-jre, amazoncorretto, 11, 11",
      "amazoncorretto, 8-al2023-jre, amazoncorretto, 25-al2023, 25",
      "amazoncorretto, 8-al2027-jre, amazoncorretto, 25-al2027, 25",
      "amazoncorretto, 8-al2-native-jre, amazoncorretto, 25-al2023, 25",
      "amazoncorretto, 8-al2-native-jre, amazoncorretto, 21-al2, 21",
      // Beyond Java 21, Amazon Linux 2 gives way to Amazon Linux 2023, without its generic and full variants
      "amazoncorretto, 17-al2-jdk, amazoncorretto, 25-al2023-jdk, 25",
      "amazoncorretto, 17-al2, amazoncorretto, 25-al2023, 25",
      "amazoncorretto, 11-al2-full, amazoncorretto, 25-al2023, 25",
      "amazoncorretto, 17-al2-generic-jdk, amazoncorretto, 25-al2023-jdk, 25",
      "amazoncorretto, 17-al2-generic, amazoncorretto, 21-al2-generic, 21",
      "amazoncorretto, 17-al2-native-jdk, amazoncorretto, 21-al2-jdk, 21",
      "amazoncorretto, 17-al2022-jdk, amazoncorretto, 25-al2023-jdk, 25",
      "amazoncorretto, 17-al2023-RC-headless, amazoncorretto, 25-al2023-headless, 25",
      "amazoncorretto, 20-al2023-generic, amazoncorretto, 21-al2023, 21",
      // Amazon Linux 2027 images are published for long-term support releases only
      "amazoncorretto, 21-al2027, amazoncorretto, 26-al2023, 26",
      "amazoncorretto, 21-al2027-jdk, amazoncorretto, 25-al2027-jdk, 25",
      // Alpine images keep their full and JDK variants, but not a pinned Alpine release
      "amazoncorretto, 17-alpine-full, amazoncorretto, 25-alpine-full, 25",
      "amazoncorretto, 17-alpine-jdk, amazoncorretto, 25-alpine-jdk, 25",
      "amazoncorretto, 17-alpine3.15, amazoncorretto, 25-alpine, 25",
      "amazoncorretto, 8-alpine3.15-jre, amazoncorretto, 25-alpine, 25",
      "amazoncorretto, 17-alpine3.18-full, amazoncorretto, 25-alpine-full, 25",
      "amazoncorretto, 17-headless, amazoncorretto, 25-headless, 25",
      // Operating system releases Temurin stopped building on move to their successor, or to the default Ubuntu image
      "eclipse-temurin, 21-jre-ubi9-minimal, eclipse-temurin, 25-jre-ubi10-minimal, 25",
      "eclipse-temurin, 17-ubi9-minimal, eclipse-temurin, 21-ubi9-minimal, 21",
      "eclipse-temurin, 17-jdk-centos7, eclipse-temurin, 25-jdk, 25",
      "eclipse-temurin, 21-jdk-windowsservercore-1809, eclipse-temurin, 25-jdk-windowsservercore-ltsc2022, 25",
      "eclipse-temurin, 21-jre-nanoserver-1809, eclipse-temurin, 25-jre-nanoserver-ltsc2022, 25",
      "eclipse-temurin, 17-windowsservercore-ltsc2016, eclipse-temurin, 25-windowsservercore-ltsc2022, 25",
      "eclipse-temurin, 17-jre-alpine-3.20, eclipse-temurin, 25-jre-alpine, 25",
      "eclipse-temurin, 17-jre-jammy, eclipse-temurin, 25-jre-jammy, 25",
      "openjdk, 8-jdk-alpine3.9, eclipse-temurin, 25-jdk-alpine, 25",
      "openjdk, 11-jdk-oraclelinux8, eclipse-temurin, 25-jdk, 25",
      "openjdk, 11-windowsservercore-1809, eclipse-temurin, 25-windowsservercore-ltsc2022, 25",
      "adoptopenjdk, 11-jre-openj9, eclipse-temurin, 25-jre, 25",
      // IBM Semeru Runtimes, tagged by edition
      "ibm-semeru-runtimes, open-17-jre-focal, ibm-semeru-runtimes, open-25-jre, 25",
      "ibm-semeru-runtimes, open-11-jdk-centos7, ibm-semeru-runtimes, open-25-jdk, 25",
      "ibm-semeru-runtimes, open-17-jre-jammy, ibm-semeru-runtimes, open-25-jre-jammy, 25",
      "ibm-semeru-runtimes, open-8u392-b08-jre, ibm-semeru-runtimes, open-25-jre, 25",
      "ibm-semeru-runtimes, open-17-jdk-focal, ibm-semeru-runtimes, open-21-jdk-focal, 21",
      // SapMachine stopped building on Ubuntu 20.04, and keeps no pinned Alpine release
      "sapmachine, 17-jre-ubuntu-focal, sapmachine, 25-jre-ubuntu, 25",
      "sapmachine, 21-jdk-headless-ubuntu-20.04, sapmachine, 25-jdk-headless-ubuntu, 25",
      "sapmachine, 17-jre-ubuntu-jammy, sapmachine, 25-jre-ubuntu-jammy, 25",
      "sapmachine, 21-jre-alpine-3.21, sapmachine, 25-jre-alpine, 25",
      // Zulu publishes distroless images for Java 17 only
      "azul/zulu-openjdk, 17-distroless, azul/zulu-openjdk, 25, 25",
      "azul/zulu-openjdk, 17-jre-headless, azul/zulu-openjdk, 25-jre-headless, 25",
      // Liberica moves from CentOS to Rocky Linux, and drops a build number and the 32-bit ARM images
      "bellsoft/liberica-openjdk-centos, 17, bellsoft/liberica-openjdk-rocky, 25, 25",
      "bellsoft/liberica-openjdk-centos, 17-cds, bellsoft/liberica-openjdk-centos, 21-cds, 21",
      "bellsoft/liberica-openjdk-debian, 17-35, bellsoft/liberica-openjdk-debian, 25, 25",
      "bellsoft/liberica-openjdk-alpine, 11-armv7l, bellsoft/liberica-openjdk-alpine, 25, 25",
      "azul/zulu-openjdk, 17.0.20.1-17.68-jre, azul/zulu-openjdk, 25-jre, 25",
      "bellsoft/liberica-openjdk-debian, 17.0.20.1-1-cds, bellsoft/liberica-openjdk-debian, 25-cds, 25",
      "bellsoft/liberica-openjdk-debian, 17.0.19-11, bellsoft/liberica-openjdk-debian, 25, 25",
      "sapmachine, 17.0.21.0.2-jre, sapmachine, 25-jre, 25",
      // Build images move to a published tag for the new Java version
      "maven, 3-jdk-8, maven, 3.9-eclipse-temurin-25, 25",
      "maven, 3-eclipse-temurin-17, maven, 3-eclipse-temurin-25, 25",
      "maven, 3.8.6-eclipse-temurin-17-alpine, maven, 3.9-eclipse-temurin-25-alpine, 25",
      "maven, 3-amazoncorretto-17-debian, maven, 3-amazoncorretto-25-debian, 25",
      "gradle, 8-jdk17, gradle, 8-jdk21, 21",
      "gradle, 8-jdk17, gradle, 9-jdk25, 25",
      // Build images keep their operating system, without a release that is not published for the new Java version
      "maven, 3-eclipse-temurin-17-focal, maven, 3-eclipse-temurin-25, 25",
      "maven, 3.9-eclipse-temurin-21-jammy, maven, 3.9-eclipse-temurin-25, 25",
      "maven, 3-eclipse-temurin-17-noble, maven, 3-eclipse-temurin-25-noble, 25",
      "maven, 3-amazoncorretto-17-debian-bullseye, maven, 3-amazoncorretto-25-debian, 25",
      "maven, 3-amazoncorretto-21-debian-bookworm, maven, 3-amazoncorretto-25-debian, 25",
      "maven, 3-amazoncorretto-21-debian-trixie, maven, 3-amazoncorretto-25-debian-trixie, 25",
      "maven, 3-ibm-semeru-17-focal, maven, 3-ibm-semeru-25-noble, 25",
      "maven, 3-ibm-semeru-21-jammy, maven, 3-ibm-semeru-25-noble, 25",
      "maven, 3-sapmachine-17, maven, 3-sapmachine-25, 25",
      "maven, 3-jdk-8-alpine, maven, 3.9-eclipse-temurin-25-alpine, 25",
      "maven, 3-openjdk-17-slim, maven, 3.9-eclipse-temurin-25, 25",
      "gradle, jdk17-focal, gradle, jdk25, 25",
      "gradle, 8-jdk21-jammy, gradle, 9-jdk25, 25",
      "gradle, jdk21-graal-jammy, gradle, jdk25-graal, 25",
      "gradle, jdk21-ubi9, gradle, jdk25-ubi10, 25",
      "gradle, jdk11-hotspot, gradle, jdk25, 25",
      "gradle, jdk17-corretto-al2023, gradle, jdk25-corretto-al2023, 25",
      "gradle, jdk17-ubi-minimal, gradle, jdk25-ubi-minimal, 25",
    })
    @ParameterizedTest
    void upgradeDockerImage(String fromImage, String fromTag, String toImage, String toTag, int targetVersion) {
        rewriteRun(
          spec -> spec.recipe(new UpgradeDockerImageVersion(targetVersion)),
          docker(
            "FROM %s:%s".formatted(fromImage, fromTag),
            "FROM %s:%s".formatted(toImage, toTag)
          )
        );
    }

    @CsvSource({
      // The argument holds the bare version
      "java_version=17, eclipse-temurin:${java_version}, java_version=25, eclipse-temurin:${java_version}",
      "java_version=17, eclipse-temurin:$java_version, java_version=25, eclipse-temurin:$java_version",
      "JAVA_VERSION=11, eclipse-temurin:${JAVA_VERSION}-jre, JAVA_VERSION=25, eclipse-temurin:${JAVA_VERSION}-jre",
      "JAVA_VERSION=8, amazoncorretto:${JAVA_VERSION}-alpine, JAVA_VERSION=25, amazoncorretto:${JAVA_VERSION}-alpine",
      // The suffix that follows the argument moves to the variant published for the new version
      "JAVA_VERSION=8, amazoncorretto:${JAVA_VERSION}-alpine-jre, JAVA_VERSION=25, amazoncorretto:${JAVA_VERSION}-alpine",
      "JAVA_VERSION=8, amazoncorretto:$JAVA_VERSION-jre, JAVA_VERSION=25, amazoncorretto:$JAVA_VERSION",
      "JAVA_VERSION=11, openjdk:${JAVA_VERSION}-jre-slim, JAVA_VERSION=25, eclipse-temurin:${JAVA_VERSION}-jre",
      "IMAGE_TAG=8-alpine-jre, amazoncorretto:${IMAGE_TAG}, IMAGE_TAG=25-alpine, amazoncorretto:${IMAGE_TAG}",
      "BASE_IMAGE=amazoncorretto:8-alpine-jre, ${BASE_IMAGE}, BASE_IMAGE=amazoncorretto:25-alpine, ${BASE_IMAGE}",
      // The argument holds the version and a suffix
      "IMAGE_TAG=11-jre-alpine, eclipse-temurin:${IMAGE_TAG}, IMAGE_TAG=25-jre-alpine, eclipse-temurin:${IMAGE_TAG}",
      // The argument holds a pinned patch version
      "JAVA_VERSION=17.0.9_9, eclipse-temurin:${JAVA_VERSION}-jdk, JAVA_VERSION=25, eclipse-temurin:${JAVA_VERSION}-jdk",
      "IMAGE_TAG=17.0.9_9-jdk, eclipse-temurin:${IMAGE_TAG}, IMAGE_TAG=25-jdk, eclipse-temurin:${IMAGE_TAG}",
      "BASE_IMAGE=openjdk:8u342-jre, ${BASE_IMAGE}, BASE_IMAGE=eclipse-temurin:25-jre, ${BASE_IMAGE}",
      // The argument holds the whole image reference
      "BASE_IMAGE=eclipse-temurin:11-jre, ${BASE_IMAGE}, BASE_IMAGE=eclipse-temurin:25-jre, ${BASE_IMAGE}",
      "BASE_IMAGE=openjdk:11-jre, ${BASE_IMAGE}, BASE_IMAGE=eclipse-temurin:25-jre, ${BASE_IMAGE}",
      "BASE_IMAGE=eclipse-temurin:11-jre@sha256:1234567890abcdef, ${BASE_IMAGE}, BASE_IMAGE=eclipse-temurin:25-jre, ${BASE_IMAGE}",
      // The argument holds the image name only
      "BASE_IMAGE=eclipse-temurin, ${BASE_IMAGE}:11-jre, BASE_IMAGE=eclipse-temurin, ${BASE_IMAGE}:25-jre",
      "BASE_IMAGE=openjdk, ${BASE_IMAGE}:11-jre, BASE_IMAGE=eclipse-temurin, ${BASE_IMAGE}:25-jre",
      // A quoted default value keeps its quotes
      "JAVA_VERSION=\"11\", eclipse-temurin:${JAVA_VERSION}, JAVA_VERSION=\"25\", eclipse-temurin:${JAVA_VERSION}",
      "IMAGE_TAG=\"11-jre\", eclipse-temurin:${IMAGE_TAG}, IMAGE_TAG=\"25-jre\", eclipse-temurin:${IMAGE_TAG}",
      "BASE_IMAGE=\"openjdk:11-jre\", ${BASE_IMAGE}, BASE_IMAGE=\"eclipse-temurin:25-jre\", ${BASE_IMAGE}",
    })
    @ParameterizedTest
    void upgradeArgumentDefaultValue(String beforeArg, String beforeFrom, String afterArg, String afterFrom) {
        rewriteRun(
          docker(
            """
              ARG %s
              FROM %s
              """.formatted(beforeArg, beforeFrom),
            """
              ARG %s
              FROM %s
              """.formatted(afterArg, afterFrom)
          )
        );
    }

    @Test
    void leaveTagOfTwoArgumentsAlone() {
        rewriteRun(
          docker(
            """
              ARG JAVA_VERSION=8
              ARG FLAVOR=alpine-jre
              FROM amazoncorretto:${JAVA_VERSION}-${FLAVOR}
              """
          )
        );
    }

    @Test
    void upgradeSingleQuotedArgumentDefaultValue() {
        rewriteRun(
          docker(
            """
              ARG IMAGE_TAG='11-jre'
              FROM eclipse-temurin:${IMAGE_TAG}
              """,
            """
              ARG IMAGE_TAG='25-jre'
              FROM eclipse-temurin:${IMAGE_TAG}
              """
          )
        );
    }

    @Test
    void upgradeDeprecatedImageNameAlongsideArgumentDefaultValue() {
        rewriteRun(
          docker(
            """
              ARG JAVA_VERSION=11
              FROM openjdk:${JAVA_VERSION}-jre
              """,
            """
              ARG JAVA_VERSION=25
              FROM eclipse-temurin:${JAVA_VERSION}-jre
              """
          )
        );
    }

    @Test
    void upgradeArgumentDefaultValueSharedByStages() {
        rewriteRun(
          docker(
            """
              ARG JAVA_VERSION=11
              FROM eclipse-temurin:${JAVA_VERSION}-jdk AS builder
              FROM eclipse-temurin:${JAVA_VERSION}-jre
              """,
            """
              ARG JAVA_VERSION=25
              FROM eclipse-temurin:${JAVA_VERSION}-jdk AS builder
              FROM eclipse-temurin:${JAVA_VERSION}-jre
              """
          )
        );
    }

    @Test
    void dropDigestPinWhenUpgradingArgumentDefaultValue() {
        rewriteRun(
          docker(
            """
              ARG JAVA_VERSION=11
              FROM eclipse-temurin:${JAVA_VERSION}-jre@sha256:1234567890abcdef
              """,
            """
              ARG JAVA_VERSION=25
              FROM eclipse-temurin:${JAVA_VERSION}-jre
              """
          )
        );
    }

    @Test
    void dropDigestPinWhenUpgradingArgumentHoldingWholeReference() {
        rewriteRun(
          docker(
            """
              ARG BASE_IMAGE=eclipse-temurin:11-jre
              FROM ${BASE_IMAGE}@sha256:1234567890abcdef
              """,
            """
              ARG BASE_IMAGE=eclipse-temurin:25-jre
              FROM ${BASE_IMAGE}
              """
          )
        );
    }

    @Test
    void upgradeArgumentHoldingAnUntaggedImageWithTheVersionInItsName() {
        rewriteRun(
          docker(
            """
              ARG BASE_IMAGE=gcr.io/distroless/java21-debian13
              FROM ${BASE_IMAGE}@sha256:1234567890abcdef
              """,
            """
              ARG BASE_IMAGE=gcr.io/distroless/java25-debian13
              FROM ${BASE_IMAGE}
              """
          )
        );
    }

    @Test
    void upgradeArgumentSharedWithAnImageWeDoNotUpgrade() {
        rewriteRun(
          docker(
            """
              ARG VERSION=11
              FROM eclipse-temurin:${VERSION} AS build
              FROM node:${VERSION}
              """,
            """
              ARG VERSION=25
              FROM eclipse-temurin:${VERSION} AS build
              FROM node:${VERSION}
              """
          )
        );
    }

    @Test
    void dropDigestPinWhenUpgradingASharedArgument() {
        rewriteRun(
          docker(
            """
              ARG VERSION=11
              FROM eclipse-temurin:${VERSION}@sha256:1234567890abcdef AS build
              FROM node:${VERSION}
              """,
            """
              ARG VERSION=25
              FROM eclipse-temurin:${VERSION} AS build
              FROM node:${VERSION}
              """
          )
        );
    }

    @Test
    void upgradeDeprecatedImageAlongsideASharedArgument() {
        rewriteRun(
          docker(
            """
              ARG VERSION=11
              FROM openjdk:${VERSION} AS build
              FROM node:${VERSION}
              """,
            """
              ARG VERSION=25
              FROM eclipse-temurin:${VERSION} AS build
              FROM node:${VERSION}
              """
          )
        );
    }

    @Test
    void upgradeImageAndVersionArgumentsSharedWithAnotherImage() {
        rewriteRun(
          docker(
            """
              ARG IMAGE=openjdk
              ARG VERSION=11
              FROM ${IMAGE}:${VERSION} AS build
              FROM node:${VERSION}
              """,
            """
              ARG IMAGE=eclipse-temurin
              ARG VERSION=25
              FROM ${IMAGE}:${VERSION} AS build
              FROM node:${VERSION}
              """
          )
        );
    }

    @Test
    void upgradeImageArgumentSharedWithAnUntaggedImage() {
        rewriteRun(
          docker(
            """
              ARG BASE=openjdk
              FROM ${BASE}:11-jre AS build
              FROM ${BASE}
              """,
            """
              ARG BASE=eclipse-temurin
              FROM ${BASE}:25-jre AS build
              FROM ${BASE}
              """
          )
        );
    }

    @Test
    void upgradeImageArgumentSharedWithAnImageStuckOnItsTag() {
        rewriteRun(
          docker(
            """
              ARG BASE=openjdk
              FROM ${BASE}:11-jre AS build
              FROM ${BASE}:latest
              """,
            """
              ARG BASE=eclipse-temurin
              FROM ${BASE}:25-jre AS build
              FROM ${BASE}:latest
              """
          )
        );
    }

    @CsvSource({
      "FROM openjdk:11-jre@sha256:1234567890abcdef, FROM eclipse-temurin:25-jre",
      "FROM eclipse-temurin:11-jre@sha256:1234567890abcdef, FROM eclipse-temurin:25-jre",
    })
    @ParameterizedTest
    void dropStaleDigestPin(String before, String after) {
        rewriteRun(
          docker(before, after)
        );
    }

    @Test
    void changeLiteralImageAlongsideVariableImage() {
        rewriteRun(
          docker(
            """
              ARG IMAGE_TAG
              FROM eclipse-temurin:${IMAGE_TAG} AS builder
              FROM eclipse-temurin:11-jre
              """,
            """
              ARG IMAGE_TAG
              FROM eclipse-temurin:${IMAGE_TAG} AS builder
              FROM eclipse-temurin:25-jre
              """
          )
        );
    }

    @Test
    void upgradeOnlyTheArgumentDeclarationHoldingTheDefault() {
        rewriteRun(
          docker(
            """
              ARG JAVA_VERSION
              ARG JAVA_VERSION=11
              FROM eclipse-temurin:${JAVA_VERSION}
              """,
            """
              ARG JAVA_VERSION
              ARG JAVA_VERSION=25
              FROM eclipse-temurin:${JAVA_VERSION}
              """
          )
        );
    }

    @CsvSource({
      // A registry the FROM spells out
      "docker.io/eclipse-temurin:11-jre, docker.io/eclipse-temurin:25-jre",
      "docker.io/openjdk:11-jre, docker.io/eclipse-temurin:25-jre",
      // Docker Hub keeps its official images in the library namespace
      "docker.io/library/openjdk:11-jre, docker.io/library/eclipse-temurin:25-jre",
      "library/eclipse-temurin:11-jre, library/eclipse-temurin:25-jre",
      "myregistry:5000/openjdk:11-jre, myregistry:5000/eclipse-temurin:25-jre",
      "localhost/eclipse-temurin:11-jre, localhost/eclipse-temurin:25-jre",
      // A repository name may not be uppercase, so an uppercase segment can only be a registry
      "MyRegistry/openjdk:11-jre, MyRegistry/eclipse-temurin:25-jre",
      // A registry the FROM builds from an argument
      "${REGISTRY}/eclipse-temurin:11-jre, ${REGISTRY}/eclipse-temurin:25-jre",
      "${REGISTRY}/openjdk:11-jre, ${REGISTRY}/eclipse-temurin:25-jre",
      "${REGISTRY}/azul/zulu-openjdk:11-jdk, ${REGISTRY}/azul/zulu-openjdk:25-jdk",
      // An image pulled through a mirror or proxy, behind any number of path components
      "artifactory.example.com/docker-remote/eclipse-temurin:17, artifactory.example.com/docker-remote/eclipse-temurin:25",
      "harbor.example.com/dockerhub-proxy/library/openjdk:11-jre, harbor.example.com/dockerhub-proxy/library/eclipse-temurin:25-jre",
      "nexus.example.com:8443/docker-group/amazoncorretto:17-alpine, nexus.example.com:8443/docker-group/amazoncorretto:25-alpine",
      "artifactory.example.com/docker/hub/azul/zulu-openjdk:17, artifactory.example.com/docker/hub/azul/zulu-openjdk:25",
      "artifactory.example.com/docker-remote/adoptopenjdk/openjdk11:jre, artifactory.example.com/docker-remote/eclipse-temurin:25-jre",
      "123456789012.dkr.ecr.eu-west-1.amazonaws.com/docker-hub/library/maven:3.9-eclipse-temurin-17, 123456789012.dkr.ecr.eu-west-1.amazonaws.com/docker-hub/library/maven:3.9-eclipse-temurin-25",
      "${REGISTRY}/docker-remote/openjdk:17-jdk, ${REGISTRY}/docker-remote/eclipse-temurin:25-jdk",
      "artifactory.example.com/${REGISTRY}/openjdk:17-jdk, artifactory.example.com/${REGISTRY}/eclipse-temurin:25-jdk",
      // The Java version of these is in the name, so they need no tag
      "artifactory.example.com/docker-remote/adoptopenjdk/openjdk11, artifactory.example.com/docker-remote/eclipse-temurin:25",
    })
    @ParameterizedTest
    void upgradeAnImageBehindARegistry(String before, String after) {
        rewriteRun(
          docker(
            """
              ARG REGISTRY
              FROM %s
              """.formatted(before),
            """
              ARG REGISTRY
              FROM %s
              """.formatted(after)
          )
        );
    }

    @CsvSource({
      // Microsoft Build of OpenJDK, published for long-term support releases only
      "mcr.microsoft.com/openjdk/jdk:17-ubuntu, 25, mcr.microsoft.com/openjdk/jdk:25-ubuntu",
      "mcr.microsoft.com/openjdk/jdk:11-distroless, 21, mcr.microsoft.com/openjdk/jdk:21-distroless",
      "mcr.microsoft.com/openjdk/jdk:17-mariner-cm2, 21, mcr.microsoft.com/openjdk/jdk:21-mariner-cm2",
      // Corretto on ECR Public
      "public.ecr.aws/amazoncorretto/amazoncorretto:17, 25, public.ecr.aws/amazoncorretto/amazoncorretto:25",
      "public.ecr.aws/amazoncorretto/amazoncorretto:17-al2023-headless, 25, public.ecr.aws/amazoncorretto/amazoncorretto:25-al2023-headless",
      "public.ecr.aws/amazoncorretto/amazoncorretto:17-amd64, 21, public.ecr.aws/amazoncorretto/amazoncorretto:21-amd64",
      // Single architecture tags end after Java 21, in favor of the multi-architecture one
      "public.ecr.aws/amazoncorretto/amazoncorretto:21-amd64, 25, public.ecr.aws/amazoncorretto/amazoncorretto:25",
      "public.ecr.aws/amazoncorretto/amazoncorretto:8-jre, 25, public.ecr.aws/amazoncorretto/amazoncorretto:25",
      // A CBL-Mariner release without an image for the new version moves to CBL-Mariner 2, published as mariner
      "mcr.microsoft.com/openjdk/jdk:17-mariner-cm1, 25, mcr.microsoft.com/openjdk/jdk:25-mariner",
      // Distroless, on the same Debian release
      "gcr.io/distroless/java17-debian12, 21, gcr.io/distroless/java21-debian12",
      "gcr.io/distroless/java17-debian12:nonroot, 21, gcr.io/distroless/java21-debian12:nonroot",
      "gcr.io/distroless/java21-debian13:debug-nonroot-arm64, 25, gcr.io/distroless/java25-debian13:debug-nonroot-arm64",
      "gcr.io/distroless/java17-debian12@sha256:0123456789abcdef, 21, gcr.io/distroless/java21-debian12",
      // Distroless, on the oldest later Debian release where the same one has no image for the new version
      "gcr.io/distroless/java17-debian12, 25, gcr.io/distroless/java25-debian13",
      "gcr.io/distroless/java11-debian11:nonroot, 21, gcr.io/distroless/java21-debian12:nonroot",
      // Red Hat UBI, on the same UBI release
      "registry.access.redhat.com/ubi9/openjdk-17, 21, registry.access.redhat.com/ubi9/openjdk-21",
      "registry.access.redhat.com/ubi9/openjdk-17-runtime:latest, 25, registry.access.redhat.com/ubi9/openjdk-25-runtime:latest",
      "registry.redhat.io/ubi8/openjdk-17-runtime, 21, registry.redhat.io/ubi8/openjdk-21-runtime",
      // Red Hat UBI, on the oldest later UBI release where the same one has no image for the new version
      "registry.access.redhat.com/ubi8/openjdk-17, 25, registry.access.redhat.com/ubi9/openjdk-25",
      "registry.redhat.io/ubi8/openjdk-11-runtime, 25, registry.redhat.io/ubi9/openjdk-25-runtime",
      // A vendor image pulled through a mirror
      "artifactory.example.com/gcr-remote/distroless/java17-debian12:nonroot, 21, artifactory.example.com/gcr-remote/distroless/java21-debian12:nonroot",
      "artifactory.example.com/mcr-remote/openjdk/jdk:17-ubuntu, 21, artifactory.example.com/mcr-remote/openjdk/jdk:21-ubuntu",
      "eu.gcr.io/distroless/java17-debian12, 21, eu.gcr.io/distroless/java21-debian12",
      "registry.access.redhat.com/ubi9/openjdk-17@sha256:0123456789abcdef, 21, registry.access.redhat.com/ubi9/openjdk-21",
    })
    @ParameterizedTest
    void upgradeAVendorImageOutsideDockerHub(String before, int version, String after) {
        rewriteRun(
          spec -> spec.recipe(new UpgradeDockerImageVersion(version)),
          docker(
            "FROM %s".formatted(before),
            "FROM %s".formatted(after)
          )
        );
    }

    @Test
    void upgradeArgumentDefaultValueBehindAVariableRegistry() {
        rewriteRun(
          docker(
            """
              ARG REGISTRY
              ARG JAVA_VERSION=11
              FROM ${REGISTRY}/eclipse-temurin:${JAVA_VERSION}-jre
              """,
            """
              ARG REGISTRY
              ARG JAVA_VERSION=25
              FROM ${REGISTRY}/eclipse-temurin:${JAVA_VERSION}-jre
              """
          )
        );
    }

    @Nested
    class NoChange {

        @ParameterizedTest
        @ValueSource(strings = {
          "FROM ${IMAGE_NAME}:${IMAGE_TAG}",
          "FROM $IMAGE_NAME:$IMAGE_TAG",
          "FROM ${IMAGE_NAME}:11",
          "FROM eclipse-temurin:${IMAGE_TAG}",
        })
        void variableImageReferences(String from) {
            rewriteRun(
              docker(
                """
                  ARG IMAGE_NAME
                  ARG IMAGE_TAG
                  ARG REGISTRY
                  %s
                  """.formatted(from)
              )
            );
        }

        @Test
        void anArgumentDefaultingToAnotherVariable() {
            rewriteRun(
              docker(
                """
                  ARG DEFAULT_VERSION
                  ARG JAVA_VERSION=${DEFAULT_VERSION}
                  FROM eclipse-temurin:${JAVA_VERSION}
                  """
              )
            );
        }

        @CsvSource({
          // Arguments that are not used in a FROM are left alone
          "JAVA_VERSION=11, eclipse-temurin:25-jre",
          // Arguments for unrelated images are left alone
          "NODE_VERSION=20, node:${NODE_VERSION}-alpine",
          // Arguments already at or beyond the target version are left alone
          "JAVA_VERSION=25, eclipse-temurin:${JAVA_VERSION}-jre",
          "JAVA_VERSION=26, eclipse-temurin:${JAVA_VERSION}-jre",
          // Arguments not holding a leading version are left alone
          "JAVA_VERSION=latest, eclipse-temurin:${JAVA_VERSION}",
          "JAVA_VERSION=\"latest\", eclipse-temurin:${JAVA_VERSION}",
          "SUFFIX=-jre, eclipse-temurin:11${SUFFIX}",
          // A leading segment that is not a registry host belongs to the repository name
          "JAVA_VERSION=11, mycompany/eclipse-temurin:${JAVA_VERSION}-jre",
        })
        @ParameterizedTest
        void unrelatedArgumentDefaultValues(String arg, String from) {
            rewriteRun(
              docker(
                """
                  ARG %s
                  FROM %s
                  """.formatted(arg, from)
              )
            );
        }

        @Test
        void anArgumentDeclaredAfterTheFirstFrom() {
            rewriteRun(
              docker(
                """
                  FROM eclipse-temurin:25-jre
                  ARG JAVA_VERSION=11
                  RUN echo "${JAVA_VERSION}"
                  """
              )
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {
          // Unrelated images are left alone
          "FROM ubuntu:22.04",
          "FROM node:20-alpine",
          // Tags without a leading Java version are left alone
          "FROM eclipse-temurin:latest",
          // Already at or beyond the target version
          "FROM eclipse-temurin:25-jre",
          "FROM eclipse-temurin:26-jre",
          "FROM amazoncorretto:25-alpine",
          "FROM amazoncorretto:25-al2023-headless",
          "FROM amazoncorretto:26-alpine-jdk",
          "FROM ibm-semeru-runtimes:open-25-jre-noble",
          "FROM maven:3.9-amazoncorretto-25-debian",
          "FROM gradle:jdk25-ubi10",
          // Tags of IBM Semeru Runtimes other than its open edition
          "FROM ibm-semeru-runtimes:certified-17-jre",
          // The onbuild images, which build the project on their own, have no eclipse-temurin based counterpart
          "FROM maven:3-jdk-8-onbuild",
        })
        void unrelatedImages(String from) {
            rewriteRun(
              docker(from)
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {
          // A namespace on Docker Hub is an organisation of its own, not a mirror of the official image
          "FROM myorg/eclipse-temurin:17",
          "FROM docker.io/myorg/openjdk:11",
          "FROM registry.hub.docker.com/myorg/openjdk:11",
          // Registries that host images of their own are not mirrors of Docker Hub
          "FROM container-registry.oracle.com/java/openjdk:17",
          "FROM gcr.io/google-appengine/openjdk:8",
          "FROM icr.io/appcafe/ibm-semeru-runtimes:open-11-jdk-ubi",
          "FROM ghcr.io/myorg/maven:3.9-eclipse-temurin-17",
          // Behind a mirror only the last path components name the image
          "FROM artifactory.example.com/docker-remote/myorg/eclipse-temurin-custom:17",
          "FROM registry.example.com/eclipse-temurin/app:17",
          "FROM registry.example.com/openjdk/custom-runtime:11",
          "FROM registry.example.com/team/zulu-openjdk:17",
          // An empty path component makes this no image reference
          "FROM artifactory.example.com/docker-remote//eclipse-temurin:17",
          // Already at or beyond the target version
          "FROM artifactory.example.com/docker-remote/eclipse-temurin:25",
        })
        void imagesThatMerelyResembleAMirroredJavaImage(String from) {
            rewriteRun(
              docker(from)
            );
        }

        @CsvSource({
          // No Microsoft Build of OpenJDK for a release without long-term support, nor 25 on CBL-Mariner 1
          "mcr.microsoft.com/openjdk/jdk:21-ubuntu, 26",
          "mcr.microsoft.com/openjdk/jdk:17-cbld, 21",
          // ECR Public has no Alpine images at all
          "public.ecr.aws/amazoncorretto/amazoncorretto:17-alpine, 25",
          "public.ecr.aws/amazoncorretto/amazoncorretto:17-alpine-jdk, 21",
          // A distroless build pinned by its tag
          "gcr.io/distroless/java17-debian12:3d2db8322d1d3f73eaa51695392305720ffbb7f5, 21",
          "gcr.io/distroless/java17, 21",
          // A pinned UBI image release that differs between Java versions
          "registry.access.redhat.com/ubi9/openjdk-17:1.21-2, 21",
          // Look-alikes on Docker Hub and elsewhere
          "distroless/java17-debian12, 21",
          "registry.example.com/team/java17-debian12, 21",
          "registry.access.redhat.com/ubi9/openjdk-17-custom, 21",
          "ghcr.io/openjdk/jdk:17-ubuntu, 21",
          "quay.io/distroless/java17-debian12, 21",
          "ghcr.io/ubi9/openjdk-17, 21",
          "docker.io/openjdk/jdk:17-ubuntu, 21",
          // Microsoft tags all name an operating system
          "mcr.microsoft.com/openjdk/jdk:17, 25",
          // Already at or beyond the target version
          "gcr.io/distroless/java21-debian12:nonroot, 21",
          "registry.access.redhat.com/ubi9/openjdk-25, 21",
          "mcr.microsoft.com/openjdk/jdk:25-ubuntu, 21",
        })
        @ParameterizedTest
        void vendorImagesWithoutAPublishedCounterpart(String from, int version) {
            rewriteRun(
              spec -> spec.recipe(new UpgradeDockerImageVersion(version)),
              docker("FROM %s".formatted(from))
            );
        }
    }
}
