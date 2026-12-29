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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class JavaxPersistenceToJakartaPersistenceTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "javax.persistence-api-2.2"))
          .recipeFromResource(
            "/META-INF/rewrite/jakarta-ee-9.yml",
            "org.openrewrite.java.migrate.jakarta.JavaxPersistenceToJakartaPersistence");
    }

    @DocumentExample
    @Test
    void switchesJavaxPersistenceApiDependencyToJakartaPersistenceApiDependency() {
        rewriteRun(
          mavenProject(
            "Sample",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>demo</artifactId>
                    <version>0.0.1-SNAPSHOT</version>
                    <dependencies>
                        <dependency>
                            <groupId>javax.persistence</groupId>
                            <artifactId>javax.persistence-api</artifactId>
                            <version>2.2</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(pom -> assertThat( pom )
                          .doesNotContain( "javax.persistence" )
                          .containsPattern(
                                  """
                                  <groupId>jakarta\\.persistence</groupId>\\s*\
                                  <artifactId>jakarta\\.persistence-api</artifactId>\\s*\
                                  <version>3\\.0\\.\\d+</version>""" ).actual())
            )
          ),
          srcMainJava(
            //language=java
            java(
              """
                import javax.persistence.EntityManagerFactory;
                public class TestApplication {
                }
                """,
              """
                import jakarta.persistence.EntityManagerFactory;
                public class TestApplication {
                }
                """
            )
          )
        );
    }

    @Test
    void addsJakartaPersistenceApiDependencyWhenNoExplicitPersistenceDependencyDeclared() {
        rewriteRun(
          mavenProject(
            "Sample",
            srcMainJava(
              //language=java
              java(
                """
                  import javax.persistence.EntityManagerFactory;
                  public class TestApplication {
                  }
                  """,
                """
                  import jakarta.persistence.EntityManagerFactory;
                  public class TestApplication {
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>demo</artifactId>
                    <version>0.0.1-SNAPSHOT</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.springframework.boot</groupId>
                            <artifactId>spring-boot</artifactId>
                            <version>2.1.9.RELEASE</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(pom -> assertThat( pom )
                          .containsPattern(
                                  """
                                  <groupId>jakarta\\.persistence</groupId>\\s*\
                                  <artifactId>jakarta\\.persistence-api</artifactId>\\s*\
                                  <version>3\\.0\\.\\d+</version>""" ).actual())
            )
          )
        );
    }

    @CsvSource({
      "javax.persistence, persistence-api, 1.0.2",
      "org.hibernate.javax.persistence, hibernate-jpa-2.0-api, 1.0.1.Final",
      "org.hibernate.javax.persistence, hibernate-jpa-2.1-api, 1.0.0.Final",
    })
    @ParameterizedTest
    void replaceLegacyPersistenceApiArtifacts(String groupId, String artifactId, String version) {
        rewriteRun(
          //language=xml
          pomXml(
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>0.0.1-SNAPSHOT</version>
                  <dependencies>
                      <dependency>
                          <groupId>%s</groupId>
                          <artifactId>%s</artifactId>
                          <version>%s</version>
                      </dependency>
                  </dependencies>
              </project>
              """.formatted(groupId, artifactId, version),
            """
              <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.example</groupId>
                  <artifactId>demo</artifactId>
                  <version>0.0.1-SNAPSHOT</version>
                  <dependencies>
                      <dependency>
                          <groupId>jakarta.persistence</groupId>
                          <artifactId>jakarta.persistence-api</artifactId>
                          <version>3.0.0</version>
                      </dependency>
                  </dependencies>
              </project>
              """
          )
        );
    }
}
