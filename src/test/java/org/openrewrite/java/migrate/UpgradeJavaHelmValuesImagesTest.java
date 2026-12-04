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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.yaml.Assertions.yaml;

class UpgradeJavaHelmValuesImagesTest implements RewriteTest {

    private static final String CHART = """
      apiVersion: v2
      name: app
      version: 1.0.0
      """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeJavaHelmValuesImages(21));
    }

    @DocumentExample
    @Test
    void temurinSplitForm() {
        rewriteRun(
          yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
          yaml(
            """
              replicaCount: 2
              image:
                repository: eclipse-temurin
                tag: 17-jre
                pullPolicy: IfNotPresent
              """,
            """
              replicaCount: 2
              image:
                repository: eclipse-temurin
                tag: 21-jre
                pullPolicy: IfNotPresent
              """,
            spec -> spec.path("charts/app/values.yaml")
          )
        );
    }

    @Test
    void openjdkMovesToTemurinAndDropsDigest() {
        rewriteRun(
          yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
          yaml(
            """
              image:
                repository: openjdk
                tag: "11"
                digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                pullPolicy: Always
              """,
            """
              image:
                repository: eclipse-temurin
                tag: "21"
                pullPolicy: Always
              """,
            spec -> spec.path("charts/app/values-prod.yaml")
          )
        );
    }

    @Test
    void correttoWithRegistryPrefix() {
        rewriteRun(
          yaml(CHART, spec -> spec.path("Chart.yaml")),
          yaml(
            """
              image:
                repository: registry.example.com/amazoncorretto
                tag: 11-alpine
              """,
            """
              image:
                repository: registry.example.com/amazoncorretto
                tag: 21-alpine
              """,
            spec -> spec.path("values.yaml")
          )
        );
    }

    @Test
    void singleStringForm() {
        rewriteRun(
          yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
          yaml(
            """
              image: openjdk:11-jre
              worker:
                image: "amazoncorretto:8"
              """,
            """
              image: eclipse-temurin:21-jre
              worker:
                image: "amazoncorretto:21"
              """,
            spec -> spec.path("charts/app/values.yaml")
          )
        );
    }

    @Test
    void valuesInSubchartBelowChart() {
        rewriteRun(
          yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
          yaml(
            """
              image:
                repository: eclipse-temurin
                tag: 17
              """,
            """
              image:
                repository: eclipse-temurin
                tag: 21
              """,
            spec -> spec.path("charts/app/environments/values-dev.yaml")
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void nonJavaImage() {
            rewriteRun(
              yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
              yaml(
                """
                  image:
                    repository: nginx
                    tag: "1.25"
                  sidecar:
                    image: redis:7
                  """,
                spec -> spec.path("charts/app/values.yaml")
              )
            );
        }

        @Test
        void valuesWithoutChart() {
            rewriteRun(
              yaml(
                """
                  image:
                    repository: openjdk
                    tag: "11"
                  """,
                spec -> spec.path("deploy/values.yaml")
              )
            );
        }

        @Test
        void chartInSiblingDirectory() {
            rewriteRun(
              yaml(CHART, spec -> spec.path("charts/other/Chart.yaml")),
              yaml(
                """
                  image: openjdk:11
                  """,
                spec -> spec.path("charts/app/values.yaml")
              )
            );
        }

        @Test
        void templatedValues() {
            rewriteRun(
              yaml(CHART, spec -> spec.path("Chart.yaml")),
              yaml(
                """
                  image:
                    repository: "{{ .Values.global.registry }}/openjdk"
                    tag: "11"
                  other:
                    image:
                      repository: openjdk
                      tag: "{{ .Chart.AppVersion }}"
                  third:
                    image: "openjdk:{{ .Values.tag }}"
                  """,
                spec -> spec.path("values.yaml")
              )
            );
        }

        @Test
        void alreadyAtOrBeyondTarget() {
            rewriteRun(
              yaml(CHART, spec -> spec.path("Chart.yaml")),
              yaml(
                """
                  image:
                    repository: eclipse-temurin
                    tag: 25
                    digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                  """,
                spec -> spec.path("values.yaml")
              )
            );
        }

        @Test
        void repositoryThatAlreadyHoldsATag() {
            rewriteRun(
              yaml(CHART, spec -> spec.path("Chart.yaml")),
              yaml(
                """
                  image:
                    repository: openjdk:11
                    tag: "11"
                  """,
                spec -> spec.path("values.yaml")
              )
            );
        }

        @Test
        void notAValuesFile() {
            rewriteRun(
              yaml(CHART, spec -> spec.path("Chart.yaml")),
              yaml(
                """
                  image: openjdk:11
                  """,
                spec -> spec.path("config.yaml")
              )
            );
        }
    }

    @Test
    void upgradeToJava21EndToEnd() {
        rewriteRun(
          spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradeToJava21"),
          yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
          yaml(
            """
              image:
                repository: openjdk
                tag: "11-jre"
                digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
              """,
            """
              image:
                repository: eclipse-temurin
                tag: "21-jre"
              """,
            spec -> spec.path("charts/app/values.yaml")
          )
        );
    }
}
