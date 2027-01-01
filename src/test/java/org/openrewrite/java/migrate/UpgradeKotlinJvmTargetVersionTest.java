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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.maven.Assertions.pomXml;

class UpgradeKotlinJvmTargetVersionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeKotlinJvmTargetVersion(21));
    }

    @DocumentExample
    @Issue("https://github.com/moderneinc/customer-requests/issues/2439")
    @Test
    void upgradesKotlinMavenPluginJvmTarget() {
        rewriteRun(
          pomXml(
            //language=xml
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <version>1.9.24</version>
                              <configuration>
                                  <jvmTarget>11</jvmTarget>
                                  <args>
                                      <arg>-Xjsr305=strict</arg>
                                  </args>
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
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <version>1.9.24</version>
                              <configuration>
                                  <jvmTarget>21</jvmTarget>
                                  <args>
                                      <arg>-Xjsr305=strict</arg>
                                  </args>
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
    void upgradesGradleGroovyKotlinOptionsJvmTarget() {
        rewriteRun(
          buildGradle(
            """
              plugins {
                  id 'org.jetbrains.kotlin.jvm' version '1.9.24'
              }
              tasks.withType(org.jetbrains.kotlin.gradle.tasks.KotlinCompile).configureEach {
                  kotlinOptions {
                      jvmTarget = '11'
                  }
              }
              """,
            """
              plugins {
                  id 'org.jetbrains.kotlin.jvm' version '1.9.24'
              }
              tasks.withType(org.jetbrains.kotlin.gradle.tasks.KotlinCompile).configureEach {
                  kotlinOptions {
                      jvmTarget = '21'
                  }
              }
              """
          )
        );
    }

    @Test
    void preservesGroovyDoubleQuoteStyle() {
        rewriteRun(
          buildGradle(
            """
              plugins {
                  id 'org.jetbrains.kotlin.jvm' version '1.9.24'
              }
              tasks.withType(org.jetbrains.kotlin.gradle.tasks.KotlinCompile).configureEach {
                  kotlinOptions {
                      jvmTarget = "11"
                  }
              }
              """,
            """
              plugins {
                  id 'org.jetbrains.kotlin.jvm' version '1.9.24'
              }
              tasks.withType(org.jetbrains.kotlin.gradle.tasks.KotlinCompile).configureEach {
                  kotlinOptions {
                      jvmTarget = "21"
                  }
              }
              """
          )
        );
    }

    @Test
    void upgradesGradleKotlinDslCompilerOptionsJvmTarget() {
        rewriteRun(
          buildGradleKts(
            """
              import org.jetbrains.kotlin.gradle.dsl.JvmTarget

              plugins {
                  kotlin("jvm") version "1.9.24"
              }
              kotlin {
                  compilerOptions {
                      jvmTarget = JvmTarget.JVM_11
                  }
              }
              """,
            """
              import org.jetbrains.kotlin.gradle.dsl.JvmTarget

              plugins {
                  kotlin("jvm") version "1.9.24"
              }
              kotlin {
                  compilerOptions {
                      jvmTarget = JvmTarget.JVM_21
                  }
              }
              """
          )
        );
    }

    @Test
    void bumpStringJvmTargetInsideLegacyKotlinOptions() {
        // In the legacy `kotlinOptions` block `jvmTarget` is a String, so bumping the string value is correct.
        rewriteRun(
          buildGradleKts(
            """
              plugins {
                  kotlin("jvm") version "1.9.24"
              }
              tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
                  kotlinOptions {
                      jvmTarget = "11"
                  }
              }
              """,
            """
              plugins {
                  kotlin("jvm") version "1.9.24"
              }
              tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
                  kotlinOptions {
                      jvmTarget = "21"
                  }
              }
              """
          )
        );
    }

    @Test
    void bumpJavaVersionConstantInsideLegacyKotlinOptions() {
        // Spring Initializr's Kotlin builds wrote the target as a `JavaVersion` constant
        rewriteRun(
          buildGradleKts(
            """
              plugins {
                  kotlin("jvm") version "2.2.21"
              }
              tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
                  kotlinOptions {
                      jvmTarget = JavaVersion.VERSION_11.toString()
                  }
              }
              """,
            """
              plugins {
                  kotlin("jvm") version "2.2.21"
              }
              tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
                  kotlinOptions {
                      jvmTarget = JavaVersion.VERSION_21.toString()
                  }
              }
              """
          )
        );
    }

    @Test
    void bumpJavaVersionConstantInsideGroovyKotlinOptions() {
        rewriteRun(
          buildGradle(
            """
              plugins {
                  id 'org.jetbrains.kotlin.jvm' version '2.2.21'
              }
              compileKotlin {
                  kotlinOptions {
                      jvmTarget = JavaVersion.VERSION_1_8.toString()
                  }
              }
              """,
            """
              plugins {
                  id 'org.jetbrains.kotlin.jvm' version '2.2.21'
              }
              compileKotlin {
                  kotlinOptions {
                      jvmTarget = JavaVersion.VERSION_21.toString()
                  }
              }
              """
          )
        );
    }

    @CsvSource({"1.9.25, 21", "2.1.20, 23", "2.3.0, 25"})
    @ParameterizedTest
    void upTheTargetThatMavenCompilerSupports(String kotlinVersion, String jvmTarget) {
        rewriteRun(
          spec -> spec.recipe(new UpgradeKotlinJvmTargetVersion(25)),
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <properties>
                      <kotlin.version>%s</kotlin.version>
                  </properties>
                  <build>
                      <pluginManagement>
                          <plugins>
                              <plugin>
                                  <groupId>org.jetbrains.kotlin</groupId>
                                  <artifactId>kotlin-maven-plugin</artifactId>
                                  <version>${kotlin.version}</version>
                              </plugin>
                          </plugins>
                      </pluginManagement>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <configuration>
                                  <jvmTarget>11</jvmTarget>
                              </configuration>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """.formatted(kotlinVersion),
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <properties>
                      <kotlin.version>%s</kotlin.version>
                  </properties>
                  <build>
                      <pluginManagement>
                          <plugins>
                              <plugin>
                                  <groupId>org.jetbrains.kotlin</groupId>
                                  <artifactId>kotlin-maven-plugin</artifactId>
                                  <version>${kotlin.version}</version>
                              </plugin>
                          </plugins>
                      </pluginManagement>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <configuration>
                                  <jvmTarget>%s</jvmTarget>
                              </configuration>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """.formatted(kotlinVersion, jvmTarget)
          )
        );
    }

    @Test
    void jvmTargetPropertyOfMaven() {
        rewriteRun(
          spec -> spec.recipe(new UpgradeKotlinJvmTargetVersion(25)),
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <properties>
                      <kotlin.compiler.jvmTarget>11</kotlin.compiler.jvmTarget>
                  </properties>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <version>2.1.20</version>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """,
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <properties>
                      <kotlin.compiler.jvmTarget>23</kotlin.compiler.jvmTarget>
                  </properties>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <version>2.1.20</version>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """
          )
        );
    }

    @Test
    void jvmTargetInExecutionsOfMaven() {
        rewriteRun(
          spec -> spec.recipe(new UpgradeKotlinJvmTargetVersion(25)),
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <version>2.1.20</version>
                              <executions>
                                  <execution>
                                      <id>compile</id>
                                      <goals>
                                          <goal>compile</goal>
                                      </goals>
                                      <configuration>
                                          <jvmTarget>11</jvmTarget>
                                      </configuration>
                                  </execution>
                                  <execution>
                                      <id>test-compile</id>
                                      <goals>
                                          <goal>test-compile</goal>
                                      </goals>
                                      <configuration>
                                          <jvmTarget>11</jvmTarget>
                                      </configuration>
                                  </execution>
                              </executions>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """,
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <build>
                      <plugins>
                          <plugin>
                              <groupId>org.jetbrains.kotlin</groupId>
                              <artifactId>kotlin-maven-plugin</artifactId>
                              <version>2.1.20</version>
                              <executions>
                                  <execution>
                                      <id>compile</id>
                                      <goals>
                                          <goal>compile</goal>
                                      </goals>
                                      <configuration>
                                          <jvmTarget>23</jvmTarget>
                                      </configuration>
                                  </execution>
                                  <execution>
                                      <id>test-compile</id>
                                      <goals>
                                          <goal>test-compile</goal>
                                      </goals>
                                      <configuration>
                                          <jvmTarget>23</jvmTarget>
                                      </configuration>
                                  </execution>
                              </executions>
                          </plugin>
                      </plugins>
                  </build>
              </project>
              """
          )
        );
    }

    @Test
    void jvmTargetInPluginManagementOfMaven() {
        rewriteRun(
          spec -> spec.recipe(new UpgradeKotlinJvmTargetVersion(25)),
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <build>
                      <pluginManagement>
                          <plugins>
                              <plugin>
                                  <groupId>org.jetbrains.kotlin</groupId>
                                  <artifactId>kotlin-maven-plugin</artifactId>
                                  <version>2.1.20</version>
                                  <configuration>
                                      <jvmTarget>11</jvmTarget>
                                  </configuration>
                              </plugin>
                          </plugins>
                      </pluginManagement>
                  </build>
              </project>
              """,
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>1.0.0</version>
                  <build>
                      <pluginManagement>
                          <plugins>
                              <plugin>
                                  <groupId>org.jetbrains.kotlin</groupId>
                                  <artifactId>kotlin-maven-plugin</artifactId>
                                  <version>2.1.20</version>
                                  <configuration>
                                      <jvmTarget>23</jvmTarget>
                                  </configuration>
                              </plugin>
                          </plugins>
                      </pluginManagement>
                  </build>
              </project>
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void doNotDowngradeGradleGroovy() {
            rewriteRun(
              buildGradle(
                """
                  plugins {
                      id 'org.jetbrains.kotlin.jvm' version '2.0.0'
                  }
                  tasks.withType(org.jetbrains.kotlin.gradle.tasks.KotlinCompile).configureEach {
                      kotlinOptions {
                          jvmTarget = '25'
                      }
                  }
                  """
              )
            );
        }

        @Test
        void doNotChangeGradleGroovyJvmTargetOutsideKotlinBlock() {
            rewriteRun(
              buildGradle(
                """
                  plugins {
                      id 'org.jetbrains.kotlin.jvm' version '1.9.24'
                  }
                  ext {
                      jvmTarget = '11'
                  }
                  """
              )
            );
        }

        @Test
        void doNotDowngradeGradleKotlinDsl() {
            rewriteRun(
              buildGradleKts(
                """
                  import org.jetbrains.kotlin.gradle.dsl.JvmTarget

                  plugins {
                      kotlin("jvm") version "2.0.0"
                  }
                  kotlin {
                      compilerOptions {
                          jvmTarget = JvmTarget.JVM_25
                      }
                  }
                  """
              )
            );
        }

        @Test
        void doNotBumpStringJvmTargetInsideCompilerOptions() {
            // A String `jvmTarget` is invalid inside `compilerOptions` (it is a `Property<JvmTarget>`). Bumping the
            // number would leave a still-non-compiling String assignment, so leave this already-invalid input alone;
            // `UseJvmTargetProviderSyntax` is responsible for converting it to the provider form.
            rewriteRun(
              buildGradleKts(
                """
                  plugins {
                      kotlin("jvm") version "1.9.24"
                  }
                  kotlin {
                      compilerOptions {
                          jvmTarget = "11"
                      }
                  }
                  """
              )
            );
        }

        @Test
        void doNotDowngradeJavaVersionConstant() {
            rewriteRun(
              buildGradleKts(
                """
                  plugins {
                      kotlin("jvm") version "2.2.21"
                  }
                  tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
                      kotlinOptions {
                          jvmTarget = JavaVersion.VERSION_25.toString()
                      }
                  }
                  """
              )
            );
        }

        @Test
        void doNotChangeGradleKotlinDslJvmTargetOutsideKotlinBlock() {
            rewriteRun(
              buildGradleKts(
                """
                  plugins {
                      kotlin("jvm") version "1.9.24"
                  }
                  val jvmTarget = "11"
                  """
              )
            );
        }

        @Test
        void doNotDowngradeMaven() {
            rewriteRun(
              pomXml(
                //language=xml
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>org.example</groupId>
                      <artifactId>demo</artifactId>
                      <version>1.0.0</version>
                      <build>
                          <plugins>
                              <plugin>
                                  <groupId>org.jetbrains.kotlin</groupId>
                                  <artifactId>kotlin-maven-plugin</artifactId>
                                  <version>2.0.0</version>
                                  <configuration>
                                      <jvmTarget>25</jvmTarget>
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
        void doNotChangeNonKotlinMavenPlugin() {
            rewriteRun(
              pomXml(
                //language=xml
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>org.example</groupId>
                      <artifactId>demo</artifactId>
                      <version>1.0.0</version>
                      <build>
                          <plugins>
                              <plugin>
                                  <groupId>org.apache.maven.plugins</groupId>
                                  <artifactId>maven-compiler-plugin</artifactId>
                                  <configuration>
                                      <jvmTarget>11</jvmTarget>
                                  </configuration>
                              </plugin>
                          </plugins>
                      </build>
                  </project>
                  """
              )
            );
        }
    }
}
