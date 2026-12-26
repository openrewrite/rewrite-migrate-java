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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Recipe;
import org.openrewrite.RecipeRun;
import org.openrewrite.Tree;
import org.openrewrite.marker.BuildTool;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteRunner;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.properties.Assertions.properties;
import static org.openrewrite.test.SourceSpecs.other;
import static org.openrewrite.test.SourceSpecs.text;
import static org.openrewrite.yaml.Assertions.yaml;

class UpgradeToJava25Test implements RewriteTest {

    // Runs a further cycle only when a recipe requests one, as production schedulers do.
    // The default runner forces every expected cycle.
    private static final RewriteRunner UNFORCED_CYCLES = new RewriteRunner() {
        @Override
        public RecipeRun run(Recipe recipe, Context context) {
            return recipe.run(context.getSources(), context.getExecutionContext(), context.getCycles(), 1);
        }
    };

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.UpgradeToJava25");
    }

    @DocumentExample
    @Test
    void updateCompilerVersion() {
        rewriteRun(
                mavenProject("project",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>25</maven.compiler.release>
                                            </properties>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void replacesRetiredAdoptDistributionForJava25() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradePluginsForJava25"),
                yaml(
                        """
                                jobs:
                                  build:
                                    steps:
                                      - uses: actions/setup-java@v4
                                        with:
                                          java-version: '17'
                                          distribution: adopt
                                """,
                        """
                                jobs:
                                  build:
                                    steps:
                                      - uses: actions/setup-java@v4
                                        with:
                                          java-version: '25'
                                          distribution: temurin
                                """,
                        spec -> spec.path(".github/workflows/build.yml")
                )
        );
    }

    @Test
    void upgradeBndForJava25() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradePluginsForJava25"),
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>bundle</artifactId>
                                    <version>1</version>
                                    <build>
                                        <pluginManagement>
                                            <plugins>
                                                <plugin>
                                                    <groupId>biz.aQute.bnd</groupId>
                                                    <artifactId>bnd-maven-plugin</artifactId>
                                                    <version>6.4.0</version>
                                                </plugin>
                                            </plugins>
                                        </pluginManagement>
                                    </build>
                                </project>
                                """,
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>bundle</artifactId>
                                    <version>1</version>
                                    <build>
                                        <pluginManagement>
                                            <plugins>
                                                <plugin>
                                                    <groupId>biz.aQute.bnd</groupId>
                                                    <artifactId>bnd-maven-plugin</artifactId>
                                                    <version>7.4.0</version>
                                                </plugin>
                                            </plugins>
                                        </pluginManagement>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @Test
    void upgradesMavenPluginsForJava25() {
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-core</artifactId>
                                                    <version>5.14.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                            <build>
                                                <plugins>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-compiler-plugin</artifactId>
                                                        <version>3.13.0</version>
                                                    </plugin>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-surefire-plugin</artifactId>
                                                        <version>2.22.2</version>
                                                    </plugin>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-failsafe-plugin</artifactId>
                                                        <version>2.22.2</version>
                                                    </plugin>
                                                </plugins>
                                            </build>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .contains("<maven.compiler.release>25</maven.compiler.release>")
                                                .containsPattern("maven-compiler-plugin</artifactId>\\s*<version>3\\.(1[5-9]|[2-9]\\d)\\.")
                                                .containsPattern("maven-surefire-plugin</artifactId>\\s*<version>3\\.5\\.")
                                                .containsPattern("maven-failsafe-plugin</artifactId>\\s*<version>3\\.5\\.")
                                                .contains("<argLine>-javaagent:${org.mockito:mockito-core:jar}</argLine>")
                                                .actual())
                        )
                )
        );
    }

    @Test
    void upgradesGradleWrapperForJava25() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradePluginsForJava25")
                        .beforeRecipe(withToolingApi())
                        .allSources(source -> source.markers(new BuildTool(Tree.randomId(), BuildTool.Type.Gradle, "8.5"))),
                properties(
                        """
                                distributionBase=GRADLE_USER_HOME
                                distributionPath=wrapper/dists
                                distributionUrl=https\\://services.gradle.org/distributions/gradle-8.5-bin.zip
                                zipStoreBase=GRADLE_USER_HOME
                                zipStorePath=wrapper/dists
                                """,
                        spec -> spec.path("gradle/wrapper/gradle-wrapper.properties")
                                .after(actual -> assertThat(actual).containsPattern("gradle-9\\.[1-9]\\d*\\.\\d+-bin\\.zip").actual())
                ),
                text("", spec -> spec.path("gradlew").after(a -> {
                    assertThat(a).isNotEmpty();
                    return a + "\n";
                })),
                text("", spec -> spec.path("gradlew.bat").after(a -> {
                    assertThat(a).isNotEmpty();
                    return a + "\n";
                })),
                other("", spec -> spec.path("gradle/wrapper/gradle-wrapper.jar"))
        );
    }

    @Test
    void upgradesBuildPluginsThatCannotRunOnJava25() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradePluginsForJava25"),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <build>
                                                <pluginManagement>
                                                    <plugins>
                                                        <plugin>
                                                            <groupId>org.apache.maven.plugins</groupId>
                                                            <artifactId>maven-enforcer-plugin</artifactId>
                                                            <version>1.4</version>
                                                        </plugin>
                                                    </plugins>
                                                </pluginManagement>
                                                <plugins>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-assembly-plugin</artifactId>
                                                        <version>2.6</version>
                                                    </plugin>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-plugin-plugin</artifactId>
                                                        <version>3.6.1</version>
                                                    </plugin>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-checkstyle-plugin</artifactId>
                                                        <version>3.1.2</version>
                                                        <dependencies>
                                                            <dependency>
                                                                <groupId>com.puppycrawl.tools</groupId>
                                                                <artifactId>checkstyle</artifactId>
                                                                <version>8.45</version>
                                                            </dependency>
                                                        </dependencies>
                                                    </plugin>
                                                </plugins>
                                            </build>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .containsPattern("maven-enforcer-plugin</artifactId>\\s*<version>3\\.")
                                                .containsPattern("maven-assembly-plugin</artifactId>\\s*<version>3\\.")
                                                .containsPattern("maven-plugin-plugin</artifactId>\\s*<version>3\\.15\\.")
                                                .containsPattern("maven-checkstyle-plugin</artifactId>\\s*<version>3\\.6\\.")
                                                .containsPattern("<artifactId>checkstyle</artifactId>\\s*<version>10\\.")
                                                .actual())
                        )
                )
        );
    }

    @Test
    void movesProjectLevelCompatibilityIntoJavaBlockForGradle9() {
        rewriteRun(
                spec -> spec.allSources(source -> source.markers(new BuildTool(Tree.randomId(), BuildTool.Type.Gradle, "8.14.3"))),
                buildGradle(
                        //language=groovy
                        """
                                plugins { id 'java' }
                                sourceCompatibility = 1.8
                                targetCompatibility = 1.8
                                """,
                        //language=groovy
                        """
                                plugins { id 'java' }

                                java {
                                    sourceCompatibility = JavaVersion.VERSION_25
                                    targetCompatibility = JavaVersion.VERSION_25
                                }
                                """
                )
        );
    }

    @Test
    void kotlin1xCapsJavaVersionAt24WithComment() {
        // Kotlin 1.x is left untouched: crossing the K2 compiler default introduced in Kotlin 2.0 is source-breaking,
        // so the module stays on Kotlin 1.x and is capped at Java 24 (with an explanatory comment) rather than upgraded.
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>1.9.24</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <!-- Capped at Java 24: this module compiles Kotlin and depends on kotlin-stdlib 1.9.24, and Kotlin before 2.3 cannot target Java 25 bytecode. Upgrade Kotlin (kotlin-stdlib and the Kotlin compiler) to 2.3 or later, then re-run "Migrate to Java 25" to move this module to Java 25. -->
                                                <maven.compiler.release>24</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>1.9.24</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void kotlin2xUpgradedToLatest2_3AndJava25() {
        // Kotlin 2.0-2.2 is already on the K2 compiler, so bumping to the latest 2.3 is safe and unblocks Java 25.
        // The Kotlin bump happens in the first cycle and requests a second, in which the Java 25 upgrade sees Kotlin 2.3.
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(2).runner(UNFORCED_CYCLES),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.2.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .contains("<maven.compiler.release>25</maven.compiler.release>")
                                                .containsPattern("kotlin-stdlib</artifactId>\\s*<version>2\\.3\\.")
                                                // The module reaches Java 25, so no "capped at Java 24" comment should be left behind.
                                                .doesNotContain("Capped at Java 24")
                                                .actual())
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void kotlin2xIsFlooredAtJava24AsSafetyNet() {
        // Running only the Kotlin step: it bumps Kotlin to 2.3 and floors the module at Java 24. Were the Kotlin bump
        // to fail (e.g. the version is managed by a parent or BOM), this floor still lands the module on Java 24 rather
        // than leaving it behind. The full UpgradeToJava25 then raises it to Java 25 once Kotlin actually reaches 2.3.
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradeKotlinForJava25"),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.2.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .contains("<maven.compiler.release>24</maven.compiler.release>")
                                                .containsPattern("kotlin-stdlib</artifactId>\\s*<version>2\\.3\\.")
                                                .doesNotContain("Capped at Java 24")
                                                .actual())
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void commentExplainsKotlin2xModuleLeftAtJava24() {
        // Running only the comment step on a Kotlin module that ended at Java 24 (e.g. a 2.0-2.2 module whose Kotlin
        // upgrade could not be applied): it is explained just like a Kotlin 1.x cap, naming the kotlin-stdlib found.
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.CommentKotlinModulesCappedAtJava24"),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>24</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.2.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <!-- Capped at Java 24: this module compiles Kotlin and depends on kotlin-stdlib 2.2.0, and Kotlin before 2.3 cannot target Java 25 bytecode. Upgrade Kotlin (kotlin-stdlib and the Kotlin compiler) to 2.3 or later, then re-run "Migrate to Java 25" to move this module to Java 25. -->
                                                <maven.compiler.release>24</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.2.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void commentIsRemovedOnceKotlinModuleReachesJava25() {
        // Self-healing: a module that earlier carried the cap comment but has since reached Java 25 (its Kotlin was
        // upgraded) has the now-stale comment removed, even though the named kotlin-stdlib version has changed.
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.CommentKotlinModulesCappedAtJava24"),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <!-- Capped at Java 24: this module compiles Kotlin and depends on kotlin-stdlib 2.2.0, and Kotlin before 2.3 cannot target Java 25 bytecode. Upgrade Kotlin (kotlin-stdlib and the Kotlin compiler) to 2.3 or later, then re-run "Migrate to Java 25" to move this module to Java 25. -->
                                                <maven.compiler.release>25</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.3.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>25</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.3.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void transitiveKotlinStdlibDoesNotCapJavaVersion() {
        // https://github.com/moderneinc/customer-requests/issues/2236
        // OkHttp brings kotlin-stdlib in transitively; without Kotlin sources the project should still upgrade to Java 25.
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>21</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>com.squareup.okhttp3</groupId>
                                                    <artifactId>okhttp</artifactId>
                                                    <version>4.12.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>25</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>com.squareup.okhttp3</groupId>
                                                    <artifactId>okhttp</artifactId>
                                                    <version>4.12.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void transitiveLegacyKotlinStdlibDoesNotHoldBackKotlin2xModule() {
        // https://github.com/openrewrite/rewrite-migrate-java/issues/1240
        // OkHttp brings in kotlin-stdlib-jdk8 1.8.21, which must not block Java 25 once the module's own Kotlin is 2.3.
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(2),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.2.0</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>com.squareup.okhttp3</groupId>
                                                    <artifactId>okhttp</artifactId>
                                                    <version>4.12.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .contains("<maven.compiler.release>25</maven.compiler.release>")
                                                .containsPattern("kotlin-stdlib</artifactId>\\s*<version>2\\.3\\.")
                                                .doesNotContain("Capped at Java 24")
                                                .actual())
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void transitiveLegacyKotlinStdlibDoesNotCapKotlin2_3Module() {
        // https://github.com/openrewrite/rewrite-migrate-java/issues/1240
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.3.0</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>com.squareup.okhttp3</groupId>
                                                    <artifactId>okhttp</artifactId>
                                                    <version>4.12.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>25</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.3.0</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>com.squareup.okhttp3</groupId>
                                                    <artifactId>okhttp</artifactId>
                                                    <version>4.12.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void noCapCommentForKotlin2_3ModuleAtJava24() {
        // Kotlin 2.3 can target Java 25, so a module left at Java 24 must not be told it is on "Kotlin before 2.3".
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.CommentKotlinModulesCappedAtJava24"),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>24</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.3.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void noCapCommentWithoutKotlinStdlib() {
        // Without a resolved kotlin-stdlib none of the Kotlin gates could have capped the module, so Java 24 came from elsewhere.
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.CommentKotlinModulesCappedAtJava24"),
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>24</maven.compiler.release>
                                            </properties>
                                        </project>
                                        """
                        ),
                        other("fun main() {}", spec -> spec.path("src/main/kotlin/App.kt"))
                )
        );
    }

    @Test
    void kotlinNewerThan2_3UpgradesToJava25() {
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.3.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>25</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.jetbrains.kotlin</groupId>
                                                    <artifactId>kotlin-stdlib</artifactId>
                                                    <version>2.3.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void addsLombokAnnotationProcessorToReactorParent() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.EnableLombokAnnotationProcessor"),
                mavenProject("parent",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>parent</artifactId>
                                            <version>1</version>
                                            <packaging>pom</packaging>
                                            <modules>
                                                <module>child</module>
                                            </modules>
                                            <build>
                                                <pluginManagement>
                                                    <plugins>
                                                        <plugin>
                                                            <groupId>org.apache.maven.plugins</groupId>
                                                            <artifactId>maven-compiler-plugin</artifactId>
                                                            <version>3.14.0</version>
                                                            <configuration>
                                                                <release>25</release>
                                                            </configuration>
                                                        </plugin>
                                                    </plugins>
                                                </pluginManagement>
                                            </build>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .containsPattern("<annotationProcessorPaths>(.|\\n)*<path>(.|\\n)*<artifactId>lombok")
                                                .actual()
                                )
                        ),
                        mavenProject("child",
                                pomXml(
                                        //language=xml
                                        """
                                                <project>
                                                    <modelVersion>4.0.0</modelVersion>
                                                    <parent>
                                                        <groupId>com.mycompany.app</groupId>
                                                        <artifactId>parent</artifactId>
                                                        <version>1</version>
                                                    </parent>
                                                    <artifactId>child</artifactId>
                                                    <dependencies>
                                                        <dependency>
                                                            <groupId>org.projectlombok</groupId>
                                                            <artifactId>lombok</artifactId>
                                                            <version>1.18.40</version>
                                                        </dependency>
                                                    </dependencies>
                                                </project>
                                                """
                                )
                        )
                )
        );
    }

    @Test
    void addsLombokAnnotationProcessor() {
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.projectlombok</groupId>
                                                    <artifactId>lombok</artifactId>
                                                    <version>1.18.40</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .contains("<maven.compiler.release>25</maven.compiler.release>")
                                                // check we have the expected annotation processor
                                                .containsPattern("<annotationProcessorPaths>(.|\\n)*<path>(.|\\n)*<groupId>org.projectlombok")
                                                .containsPattern("<annotationProcessorPaths>(.|\\n)*<path>(.|\\n)*<artifactId>lombok")
                                                .actual()
                                )
                        )
                )
        );
    }

    @Test
    void upgradesMockitoToVersionWhoseByteBuddySupportsJava25() {
        // Mockito 5.17 brings Byte Buddy 1.15.11, which only supports up to Java 24; 5.20 is the first with 1.17.7.
        // Byte Buddy usually arrives transitively, so the byte-buddy upgrade alone does not reach it.
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-core</artifactId>
                                                    <version>5.14.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .containsPattern("mockito-core</artifactId>\\s*<version>5\\.(2\\d|[3-9]\\d)\\.")
                                                .actual())
                        )
                )
        );
    }

    @Test
    void mockitoInlineFoldedIntoMockitoCore() {
        // mockito-inline was last published as 5.2.0, so bumping a shared mockito version property would otherwise
        // leave it unresolvable; inline mocking is the default in mockito-core 5.x.
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                                <mockito.version>5.2.0</mockito.version>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-inline</artifactId>
                                                    <version>${mockito.version}</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .contains("<maven.compiler.release>25</maven.compiler.release>")
                                                .doesNotContain("mockito-inline")
                                                .contains("<artifactId>mockito-core</artifactId>")
                                                .containsPattern("<mockito.version>5\\.(2\\d|[3-9]\\d)\\.")
                                                .actual())
                        )
                )
        );
    }

    @Test
    void mockitoInlineAlongsideMockitoCoreLeavesNoDuplicate() {
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                                <mockito.version>5.2.0</mockito.version>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-core</artifactId>
                                                    <version>${mockito.version}</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-inline</artifactId>
                                                    <version>${mockito.version}</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .doesNotContain("mockito-inline")
                                                .containsOnlyOnce("<artifactId>mockito-core</artifactId>")
                                                .containsPattern("<mockito.version>5\\.(2\\d|[3-9]\\d)\\.")
                                                .actual())
                        )
                )
        );
    }

    @Test
    void upgradesTransitiveAspectJWeaverForJava25() {
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>example</groupId>
                                            <artifactId>weaving-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework</groupId>
                                                    <artifactId>spring-aspects</artifactId>
                                                    <version>4.3.6.RELEASE</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .contains("<maven.compiler.release>25</maven.compiler.release>")
                                        .containsPattern("<artifactId>aspectjweaver</artifactId>\\s*<version>1\\.9\\.(2[5-9]|[3-9]\\d)(\\.\\d+)?</version>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void upgradesAspectJMavenPluginForJava25() {
        // Only AspectJ 1.9.25 and later can read Java 25 bytecode, and neither plugin distribution bundles a compiler
        // that new, so aspectjtools is pinned on the plugin itself.
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.source>8</maven.compiler.source>
                                                <maven.compiler.target>8</maven.compiler.target>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.aspectj</groupId>
                                                    <artifactId>aspectjrt</artifactId>
                                                    <version>1.8.13</version>
                                                </dependency>
                                            </dependencies>
                                            <build>
                                                <plugins>
                                                    <plugin>
                                                        <groupId>org.codehaus.mojo</groupId>
                                                        <artifactId>aspectj-maven-plugin</artifactId>
                                                        <version>1.11</version>
                                                        <configuration>
                                                            <source>${maven.compiler.source}</source>
                                                            <target>${maven.compiler.target}</target>
                                                            <complianceLevel>1.8</complianceLevel>
                                                        </configuration>
                                                    </plugin>
                                                </plugins>
                                            </build>
                                        </project>
                                        """,
                                spec -> spec.after(actual ->
                                        assertThat(actual)
                                                .contains("<maven.compiler.source>25</maven.compiler.source>")
                                                .doesNotContain("org.codehaus.mojo")
                                                .containsPattern("<groupId>dev.aspectj</groupId>\\s*<artifactId>aspectj-maven-plugin</artifactId>\\s*<version>1\\.14\\.")
                                                .containsPattern("<artifactId>aspectjtools</artifactId>\\s*<version>1\\.9\\.(2[5-9]|[3-9]\\d)")
                                                .contains("<complianceLevel>25</complianceLevel>")
                                                .containsPattern("<artifactId>aspectjrt</artifactId>\\s*<version>1\\.9\\.")
                                                .actual())
                        )
                )
        );
    }

    @Test
    void upgradesLegacyTomcatOnJava25() {
        rewriteRun(
                mavenProject("project",
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <groupId>example</groupId>
                                            <artifactId>embedded-server</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                                <tomcat.version>8.0.36</tomcat.version>
                                            </properties>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.apache.tomcat</groupId>
                                                    <artifactId>tomcat-catalina</artifactId>
                                                    <version>${tomcat.version}</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.apache.tomcat</groupId>
                                                    <artifactId>tomcat-util</artifactId>
                                                    <version>${tomcat.version}</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.apache.tomcat.embed</groupId>
                                                    <artifactId>tomcat-embed-core</artifactId>
                                                    <version>8.0.36</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .contains("<maven.compiler.release>25</maven.compiler.release>")
                                        .contains("<tomcat.version>9.0.")
                                        .containsPattern("<artifactId>tomcat-embed-core</artifactId>\\s*<version>9\\.0\\.\\d+</version>")
                                        .actual())
                        )
                )
        );
    }
}
