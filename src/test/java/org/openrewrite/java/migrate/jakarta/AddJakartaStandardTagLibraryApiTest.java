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
package org.openrewrite.java.migrate.jakarta;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class AddJakartaStandardTagLibraryApiTest implements RewriteTest {

    private static final String API = "jakarta\\.servlet\\.jsp\\.jstl:jakarta\\.servlet\\.jsp\\.jstl-api:3\\.0\\.\\d+";

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new AddJakartaStandardTagLibraryApi()).beforeRecipe(withToolingApi());
    }

    @DocumentExample
    @Test
    void gradle() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'war'
              }
              repositories {
                  mavenCentral()
              }
              dependencies {
                  implementation 'org.glassfish.web:jakarta.servlet.jsp.jstl:3.0.1'
              }
              """,
            spec -> spec.after(gradle -> assertThat(gradle)
              .containsPattern("    implementation ['\"]" + API + "['\"]\n")
              .contains("    implementation 'org.glassfish.web:jakarta.servlet.jsp.jstl:3.0.1'\n")
              .actual())
          )
        );
    }

    @Test
    void sameGradleConfiguration() {
        rewriteRun(
          //language=kotlin
          buildGradleKts(
            """
              plugins {
                  war
              }
              repositories {
                  mavenCentral()
              }
              dependencies {
                  runtimeOnly("org.glassfish.web:jakarta.servlet.jsp.jstl:3.0.1")
              }
              """,
            spec -> spec.after(gradle -> assertThat(gradle)
              .containsPattern("runtimeOnly\\(\"" + API + "\"\\)")
              .actual())
          )
        );
    }

    @Test
    void webModuleOfAMavenBuild() {
        rewriteRun(
          //language=xml
          pomXml(
            """
              <project>
                  <groupId>com.example</groupId>
                  <artifactId>parent</artifactId>
                  <version>1.0</version>
                  <packaging>pom</packaging>
                  <modules>
                      <module>web</module>
                  </modules>
              </project>
              """
          ),
          mavenProject("web",
            //language=xml
            pomXml(
              """
                <project>
                    <parent>
                        <groupId>com.example</groupId>
                        <artifactId>parent</artifactId>
                        <version>1.0</version>
                    </parent>
                    <artifactId>web</artifactId>
                    <packaging>war</packaging>
                    <dependencies>
                        <dependency>
                            <groupId>org.glassfish.web</groupId>
                            <artifactId>jakarta.servlet.jsp.jstl</artifactId>
                            <version>3.0.1</version>
                            <scope>runtime</scope>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(pom -> assertThat(pom)
                .containsPattern("<artifactId>jakarta\\.servlet\\.jsp\\.jstl-api</artifactId>\\s*" +
                                 "<version>3\\.0\\.\\d+</version>\\s*<scope>runtime</scope>")
                .actual())
            )
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void apiAlreadyDeclared() {
            rewriteRun(
              //language=groovy
              buildGradle(
                """
                  plugins {
                      id 'war'
                  }
                  repositories {
                      mavenCentral()
                  }
                  dependencies {
                      providedCompile 'jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api:3.0.2'
                      implementation 'org.glassfish.web:jakarta.servlet.jsp.jstl:3.0.1'
                  }
                  """
              )
            );
        }

        @Test
        void implementationThatBringsInTheApi() {
            rewriteRun(
              //language=xml
              pomXml(
                """
                  <project>
                      <groupId>com.example</groupId>
                      <artifactId>web</artifactId>
                      <version>1.0</version>
                      <dependencies>
                          <dependency>
                              <groupId>org.glassfish.web</groupId>
                              <artifactId>jakarta.servlet.jsp.jstl</artifactId>
                              <version>2.0.0</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """
              )
            );
        }

        @Test
        void noImplementation() {
            rewriteRun(
              //language=groovy
              buildGradle(
                """
                  plugins {
                      id 'war'
                  }
                  repositories {
                      mavenCentral()
                  }
                  dependencies {
                      implementation 'jakarta.servlet:jakarta.servlet-api:6.0.0'
                  }
                  """
              )
            );
        }
    }
}
