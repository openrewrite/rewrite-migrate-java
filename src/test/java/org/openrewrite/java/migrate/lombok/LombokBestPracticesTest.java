/*
 * Copyright 2025 the original author or authors.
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
package org.openrewrite.java.migrate.lombok;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;

class LombokBestPracticesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.lombok.LombokBestPractices");
    }

    @DocumentExample
    @Test
    void providedScope() {
        rewriteRun(
          mavenProject("project",
            pomXml(
              //language=xml
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>example</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.projectlombok</groupId>
                            <artifactId>lombok</artifactId>
                            <version>1.18.6</version>
                        </dependency>
                        <dependency>
                            <groupId>org.projectlombok</groupId>
                            <artifactId>lombok-mapstruct-binding</artifactId>
                            <version>0.2.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(pom ->
                assertThat(pom)
                  .containsPattern("1.[1-9]\\d+(.\\d+)?")
                  .containsPattern("<annotationProcessorPaths>(.|\\n)*<path>(.|\\n)*<groupId>org.projectlombok")
                  .containsPattern("<annotationProcessorPaths>(.|\\n)*<path>(.|\\n)*<artifactId>lombok")
                  .actual()
              )
            )
          )
        );
    }

    @Test
    void addCheckReturnValueAnnotationToLombokConfig() {
        rewriteRun(
          text(
            """
              config.stopBubbling = true
              lombok.val.flagUsage = error
              lombok.var.flagUsage = error
              """,
            """
              config.stopBubbling = true
              lombok.val.flagUsage = error
              lombok.var.flagUsage = error
              lombok.checkReturnValueAnnotation += lombok
              """,
            spec -> spec.path("lombok.config").noTrim()
          )
        );
    }

    @Test
    void addFlagUsageToLombokConfig() {
        rewriteRun(
          text(
            """
              config.stopBubbling = true
              lombok.checkReturnValueAnnotation += lombok
              """,
            """
              config.stopBubbling = true
              lombok.checkReturnValueAnnotation += lombok
              lombok.val.flagUsage = error
              lombok.var.flagUsage = error
              """,
            spec -> spec.path("lombok.config").noTrim()
          )
        );
    }

    @Test
    void retainExistingCheckReturnValueAnnotation() {
        rewriteRun(
          text(
            """
              lombok.checkReturnValueAnnotation += lombok
              """,
            """
              lombok.checkReturnValueAnnotation += lombok
              lombok.val.flagUsage = error
              lombok.var.flagUsage = error
              """,
            spec -> spec.path("lombok.config").noTrim()
          )
        );
    }

    @Test
    void excludeTransitiveLombok() {
        //language=xml
        rewriteRun(
          mavenProject(
            "parent",
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>parent</artifactId>
                    <version>1.0.0</version>
                    <packaging>pom</packaging>
                    <modules>
                        <module>library</module>
                        <module>project</module>
                    </modules>
                </project>
                """
            ),
            mavenProject("library",
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                        <groupId>com.example</groupId>
                        <artifactId>parent</artifactId>
                        <version>1.0.0</version>
                      </parent>
                      <artifactId>library</artifactId>
                      <dependencies>
                          <dependency>
                              <groupId>org.projectlombok</groupId>
                              <artifactId>lombok</artifactId>
                              <version>1.18.6</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """,
                SourceSpec::skip // Keep as is, such that we trigger exclude below
              )
            ),
            mavenProject("project",
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                        <groupId>com.example</groupId>
                        <artifactId>parent</artifactId>
                        <version>1.0.0</version>
                      </parent>
                      <artifactId>project</artifactId>
                      <dependencies>
                          <dependency>
                              <groupId>com.example</groupId>
                              <artifactId>library</artifactId>
                              <version>1.0.0</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """,
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                        <groupId>com.example</groupId>
                        <artifactId>parent</artifactId>
                        <version>1.0.0</version>
                      </parent>
                      <artifactId>project</artifactId>
                      <dependencies>
                          <dependency>
                              <groupId>com.example</groupId>
                              <artifactId>library</artifactId>
                              <version>1.0.0</version>
                              <exclusions>
                                  <exclusion>
                                      <groupId>org.projectlombok</groupId>
                                      <artifactId>lombok</artifactId>
                                  </exclusion>
                              </exclusions>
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
    void addLombokToModuleThatUsedItTransitively() {
        rewriteRun(
          spec -> spec.parser(JavaParser.fromJavaVersion().classpath("lombok"))
            // The annotation processor follows in the second cycle, as it is only added next to a direct dependency
            .expectedCyclesThatMakeChanges(2),
          mavenProject("parent",
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>parent</artifactId>
                    <version>1.0.0</version>
                    <packaging>pom</packaging>
                    <modules>
                        <module>library</module>
                        <module>project</module>
                    </modules>
                </project>
                """,
              SourceSpec::skip
            ),
            mavenProject("library",
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                          <groupId>com.example</groupId>
                          <artifactId>parent</artifactId>
                          <version>1.0.0</version>
                      </parent>
                      <artifactId>library</artifactId>
                      <dependencies>
                          <dependency>
                              <groupId>org.projectlombok</groupId>
                              <artifactId>lombok</artifactId>
                              <version>1.18.6</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """,
                SourceSpec::skip
              )
            ),
            mavenProject("project",
              srcMainJava(
                java(
                  """
                    @lombok.ToString
                    class A {
                    }
                    """
                )
              ),
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                          <groupId>com.example</groupId>
                          <artifactId>parent</artifactId>
                          <version>1.0.0</version>
                      </parent>
                      <artifactId>project</artifactId>
                      <dependencies>
                          <dependency>
                              <groupId>com.example</groupId>
                              <artifactId>library</artifactId>
                              <version>1.0.0</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """,
                spec -> spec.after(actual -> assertThat(actual)
                  .containsPattern("<artifactId>lombok</artifactId>\\s*<version>1\\.18\\.[0-9]+</version>\\s*<scope>provided</scope>")
                  .contains("<annotationProcessorPaths>")
                  .doesNotContain("<exclusion>")
                  .actual())
              )
            )
          )
        );
    }

    @Test
    void keepInheritedLombok() {
        rewriteRun(
          spec -> spec.parser(JavaParser.fromJavaVersion().classpath("lombok")),
          mavenProject("parent",
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>parent</artifactId>
                    <version>1.0.0</version>
                    <packaging>pom</packaging>
                    <modules>
                        <module>project</module>
                    </modules>
                    <dependencies>
                        <dependency>
                            <groupId>org.projectlombok</groupId>
                            <artifactId>lombok</artifactId>
                            <version>1.18.42</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(actual -> assertThat(actual)
                .contains("<scope>provided</scope>")
                .actual())
            ),
            mavenProject("project",
              srcMainJava(
                java(
                  """
                    @lombok.ToString
                    class A {
                    }
                    """
                )
              ),
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                          <groupId>com.example</groupId>
                          <artifactId>parent</artifactId>
                          <version>1.0.0</version>
                      </parent>
                      <artifactId>project</artifactId>
                  </project>
                  """
              )
            )
          )
        );
    }
}
