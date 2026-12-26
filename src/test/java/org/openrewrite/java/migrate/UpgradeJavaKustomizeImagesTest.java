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

class UpgradeJavaKustomizeImagesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeJavaKustomizeImages(25));
    }

    @DocumentExample
    @Test
    void upgradeNewTag() {
        rewriteRun(
                yaml(
                        """
                                resources:
                                  - ../../base
                                images:
                                  - name: eclipse-temurin
                                    newTag: 17-jre
                                  - name: nginx
                                    newTag: "1.27"
                                """,
                        """
                                resources:
                                  - ../../base
                                images:
                                  - name: eclipse-temurin
                                    newTag: 25-jre
                                  - name: nginx
                                    newTag: "1.27"
                                """,
                        spec -> spec.path("overlays/prod/kustomization.yaml")
                )
        );
    }

    @Test
    void upgradeKustomizationWithoutExtension() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: "17"
                                """,
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: "25"
                                """,
                        spec -> spec.path("overlays/prod/Kustomization")
                )
        );
    }

    @Test
    void addNewNameWhereOpenjdkMovesToTemurin() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - name: openjdk
                                    newTag: "11-jre"
                                  - newTag: "17"
                                    name: registry.example.com/openjdk
                                """,
                        """
                                images:
                                  - name: openjdk
                                    newName: eclipse-temurin
                                    newTag: "25-jre"
                                  - newTag: "25"
                                    name: registry.example.com/openjdk
                                    newName: registry.example.com/eclipse-temurin
                                """,
                        spec -> spec.path("kustomization.yml")
                )
        );
    }

    @Test
    void addNewNameBelowACommentedName() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - name: openjdk # the base image of the app
                                    newTag: 17
                                """,
                        """
                                images:
                                  - name: openjdk # the base image of the app
                                    newName: eclipse-temurin
                                    newTag: 25
                                """,
                        spec -> spec.path("kustomization.yaml")
                )
        );
    }

    @Test
    void renameExistingNewName() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - name: app-runtime
                                    newName: mirror.example.com/openjdk
                                    newTag: 17-jdk
                                  - name: openjdk
                                    newName: registry.example.com/amazoncorretto
                                    newTag: "17"
                                """,
                        """
                                images:
                                  - name: app-runtime
                                    newName: mirror.example.com/eclipse-temurin
                                    newTag: 25-jdk
                                  - name: openjdk
                                    newName: registry.example.com/amazoncorretto
                                    newTag: "25"
                                """,
                        spec -> spec.path("kustomization.yaml")
                )
        );
    }

    @Test
    void dropDigestOfUpgradedImage() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: 17-jre
                                    digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                """,
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: 25-jre
                                """,
                        spec -> spec.path("kustomization.yaml")
                )
        );
    }

    @Test
    void keepCommentsAroundDroppedDigest() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                    name: eclipse-temurin
                                    newTag: 17-jre
                                  - name: openjdk # the base image of the app
                                    digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef # 17 of May
                                    newTag: "17"
                                """,
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: 25-jre
                                  - name: openjdk # the base image of the app
                                    newName: eclipse-temurin
                                    newTag: "25"
                                """,
                        spec -> spec.path("kustomization.yaml")
                )
        );
    }

    @Test
    void keepCommentAboveDroppedLastDigest() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: 17-jre # pinned by renovate
                                    digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef # 17 of May
                                  - name: nginx
                                    newTag: "1.27"
                                """,
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: 25-jre # pinned by renovate
                                  - name: nginx
                                    newTag: "1.27"
                                """,
                        spec -> spec.path("kustomization.yaml")
                ),
                yaml(
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: 17-jre # pinned by renovate
                                    digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                """,
                        """
                                images:
                                  - name: eclipse-temurin
                                    newTag: 25-jre # pinned by renovate
                                """,
                        spec -> spec.path("base/kustomization.yaml")
                )
        );
    }

    @Test
    void addNewNameAboveCommentOnNewTag() {
        rewriteRun(
                yaml(
                        """
                                images:
                                  - name: openjdk
                                    # moves with the Java version of the app
                                    newTag: "17"
                                """,
                        """
                                images:
                                  - name: openjdk
                                    newName: eclipse-temurin
                                    # moves with the Java version of the app
                                    newTag: "25"
                                """,
                        spec -> spec.path("kustomization.yaml")
                )
        );
    }

    @Test
    void keepWindowsLineEndings() {
        rewriteRun(
                yaml(
                        "images:\r\n  - name: openjdk\r\n    newTag: \"17\"\r\n",
                        "images:\r\n  - name: openjdk\r\n    newName: eclipse-temurin\r\n    newTag: \"25\"\r\n",
                        spec -> spec.path("kustomization.yaml")
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void nonJavaAndLookalikeImages() {
            rewriteRun(
                    yaml(
                            """
                                    images:
                                      - name: postgres
                                        newTag: "16"
                                      - name: myorg/eclipse-temurin-custom
                                        newTag: "17"
                                      - name: openjdk
                                        newName: myorg/app
                                        newTag: "17"
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }

        @Test
        void alreadyAtOrBeyondTarget() {
            rewriteRun(
                    yaml(
                            """
                                    images:
                                      - name: eclipse-temurin
                                        newTag: 25-jre
                                        digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                      - name: amazoncorretto
                                        newTag: "26"
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }

        @Test
        void withoutNewTag() {
            rewriteRun(
                    yaml(
                            """
                                    images:
                                      - name: openjdk
                                        newName: registry.example.com/openjdk
                                      - name: eclipse-temurin
                                        digest: sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }

        @Test
        void flowMapping() {
            rewriteRun(
                    yaml(
                            """
                                    images:
                                      - {name: openjdk, newTag: "17"}
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }

        @Test
        void substitutedTag() {
            rewriteRun(
                    yaml(
                            """
                                    images:
                                      - name: eclipse-temurin
                                        newTag: ${JAVA_VERSION}
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }

        @Test
        void aliasedNewName() {
            rewriteRun(
                    yaml(
                            """
                                    x-mirror: &mirror registry.example.com/openjdk
                                    images:
                                      - name: openjdk
                                        newName: *mirror
                                        newTag: "17"
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }

        @Test
        void anchoredTagSharedWithAnotherImage() {
            rewriteRun(
                    yaml(
                            """
                                    images:
                                      - name: eclipse-temurin
                                        newTag: &tag "17"
                                      - name: myorg/app
                                        newTag: *tag
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }

        @Test
        void imagesOutsideKustomization() {
            rewriteRun(
                    yaml(
                            """
                                    images:
                                      - name: eclipse-temurin
                                        newTag: "17"
                                    """,
                            spec -> spec.path("config/images.yaml")
                    )
            );
        }

        @Test
        void nestedImagesKey() {
            rewriteRun(
                    yaml(
                            """
                                    helmCharts:
                                      - name: app
                                        valuesInline:
                                          images:
                                            - name: eclipse-temurin
                                              newTag: "17"
                                    """,
                            spec -> spec.path("kustomization.yaml")
                    )
            );
        }
    }
}
