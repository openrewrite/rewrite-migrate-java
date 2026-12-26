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

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.config.CompositeRecipe;
import org.openrewrite.java.marker.JavaVersion;
import org.openrewrite.java.migrate.search.AboutJavaVersion;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.version;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;
import static org.openrewrite.xml.Assertions.xml;
import static org.openrewrite.yaml.Assertions.yaml;

class UpgradeJavaVersionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeJavaVersion(25));
    }

    @Test
    void updatesAlternatePomWithoutMavenModel() {
        rewriteRun(
                xml(
                        "<project><properties><java.version>17</java.version></properties></project>",
                        "<project><properties><java.version>25</java.version></properties></project>",
                        spec -> spec.path("pom.xml")
                )
        );
    }

    @Test
    void alternatePomPreservesReferencesNewerVersionsAndOtherXml() {
        rewriteRun(
                xml(
                        """
                                <project><properties>
                                  <java.version>26</java.version>
                                  <maven.compiler.release>${java.version}</maven.compiler.release>
                                  <unrelated.version>17</unrelated.version>
                                </properties></project>
                                """,
                        spec -> spec.path("pom.xml")
                ),
                xml(
                        "<project><properties><java.version>17</java.version></properties></project>",
                        spec -> spec.path("example.xml")
                )
        );
    }

    @Test
    void alternatePomUpdatesCompilerConfiguration() {
        rewriteRun(
                xml(
                        """
                                <project><build><plugins><plugin>
                                  <artifactId>maven-compiler-plugin</artifactId>
                                  <configuration><source>1.8</source><target>1.8</target></configuration>
                                </plugin></plugins></build></project>
                                """,
                        """
                                <project><build><plugins><plugin>
                                  <artifactId>maven-compiler-plugin</artifactId>
                                  <configuration><source>25</source><target>25</target></configuration>
                                </plugin></plugins></build></project>
                                """,
                        spec -> spec.path("module/pom.xml")
                )
        );
    }

    @Test
    void alternatePomPreservesCustomCompilerPlugin() {
        rewriteRun(
                xml(
                        """
                                <project><build><plugins><plugin>
                                  <groupId>com.example</groupId>
                                  <artifactId>maven-compiler-plugin</artifactId>
                                  <configuration><source>17</source><target>17</target></configuration>
                                </plugin></plugins></build></project>
                                """,
                        spec -> spec.path("pom.xml")
                )
        );
    }

    @Test
    void upgradesEclipseMetadataInPlainTextInputs() {
        rewriteRun(
                text(
                        "<classpath>\r\n\t<classpathentry kind='con' path='org.eclipse.jdt.launching.JRE_CONTAINER/" +
                                "org.eclipse.jdt.internal.debug.ui.launcher.StandardVMType/J2SE-1.5'/>\r\n</classpath>\r\n",
                        "<classpath>\r\n\t<classpathentry kind='con' path='org.eclipse.jdt.launching.JRE_CONTAINER/" +
                                "org.eclipse.jdt.internal.debug.ui.launcher.StandardVMType/JavaSE-25'/>\r\n</classpath>\r\n",
                        spec -> spec.path("ui/.classpath").noTrim()
                ),
                text(
                        "# Local settings\r\norg.eclipse.jdt.core.compiler.source = 1.5  \r\n" +
                                "org.eclipse.jdt.core.compiler.compliance:1.5\r\norg.eclipse.jdt.core.compiler.codegen.targetPlatform=1.5",
                        "# Local settings\r\norg.eclipse.jdt.core.compiler.source = 25  \r\n" +
                                "org.eclipse.jdt.core.compiler.compliance:25\r\norg.eclipse.jdt.core.compiler.codegen.targetPlatform=25",
                        spec -> spec.path("ui/.settings/org.eclipse.jdt.core.prefs").noTrim()
                )
        );
    }

    @Nested
    class Maven {
        @DocumentExample
        @Test
        void mavenUpgradeFromJava8ToJava17ViaProperties() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(17)),
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                      <modelVersion>4.0.0</modelVersion>

                                      <properties>
                                        <java.version>1.8</java.version>
                                        <maven.compiler.source>1.8</maven.compiler.source>
                                        <maven.compiler.target>1.8</maven.compiler.target>
                                      </properties>

                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>
                                    </project>
                                    """,
                            //language=xml
                            """
                                    <project>
                                      <modelVersion>4.0.0</modelVersion>

                                      <properties>
                                        <java.version>17</java.version>
                                        <maven.compiler.source>17</maven.compiler.source>
                                        <maven.compiler.target>17</maven.compiler.target>
                                      </properties>

                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>
                                    </project>
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "11.0.15+10", "11.0.15+10"))
                    )
            );
        }

        @Test
        void mavenToolchainsAndEnforcerFollowTheCompilerRelease() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                      <modelVersion>4.0.0</modelVersion>

                                      <properties>
                                        <java.version>17</java.version>
                                      </properties>

                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>

                                      <build>
                                        <plugins>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-enforcer-plugin</artifactId>
                                            <version>3.5.0</version>
                                            <configuration>
                                              <rules>
                                                <requireJavaVersion>
                                                  <version>[17,)</version>
                                                  <message>This project requires Java 17+.</message>
                                                </requireJavaVersion>
                                              </rules>
                                            </configuration>
                                          </plugin>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-toolchains-plugin</artifactId>
                                            <version>3.2.0</version>
                                            <configuration>
                                              <toolchains>
                                                <jdk>
                                                  <version>17</version>
                                                </jdk>
                                              </toolchains>
                                            </configuration>
                                          </plugin>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-compiler-plugin</artifactId>
                                            <version>3.14.0</version>
                                            <configuration>
                                              <release>${java.version}</release>
                                              <jdkToolchain>
                                                <version>17</version>
                                              </jdkToolchain>
                                            </configuration>
                                          </plugin>
                                        </plugins>
                                      </build>
                                    </project>
                                    """,
                            //language=xml
                            """
                                    <project>
                                      <modelVersion>4.0.0</modelVersion>

                                      <properties>
                                        <java.version>25</java.version>
                                      </properties>

                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>

                                      <build>
                                        <plugins>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-enforcer-plugin</artifactId>
                                            <version>3.5.0</version>
                                            <configuration>
                                              <rules>
                                                <requireJavaVersion>
                                                  <version>[25,)</version>
                                                  <message>This project requires Java 25+.</message>
                                                </requireJavaVersion>
                                              </rules>
                                            </configuration>
                                          </plugin>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-toolchains-plugin</artifactId>
                                            <version>3.2.0</version>
                                            <configuration>
                                              <toolchains>
                                                <jdk>
                                                  <version>25</version>
                                                </jdk>
                                              </toolchains>
                                            </configuration>
                                          </plugin>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-compiler-plugin</artifactId>
                                            <version>3.14.0</version>
                                            <configuration>
                                              <release>${java.version}</release>
                                              <jdkToolchain>
                                                <version>25</version>
                                              </jdkToolchain>
                                            </configuration>
                                          </plugin>
                                        </plugins>
                                      </build>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void enforcerMessageFollowsJavaVersionProperty() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                      <modelVersion>4.0.0</modelVersion>

                                      <properties>
                                        <java.version>17</java.version>
                                      </properties>

                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>

                                      <build>
                                        <plugins>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-enforcer-plugin</artifactId>
                                            <version>3.5.0</version>
                                            <configuration>
                                              <rules>
                                                <requireJavaVersion>
                                                  <version>[${java.version},)</version>
                                                  <message>This project requires Java 17+.</message>
                                                </requireJavaVersion>
                                              </rules>
                                            </configuration>
                                          </plugin>
                                        </plugins>
                                      </build>
                                    </project>
                                    """,
                            //language=xml
                            """
                                    <project>
                                      <modelVersion>4.0.0</modelVersion>

                                      <properties>
                                        <java.version>25</java.version>
                                      </properties>

                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>

                                      <build>
                                        <plugins>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-enforcer-plugin</artifactId>
                                            <version>3.5.0</version>
                                            <configuration>
                                              <rules>
                                                <requireJavaVersion>
                                                  <version>[${java.version},)</version>
                                                  <message>This project requires Java 25+.</message>
                                                </requireJavaVersion>
                                              </rules>
                                            </configuration>
                                          </plugin>
                                        </plugins>
                                      </build>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void mavenUpgradeFromJava8ToJava17ViaConfiguration() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(17)),
                    //language=xml
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>
                                      <build>
                                        <plugins>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-compiler-plugin</artifactId>
                                            <version>3.8.0</version>
                                            <configuration>
                                              <source>1.8</source>
                                              <target>1.8</target>
                                            </configuration>
                                          </plugin>
                                        </plugins>
                                      </build>
                                    </project>
                                    """,
                            //language=xml
                            """
                                    <project>
                                      <groupId>com.mycompany.app</groupId>
                                      <artifactId>my-app</artifactId>
                                      <version>1</version>
                                      <build>
                                        <plugins>
                                          <plugin>
                                            <groupId>org.apache.maven.plugins</groupId>
                                            <artifactId>maven-compiler-plugin</artifactId>
                                            <version>3.8.0</version>
                                            <configuration>
                                              <release>17</release>
                                            </configuration>
                                          </plugin>
                                        </plugins>
                                      </build>
                                    </project>
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "11.0.15+10", "11.0.15+10"))
                    )
            );
        }

        @Test
        void mavenReleaseThroughCustomPropertyInParentPluginManagement() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(25)),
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
                                              <properties>
                                                <project.build.release.version>8</project.build.release.version>
                                              </properties>
                                              <modules>
                                                <module>child</module>
                                              </modules>
                                              <build>
                                                <pluginManagement>
                                                  <plugins>
                                                    <plugin>
                                                      <groupId>org.apache.maven.plugins</groupId>
                                                      <artifactId>maven-compiler-plugin</artifactId>
                                                      <version>3.11.0</version>
                                                      <configuration>
                                                        <release>${project.build.release.version}</release>
                                                      </configuration>
                                                    </plugin>
                                                  </plugins>
                                                </pluginManagement>
                                              </build>
                                            </project>
                                            """,
                                    //language=xml
                                    """
                                            <project>
                                              <modelVersion>4.0.0</modelVersion>
                                              <groupId>com.mycompany.app</groupId>
                                              <artifactId>parent</artifactId>
                                              <version>1</version>
                                              <packaging>pom</packaging>
                                              <properties>
                                                <project.build.release.version>25</project.build.release.version>
                                              </properties>
                                              <modules>
                                                <module>child</module>
                                              </modules>
                                              <build>
                                                <pluginManagement>
                                                  <plugins>
                                                    <plugin>
                                                      <groupId>org.apache.maven.plugins</groupId>
                                                      <artifactId>maven-compiler-plugin</artifactId>
                                                      <version>3.11.0</version>
                                                      <configuration>
                                                        <release>${project.build.release.version}</release>
                                                      </configuration>
                                                    </plugin>
                                                  </plugins>
                                                </pluginManagement>
                                              </build>
                                            </project>
                                            """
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
                                                    </project>
                                                    """
                                    )
                            )
                    )
            );
        }

        @Test
        void mavenSourceTargetInParentPluginManagement() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(25)),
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
                                                      <version>3.1</version>
                                                      <configuration>
                                                        <source>1.6</source>
                                                        <target>1.6</target>
                                                      </configuration>
                                                    </plugin>
                                                  </plugins>
                                                </pluginManagement>
                                              </build>
                                            </project>
                                            """,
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
                                                      <version>3.1</version>
                                                      <configuration>
                                                        <release>25</release>
                                                      </configuration>
                                                    </plugin>
                                                  </plugins>
                                                </pluginManagement>
                                              </build>
                                            </project>
                                            """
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
                                                    </project>
                                                    """
                                    )
                            )
                    )
            );
        }

        @Test
        void mavenCompilerPropertiesInParentWithTestSourceTarget() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(25)),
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
                                              <properties>
                                                <maven.compiler.target>1.8</maven.compiler.target>
                                                <maven.compiler.source>1.8</maven.compiler.source>
                                                <maven.compiler.testTarget>1.8</maven.compiler.testTarget>
                                                <maven.compiler.testSource>1.8</maven.compiler.testSource>
                                              </properties>
                                              <modules>
                                                <module>child</module>
                                              </modules>
                                              <build>
                                                <pluginManagement>
                                                  <plugins>
                                                    <plugin>
                                                      <groupId>org.apache.maven.plugins</groupId>
                                                      <artifactId>maven-compiler-plugin</artifactId>
                                                      <version>3.11.0</version>
                                                      <configuration>
                                                        <source>${maven.compiler.source}</source>
                                                        <target>${maven.compiler.target}</target>
                                                        <testSource>${maven.compiler.testSource}</testSource>
                                                        <testTarget>${maven.compiler.testTarget}</testTarget>
                                                      </configuration>
                                                    </plugin>
                                                  </plugins>
                                                </pluginManagement>
                                              </build>
                                            </project>
                                            """,
                                    spec -> spec.after(actual -> assertThat(actual)
                                            .doesNotContain("1.8")
                                            .contains("25")
                                            .actual())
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
                                                    </project>
                                                    """
                                    )
                            )
                    )
            );
        }
    }

    @Nested
    @SuppressWarnings("GroovyAssignabilityCheck")
    class Gradle {
        @Test
        void gradleUpgradeFromJava11ToJava17() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(17)),
                    buildGradle(
                            //language=groovy
                            """
                                    java {
                                      toolchain {
                                        languageVersion = JavaLanguageVersion.of(11)
                                      }
                                    }
                                    """,
                            //language=groovy
                            """
                                    java {
                                      toolchain {
                                        languageVersion = JavaLanguageVersion.of(17)
                                      }
                                    }
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "11.0.15+10", "11.0.15+10"))
                    )
            );
        }

        @Test
        void gradleSourceTargetFromJava11ToJava17() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(17)),
                    buildGradle(
                            //language=groovy
                            """
                                    java {
                                      sourceCompatibility = 11
                                      targetCompatibility = 11
                                    }
                                    """,
                            //language=groovy
                            """
                                    java {
                                      sourceCompatibility = 17
                                      targetCompatibility = 17
                                    }
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "11.0.15+10", "11.0.15+10"))
                    )
            );
        }

        @Test
        void gradleSourceTargetFromJava11ToJava21ThroughEnum() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(21)),
                    buildGradle(
                            //language=groovy
                            """
                                    java {
                                      sourceCompatibility = JavaVersion.VERSION_11
                                      targetCompatibility = JavaVersion.VERSION_11
                                    }
                                    """,
                            //language=groovy
                            """
                                    java {
                                      sourceCompatibility = JavaVersion.VERSION_21
                                      targetCompatibility = JavaVersion.VERSION_21
                                    }
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "11.0.15+10", "11.0.15+10"))
                    )
            );
        }

        @Test
        void gradleNoChangeIfUpgradeFromJava11ToJava8() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaVersion(8)),
                    buildGradle(
                            //language=groovy
                            """
                                    java {
                                      toolchain {
                                        languageVersion = JavaLanguageVersion.of(11)
                                      }
                                    }
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "11.0.15+10", "11.0.15+10"))
                    )
            );
        }
    }

    @Nested
    class Markers {
        @Test
        void upgradeJavaVersionTo17From11() {
            rewriteRun(
                    spec -> spec.recipe(new CompositeRecipe(List.of(new UpgradeJavaVersion(17), new AboutJavaVersion(null)))),
                    java(
                            //language=java
                            """
                                    class Test {
                                    }
                                    """,
                            //language=java
                            """
                                    /*~~(Java version: 17)~~>*/class Test {
                                    }
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "11.0.15+10", "11.0.15+10"))
                    )
            );
        }

        @Test
        void upgradeJavaVersionTo11From8() {
            rewriteRun(
                    spec -> spec.recipe(new CompositeRecipe(List.of(new UpgradeJavaVersion(11), new AboutJavaVersion(null)))),
                    java(
                            //language=java
                            """
                                    class Test {
                                    }
                                    """,
                            //language=java
                            """
                                    /*~~(Java version: 11)~~>*/class Test {
                                    }
                                    """,
                            spec -> spec.markers(new JavaVersion(UUID.randomUUID(), "", "", "1.8.0+x", ""))
                    )
            );
        }

        @Test
        void upgradeAllThatNeedUpgrading() {
            rewriteRun(
                    spec -> spec.recipes(new UpgradeJavaVersion(11), new AboutJavaVersion(null)),
                    version(
                            java(
                                    //language=java
                                    """
                                            class Test {
                                            }
                                            """,
                                    //language=java
                                    """
                                            /*~~(Java version: 11)~~>*/class Test {
                                            }
                                            """
                            ),
                            8
                    ),
                    version(
                            //language=java
                            java(
                                    """
                                            class Test2 {
                                            }
                                            """,
                                    """
                                            /*~~(Java version: 11)~~>*/class Test2 {
                                            }
                                            """
                            ),
                            11
                    ),
                    version(
                            java(
                                    //language=java
                                    """
                                            class Test3 {
                                            }
                                            """,
                                    //language=java
                                    """
                                            /*~~(Java version: 17)~~>*/class Test3 {
                                            }
                                            """
                            ),
                            17
                    )
            );
        }

        @Test
        void upgradeAllThatNeedUpgradingNewestFirst() {
            rewriteRun(
                    spec -> spec.recipes(new UpgradeJavaVersion(11), new AboutJavaVersion(null)),
                    version(
                            java(
                                    //language=java
                                    """
                                            class Test {
                                            }
                                            """,
                                    //language=java
                                    """
                                            /*~~(Java version: 17)~~>*/class Test {
                                            }
                                            """
                            ),
                            17
                    ),
                    version(
                            java(
                                    //language=java
                                    """
                                            class Test2 {
                                            }
                                            """,
                                    """
                                            /*~~(Java version: 11)~~>*/class Test2 {
                                            }
                                            """
                            ),
                            11
                    ),
                    version(
                            java(
                                    //language=java
                                    """
                                            class Test3 {
                                            }
                                            """,
                                    //language=java
                                    """
                                            /*~~(Java version: 11)~~>*/class Test3 {
                                            }
                                            """
                            ),
                            8
                    )
            );
        }
    }

    @Test
    void upgradesGitLabCiImages() {
        rewriteRun(
                yaml(
                        """
                                build:
                                  image: maven:3.9-eclipse-temurin-17
                                  services:
                                    - postgres:16
                                test:
                                  image: eclipse-temurin:21-jdk
                                package:
                                  image: gradle:8-jdk17
                                """,
                        """
                                build:
                                  image: maven:3.9-eclipse-temurin-25
                                  services:
                                    - postgres:16
                                test:
                                  image: eclipse-temurin:25-jdk
                                package:
                                  image: gradle:9-jdk25
                                """,
                        spec -> spec.path(".gitlab-ci.yml")
                )
        );
    }

    @Test
    void upgradesBitbucketPipelinesImagesAlongsidePom() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                  <modelVersion>4.0.0</modelVersion>
                                  <groupId>com.mycompany.app</groupId>
                                  <artifactId>my-app</artifactId>
                                  <version>1</version>
                                  <properties>
                                    <maven.compiler.release>17</maven.compiler.release>
                                  </properties>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                  <modelVersion>4.0.0</modelVersion>
                                  <groupId>com.mycompany.app</groupId>
                                  <artifactId>my-app</artifactId>
                                  <version>1</version>
                                  <properties>
                                    <maven.compiler.release>25</maven.compiler.release>
                                  </properties>
                                </project>
                                """
                ),
                yaml(
                        """
                                image: maven:3.9-eclipse-temurin-17
                                pipelines:
                                  default:
                                    - step:
                                        script:
                                          - mvn verify
                                """,
                        """
                                image: maven:3.9-eclipse-temurin-25
                                pipelines:
                                  default:
                                    - step:
                                        script:
                                          - mvn verify
                                """,
                        spec -> spec.path("bitbucket-pipelines.yml")
                )
        );
    }
}
