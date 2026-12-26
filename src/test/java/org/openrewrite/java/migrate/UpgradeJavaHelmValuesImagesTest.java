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

import static org.openrewrite.json.Assertions.json;
import static org.openrewrite.yaml.Assertions.yaml;

class UpgradeJavaHelmValuesImagesTest implements RewriteTest {

    private static final String CHART = """
            apiVersion: v2
            name: app
            version: 1.0.0
            """;

    private static final String BUMPED_CHART = """
            apiVersion: v2
            name: app
            version: 1.0.1
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeJavaHelmValuesImages(21, null));
    }

    @DocumentExample
    @Test
    void temurinSplitForm() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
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
    void openjdkMovesToTemurinAndEmptiesDigest() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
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
                                  digest: ""
                                  pullPolicy: Always
                                """,
                        spec -> spec.path("charts/app/values-prod.yaml")
                )
        );
    }

    @Test
    void correttoWithRegistryPrefix() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("Chart.yaml")),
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
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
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
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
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

    @Test
    void digestIsKeptForAValuesSchemaThatRequiresIt() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                // Removing the key would fail schema validation on install; an empty digest pins nothing
                json(
                        """
                                {
                                  "type": "object",
                                  "properties": {
                                    "image": {
                                      "type": "object",
                                      "required": ["repository", "tag", "digest"]
                                    }
                                  }
                                }
                                """,
                        spec -> spec.path("charts/app/values.schema.json")
                ),
                yaml(
                        """
                                image:
                                  repository: eclipse-temurin
                                  tag: 17-jre
                                  digest: 'sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef'
                                """,
                        """
                                image:
                                  repository: eclipse-temurin
                                  tag: 21-jre
                                  digest: ''
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Test
    void repositoryAndTagUnderAnyKey() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                yaml(
                        """
                                images:
                                  app:
                                    repository: eclipse-temurin
                                    tag: 17-jre
                                  migrations:
                                    repository: openjdk
                                    tag: "11"
                                app:
                                  javaImage:
                                    repository: amazoncorretto
                                    tag: "17"
                                extraContainers:
                                  - name: agent
                                    repository: eclipse-temurin
                                    tag: 17-jdk
                                """,
                        """
                                images:
                                  app:
                                    repository: eclipse-temurin
                                    tag: 21-jre
                                  migrations:
                                    repository: eclipse-temurin
                                    tag: "21"
                                app:
                                  javaImage:
                                    repository: amazoncorretto
                                    tag: "21"
                                extraContainers:
                                  - name: agent
                                    repository: eclipse-temurin
                                    tag: 21-jdk
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Test
    void referenceUnderKeyEndingInImage() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                yaml(
                        """
                                initImage: eclipse-temurin:17-jre
                                app:
                                  javaImage: openjdk:11
                                  jdkImage: "amazoncorretto:17-alpine"
                                  baseimage: eclipse-temurin:17
                                """,
                        """
                                initImage: eclipse-temurin:21-jre
                                app:
                                  javaImage: eclipse-temurin:21
                                  jdkImage: "amazoncorretto:21-alpine"
                                  baseimage: eclipse-temurin:21
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Test
    void aliasedImageFollowsItsAnchor() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                yaml(
                        """
                                image: &java openjdk:11
                                worker:
                                  image: *java
                                """,
                        """
                                image: &java eclipse-temurin:21
                                worker:
                                  image: *java
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Test
    void registryIsUsedToRecogniseTheImageButLeftAsWritten() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                yaml(
                        """
                                image:
                                  registry: docker.io
                                  repository: library/openjdk
                                  tag: "11"
                                worker:
                                  image:
                                    registry: "{{ .Values.global.imageRegistry }}"
                                    repository: eclipse-temurin
                                    tag: 17-jre
                                """,
                        """
                                image:
                                  registry: docker.io
                                  repository: library/eclipse-temurin
                                  tag: "21"
                                worker:
                                  image:
                                    registry: "{{ .Values.global.imageRegistry }}"
                                    repository: eclipse-temurin
                                    tag: 21-jre
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Test
    void nullOrTemplatedDigestIsLeftAsWritten() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                yaml(
                        """
                                image:
                                  repository: openjdk
                                  tag: "11"
                                  digest: ~
                                worker:
                                  repository: eclipse-temurin
                                  tag: 17-jre
                                  digest: "{{ .Values.global.workerDigest }}"
                                """,
                        """
                                image:
                                  repository: eclipse-temurin
                                  tag: "21"
                                  digest: ~
                                worker:
                                  repository: eclipse-temurin
                                  tag: 21-jre
                                  digest: "{{ .Values.global.workerDigest }}"
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Test
    void aliasedDigestIsEmptied() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                yaml(
                        """
                                pinned: &digest sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                image:
                                  repository: openjdk
                                  tag: "11"
                                  digest: *digest
                                """,
                        """
                                pinned: &digest sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                image:
                                  repository: eclipse-temurin
                                  tag: "21"
                                  digest: ""
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Test
    void nullOrSlashTerminatedRegistryIsIgnored() {
        rewriteRun(
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
                yaml(
                        """
                                image:
                                  registry: null
                                  repository: openjdk
                                  tag: "11"
                                worker:
                                  image:
                                    registry: docker.io/
                                    repository: eclipse-temurin
                                    tag: 17-jre
                                """,
                        """
                                image:
                                  registry: null
                                  repository: eclipse-temurin
                                  tag: "21"
                                worker:
                                  image:
                                    registry: docker.io/
                                    repository: eclipse-temurin
                                    tag: 21-jre
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }

    @Nested
    class ChartVersion {
        @Test
        void subchartBumpsOnlyItsOwnChart() {
            rewriteRun(
                    yaml(
                            """
                                    apiVersion: v2
                                    name: app
                                    version: 1.0.0
                                    dependencies:
                                      - name: worker
                                        version: 0.1.0
                                    """,
                            spec -> spec.path("charts/app/Chart.yaml")
                    ),
                    yaml(
                            """
                                    image:
                                      repository: nginx
                                      tag: "1.25"
                                    """,
                            spec -> spec.path("charts/app/values.yaml")
                    ),
                    yaml(
                            """
                                    apiVersion: v2
                                    name: worker
                                    version: "0.1.0"
                                    appVersion: "17"
                                    """,
                            """
                                    apiVersion: v2
                                    name: worker
                                    version: "0.1.1"
                                    appVersion: "17"
                                    """,
                            spec -> spec.path("charts/app/charts/worker/Chart.yaml")
                    ),
                    yaml(
                            "image: openjdk:17",
                            "image: eclipse-temurin:21",
                            spec -> spec.path("charts/app/charts/worker/values.yaml")
                    )
            );
        }

        @Test
        void bumpOnceForSeveralValuesFiles() {
            rewriteRun(
                    yaml(
                            """
                                    apiVersion: v2
                                    name: app
                                    version: 2.3.9
                                    """,
                            """
                                    apiVersion: v2
                                    name: app
                                    version: 2.3.10
                                    """,
                            spec -> spec.path("Chart.yaml")
                    ),
                    yaml(
                            "image: eclipse-temurin:17",
                            "image: eclipse-temurin:21",
                            spec -> spec.path("values.yaml")
                    ),
                    yaml(
                            "image: eclipse-temurin:17-jre",
                            "image: eclipse-temurin:21-jre",
                            spec -> spec.path("values-prod.yaml")
                    )
            );
        }

        @Test
        void appVersionAndDependencyVersionsAreLeftAlone() {
            rewriteRun(
                    yaml(
                            """
                                    apiVersion: v2
                                    name: app
                                    version: '1.2.3'
                                    appVersion: 1.0.0
                                    dependencies:
                                      - name: db
                                        version: 1.0.0
                                    """,
                            """
                                    apiVersion: v2
                                    name: app
                                    version: '1.2.4'
                                    appVersion: 1.0.0
                                    dependencies:
                                      - name: db
                                        version: 1.0.0
                                    """,
                            spec -> spec.path("Chart.yaml")
                    ),
                    yaml(
                            "image: openjdk:17",
                            "image: eclipse-temurin:21",
                            spec -> spec.path("values.yaml")
                    )
            );
        }

        @Test
        void versionThatIsNotPlainSemverIsLeftAsWritten() {
            rewriteRun(
                    yaml(
                            """
                                    apiVersion: v2
                                    name: app
                                    version: 1.0.0-rc1
                                    """,
                            spec -> spec.path("charts/app/Chart.yaml")
                    ),
                    yaml(
                            "image: eclipse-temurin:17",
                            "image: eclipse-temurin:21",
                            spec -> spec.path("charts/app/values.yaml")
                    ),
                    yaml(
                            """
                                    apiVersion: v2
                                    name: other
                                    version: "1.0"
                                    """,
                            spec -> spec.path("charts/other/Chart.yaml")
                    ),
                    yaml(
                            "image: eclipse-temurin:17",
                            "image: eclipse-temurin:21",
                            spec -> spec.path("charts/other/values.yaml")
                    )
            );
        }

        @Test
        void notBumpedWhenTurnedOff() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaHelmValuesImages(21, false)),
                    yaml(CHART, spec -> spec.path("Chart.yaml")),
                    yaml(
                            "image: eclipse-temurin:17",
                            "image: eclipse-temurin:21",
                            spec -> spec.path("values.yaml")
                    )
            );
        }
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
        void nonJavaImagesUnderAnyKey() {
            rewriteRun(
                    yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
                    yaml(
                            """
                                    sidecarImage: nginx:1.25
                                    imagePullPolicy: IfNotPresent
                                    pullImage: true
                                    images:
                                      cache:
                                        repository: redis
                                        tag: "7"
                                    scm:
                                      repository: https://github.com/example/app
                                      tag: v17
                                    """,
                            spec -> spec.path("charts/app/values.yaml")
                    )
            );
        }

        @Test
        void imageOfAnOrganisationNamedAsTheRegistry() {
            rewriteRun(
                    yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
                    yaml(
                            """
                                    image:
                                      registry: myorg
                                      repository: openjdk
                                      tag: "11"
                                    """,
                            spec -> spec.path("charts/app/values.yaml")
                    )
            );
        }

        @Test
        void templatedValuesUnderNewKeys() {
            rewriteRun(
                    yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
                    yaml(
                            """
                                    javaImage: "openjdk:{{ .Values.javaVersion }}"
                                    images:
                                      app:
                                        repository: eclipse-temurin
                                        tag: "{{ .Chart.AppVersion }}"
                                    """,
                            spec -> spec.path("charts/app/values.yaml")
                    )
            );
        }

        @Test
        void alreadyAtTargetUnderNewKeys() {
            rewriteRun(
                    yaml(CHART, spec -> spec.path("charts/app/Chart.yaml")),
                    yaml(
                            """
                                    javaImage: eclipse-temurin:21-jre
                                    images:
                                      app:
                                        repository: amazoncorretto
                                        tag: "25"
                                        digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                    """,
                            spec -> spec.path("charts/app/values.yaml")
                    )
            );
        }

        @Test
        void newKeysOutsideAChart() {
            rewriteRun(
                    yaml(
                            """
                                    javaImage: openjdk:11
                                    images:
                                      app:
                                        repository: openjdk
                                        tag: "11"
                                    """,
                            spec -> spec.path("deploy/values.yaml")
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
        void emptyOrNullTagThatDefaultsToTheChartAppVersion() {
            rewriteRun(
                    yaml(CHART, spec -> spec.path("Chart.yaml")),
                    yaml(
                            """
                                    image:
                                      repository: eclipse-temurin
                                      tag: ""
                                      digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                    worker:
                                      image:
                                        repository: openjdk
                                        tag: ~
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
                yaml(CHART, BUMPED_CHART, spec -> spec.path("charts/app/Chart.yaml")),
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
                                  digest: ""
                                """,
                        spec -> spec.path("charts/app/values.yaml")
                )
        );
    }
}
