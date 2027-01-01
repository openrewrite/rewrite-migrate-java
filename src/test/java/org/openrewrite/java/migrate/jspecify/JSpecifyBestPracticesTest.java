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
package org.openrewrite.java.migrate.jspecify;

import org.junit.jupiter.api.Test;
import org.junitpioneer.jupiter.ExpectedToFail;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

@SuppressWarnings("NotNullFieldNotInitialized")
class JSpecifyBestPracticesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipeFromResource("/META-INF/rewrite/jspecify.yml", "org.openrewrite.java.jspecify.JSpecifyBestPractices")
          .parser(JavaParser.fromJavaVersion().classpath(ListUtils.concatAll(
            JavaParser.dependenciesFromClasspath(
              "jsr305",
              "jspecify",
              "annotations"),
            JavaParser.dependenciesFromResources(new InMemoryExecutionContext(),
              "jakarta.annotation-api",
              "spring-core",
              "micronaut-core",
              "spotbugs-annotations"))));
    }

    @DocumentExample
    @Test
    void migrateFromJavaxAnnotationApiToJspecify() {
        rewriteRun(
          mavenProject("foo",
            srcMainJava(
              //language=java
              java(
                """
                  import javax.annotation.Nonnull;
                  import javax.annotation.Nullable;
                  import javax.annotation.CheckForNull;

                  public class Test {
                      @Nonnull
                      public String field1;
                      @Nullable
                      public String field2;
                      @Nullable
                      public Foo.Bar foobar;
                      @CheckForNull
                      public String checked;
                  }

                  interface Foo {
                    class Bar {
                      @Nonnull
                      public String barField;
                    }
                  }
                  """,
                """
                  import org.jspecify.annotations.NonNull;
                  import org.jspecify.annotations.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      public Foo.@Nullable Bar foobar;
                      @Nullable
                      public String checked;
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """
              ),
              //language=java
              java(
                """
                  @ParametersAreNonnullByDefault
                  package org.openrewrite.example;

                  import javax.annotation.ParametersAreNonnullByDefault;
                  """,
                """
                  @NullMarked
                  package org.openrewrite.example;

                  import org.jspecify.annotations.NullMarked;
                  """,
                spec -> spec.path("src/main/java/org/openrewrite/example/package-info.java")
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>javax.annotation</groupId>
                            <artifactId>javax.annotation-api</artifactId>
                            <version>1.3.2</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>javax.annotation</groupId>
                            <artifactId>javax.annotation-api</artifactId>
                            <version>1.3.2</version>
                        </dependency>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Test
    void javaxNonnullWhen() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.annotation.Nonnull;
              import javax.annotation.meta.When;

              class Foo {
                  @Nonnull(when = When.MAYBE)
                  String maybe;

                  @Nonnull(when = When.NEVER)
                  String never;

                  @Nonnull(when = When.ALWAYS)
                  public String always(@Nonnull(when = When.UNKNOWN) String unknown, @Nonnull String b) {
                      return b;
                  }
              }
              """,
            """
              import org.jspecify.annotations.NonNull;
              import org.jspecify.annotations.Nullable;

              class Foo {
                  @Nullable
                  String maybe;

                  @Nullable
                  String never;

                  @NonNull
                  public String always(@Nullable String unknown, @NonNull String b) {
                      return b;
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/934")
    @Test
    void existingJSpecifyArrayOfNullableElementsNotAffected() {
        rewriteRun(
          mavenProject("foo",
            srcMainJava(
              //language=java
              java(
                """
                  import javax.annotation.Nullable;

                  class Legacy {
                      @Nullable
                      public String[] bar() {
                          return null;
                      }
                  }
                  """,
                """
                  import org.jspecify.annotations.Nullable;

                  class Legacy {
                      public String @Nullable[] bar() {
                          return null;
                      }
                  }
                  """
              ),
              //language=java
              java(
                """
                  import org.jspecify.annotations.Nullable;

                  class Modern {
                      @Nullable String[] arrayOfNullableStrings;

                      public @Nullable String[] bar() {
                          return arrayOfNullableStrings;
                      }

                      public void baz(@Nullable String[] a) {
                      }
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>javax.annotation</groupId>
                            <artifactId>javax.annotation-api</artifactId>
                            <version>1.3.2</version>
                        </dependency>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/1199")
    @Test
    void doNotDuplicateNullableWhenSeveralAnnotationsMapToJspecify() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.annotation.CheckForNull;
              import javax.annotation.Nullable;

              class Foo {
                  @Nullable
                  @CheckForNull
                  private String field;

                  public void bar(@Nullable @org.jetbrains.annotations.Nullable String baz) {
                  }
              }
              """,
            """
              import org.jspecify.annotations.Nullable;

              class Foo {
                  @Nullable
                  private String field;

                  public void bar(@Nullable String baz) {
                  }
              }
              """
          )
        );
    }

    @Test
    void jetbrainsAnnotationMethodWithVoidReturnType() {
        rewriteRun(
          //language=java
          java(
            """
              class Foo {
                  @org.jetbrains.annotations.Nullable
                  public void bar(int i) {
                  }
              }
              """,
            """
              class Foo {
                  public void bar(int i) {
                  }
              }
              """
          )
        );
    }

    @Test
    void jakartaAnnotationMethodWithVoidReturnType() {
        rewriteRun(
          //language=java
          java(
            """
              class Foo {
                  @jakarta.annotation.Nullable
                  public void bar(int i) {
                  }
              }
              """,
            """
              class Foo {
                  public void bar(int i) {
                  }
              }
              """
          )
        );
    }

    @Test
    void javaxParametersAreNonnullByDefaultOnVoidMethodMigratedToNullMarked() {
        rewriteRun(
          //language=java
          java(
            """
              import javax.annotation.Nullable;
              import javax.annotation.ParametersAreNonnullByDefault;

              class Foo {
                  @Nullable
                  @ParametersAreNonnullByDefault
                  public void bar(String s) {
                  }
              }
              """,
            """
              import org.jspecify.annotations.NullMarked;

              class Foo {
                  @NullMarked
                  public void bar(String s) {
                  }
              }
              """
          )
        );
    }

    @Test
    void spotBugsReturnValuesAreNonnullByDefaultOnVoidMethodRetained() {
        rewriteRun(
          //language=java
          java(
            """
              import edu.umd.cs.findbugs.annotations.Nullable;
              import edu.umd.cs.findbugs.annotations.ReturnValuesAreNonnullByDefault;

              class Foo {
                  @Nullable
                  @ReturnValuesAreNonnullByDefault
                  public void bar(String s) {
                  }
              }
              """,
            """
              import edu.umd.cs.findbugs.annotations.ReturnValuesAreNonnullByDefault;

              class Foo {
                  @ReturnValuesAreNonnullByDefault
                  public void bar(String s) {
                  }
              }
              """
          )
        );
    }

    @Test
    void jakartaAnnotationOnArray() {
        rewriteRun(
          //language=java
          java(
            """
              import jakarta.annotation.Nonnull;
              import jakarta.annotation.Nullable;

              class Foo {
                  @Nullable
                  public String[] bar(@Nonnull byte[] a) {
                      return null;
                  }
              }
              """,
            """
              import org.jspecify.annotations.NonNull;
              import org.jspecify.annotations.Nullable;

              class Foo {
                  public String @Nullable[] bar(byte @NonNull[] a) {
                      return null;
                  }
              }
              """
          )
        );
    }

    @Test
    void migrateFromJakartaAnnotationApiToJspecify() {
        rewriteRun(
          mavenProject("foo",
            //language=java
            srcMainJava(
              java(
                """
                  import jakarta.annotation.Nonnull;
                  import jakarta.annotation.Nullable;

                  public class Test {
                      @Nonnull
                      public String field1;
                      @Nullable
                      public String field2;
                      @Nullable
                      public Foo.Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @Nonnull
                      public String barField;
                    }
                  }
                  """,
                """
                  import org.jspecify.annotations.NonNull;
                  import org.jspecify.annotations.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      public Foo.@Nullable Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """
              )
            )
            ,
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>jakarta.annotation</groupId>
                            <artifactId>jakarta.annotation-api</artifactId>
                            <version>3.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>jakarta.annotation</groupId>
                            <artifactId>jakarta.annotation-api</artifactId>
                            <version>3.0.0</version>
                        </dependency>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Test
    void attributesOfJetbrainsAnnotations() {
        rewriteRun(
          //language=java
          java(
            """
              import org.jetbrains.annotations.NotNull;
              import org.jetbrains.annotations.Nullable;

              class Foo {
                  @NotNull("must be set")
                  String name = "";

                  @NotNull(value = "result", exception = IllegalStateException.class)
                  public String bar(@Nullable("unknown") String a, @NotNull(exception = NullPointerException.class) String b) {
                      return b;
                  }
              }
              """,
            """
              import org.jspecify.annotations.NonNull;
              import org.jspecify.annotations.Nullable;

              class Foo {
                  @NonNull
                  String name = "";

                  @NonNull
                  public String bar(@Nullable String a, @NonNull String b) {
                      return b;
                  }
              }
              """
          )
        );
    }

    @Test
    void attributesOfMicronautAnnotations() {
        rewriteRun(
          //language=java
          java(
            """
              import io.micronaut.core.annotation.NonNull;
              import io.micronaut.core.annotation.Nullable;

              class Foo {
                  @NonNull(inherited = true)
                  public String bar(@Nullable(inherited = true) String a) {
                      return "";
                  }
              }
              """,
            """
              import org.jspecify.annotations.NonNull;
              import org.jspecify.annotations.Nullable;

              class Foo {
                  @NonNull
                  public String bar(@Nullable String a) {
                      return "";
                  }
              }
              """
          )
        );
    }

    @Test
    void migrateFromJetbrainsAnnotationsToJspecify() {
        rewriteRun(
          mavenProject("foo",
            //language=java
            srcMainJava(
              java(
                """
                  import org.jetbrains.annotations.NotNull;
                  import org.jetbrains.annotations.Nullable;

                  public class Test {
                      @NotNull
                      public String field1;
                      @Nullable
                      public String field2;
                      @Nullable
                      public Foo.Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @NotNull
                      public String barField;
                    }
                  }
                  """,
                """
                  import org.jspecify.annotations.NonNull;
                  import org.jspecify.annotations.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      public Foo.@Nullable Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.jetbrains</groupId>
                            <artifactId>annotations</artifactId>
                            <version>24.1.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.jetbrains</groupId>
                            <artifactId>annotations</artifactId>
                            <version>24.1.0</version>
                        </dependency>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/pull/602")
    @Test
    void migrateFromSpringFrameworkAnnotationsToJspecify() {
        rewriteRun(
          spec -> spec.recipeFromResource(
            "/META-INF/rewrite/jspecify.yml",
            "org.openrewrite.java.jspecify.MigrateFromSpringFrameworkAnnotations"),
          mavenProject("foo",
            //language=java
            srcMainJava(
              java(
                """
                  import org.springframework.lang.NonNull;
                  import org.springframework.lang.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      @Nullable
                      public Foo.Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """,
                """
                  import org.jspecify.annotations.NonNull;
                  import org.jspecify.annotations.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      public Foo.@Nullable Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.springframework</groupId>
                            <artifactId>spring-core</artifactId>
                            <version>6.1.13</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                        <dependency>
                            <groupId>org.springframework</groupId>
                            <artifactId>spring-core</artifactId>
                            <version>6.1.13</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @ExpectedToFail("No AddDependency guard in jspecify.yml matches a project without a prior nullness library, so the annotations just written do not resolve")
    @Issue("https://github.com/openrewrite/rewrite-migrate-java/pull/1192")
    @Test
    void addJspecifyDependencyWithoutPriorNullnessAnnotations() {
        rewriteRun(
          mavenProject("foo",
            srcMainJava(
              //language=java
              java(
                """
                  public class Test {

                      public String getString() {
                          return null;
                      }
                  }
                  """,
                """
                  import org.jspecify.annotations.Nullable;

                  public class Test {

                      public @Nullable String getString() {
                          return null;
                      }
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @ExpectedToFail("AddDependency's onlyIfUsing scans the original sources and does not see annotations inserted earlier in the same cycle; the dependency is only added in a follow-up cycle")
    @Issue("https://github.com/openrewrite/rewrite-migrate-java/pull/1192")
    @Test
    void addDependencyForAnnotationsInsertedInSameRun() {
        rewriteRun(
          spec -> spec.recipeFromYaml(
            """
              type: specs.openrewrite.org/v1beta/recipe
              name: org.openrewrite.java.jspecify.AnnotateNullableAndAddDependency
              displayName: Annotate nullable methods and add the JSpecify dependency
              description: Adds JSpecify annotations and the dependency providing them.
              recipeList:
                - org.openrewrite.staticanalysis.AnnotateNullableMethods
                - org.openrewrite.java.dependencies.AddDependency:
                    groupId: org.jspecify
                    artifactId: jspecify
                    version: 1.0.0
                    onlyIfUsing: org.jspecify.annotations.*
                    acceptTransitive: true
              """,
            "org.openrewrite.java.jspecify.AnnotateNullableAndAddDependency"),
          mavenProject("foo",
            srcMainJava(
              //language=java
              java(
                """
                  public class Test {

                      public String getString() {
                          return null;
                      }
                  }
                  """,
                """
                  import org.jspecify.annotations.Nullable;

                  public class Test {

                      public @Nullable String getString() {
                          return null;
                      }
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Test
    void migrateFromMicrometerAnnotationsToJspecify() {
        rewriteRun(
          spec -> spec
            .recipeFromResource(
              "/META-INF/rewrite/jspecify.yml",
              "org.openrewrite.java.jspecify.MigrateFromMicrometerAnnotations")
            .parser(JavaParser.fromJavaVersion().classpath(ListUtils.concatAll(
              JavaParser.dependenciesFromClasspath("jspecify"),
              JavaParser.dependenciesFromResources(new InMemoryExecutionContext(), "micrometer-core-1.15")))),
          mavenProject("foo",
            //language=java
            srcMainJava(
              java(
                """
                  import io.micrometer.core.lang.NonNull;
                  import io.micrometer.core.lang.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                  }
                  """,
                """
                  import org.jspecify.annotations.NonNull;
                  import org.jspecify.annotations.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>io.micrometer</groupId>
                            <artifactId>micrometer-core</artifactId>
                            <version>1.15.4</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>io.micrometer</groupId>
                            <artifactId>micrometer-core</artifactId>
                            <version>1.15.4</version>
                        </dependency>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Test
    void migrateFromMicronautAnnotationToJspecify() {
        rewriteRun(
          mavenProject("foo",
            //language=java
            srcMainJava(
              java(
                """
                  import io.micronaut.core.annotation.NonNull;
                  import io.micronaut.core.annotation.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      @Nullable
                      public Foo.Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """,
                """
                  import org.jspecify.annotations.NonNull;
                  import org.jspecify.annotations.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      public Foo.@Nullable Bar foobar;
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """
              )
            )
            ,
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>io.micronaut</groupId>
                            <artifactId>micronaut-core</artifactId>
                            <version>4.10.8</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>io.micronaut</groupId>
                            <artifactId>micronaut-core</artifactId>
                            <version>4.10.8</version>
                        </dependency>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }

    @Test
    void migrateFromSpotBugsAnnotationToJspecify() {
        rewriteRun(
          mavenProject("foo",
            //language=java
            srcMainJava(
              java(
                """
                  import edu.umd.cs.findbugs.annotations.CheckForNull;
                  import edu.umd.cs.findbugs.annotations.NonNull;
                  import edu.umd.cs.findbugs.annotations.Nullable;
                  import edu.umd.cs.findbugs.annotations.PossiblyNull;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      @Nullable
                      public Foo.Bar foobar;
                      @CheckForNull
                      public String checked;
                      @PossiblyNull
                      public String possibly;

                      @Nullable
                      public byte[] bytes() {
                          return null;
                      }
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """,
                """
                  import org.jspecify.annotations.NonNull;
                  import org.jspecify.annotations.Nullable;

                  public class Test {
                      @NonNull
                      public String field1;
                      @Nullable
                      public String field2;
                      public Foo.@Nullable Bar foobar;
                      @Nullable
                      public String checked;
                      @Nullable
                      public String possibly;

                      public byte @Nullable[] bytes() {
                          return null;
                      }
                  }

                  interface Foo {
                    class Bar {
                      @NonNull
                      public String barField;
                    }
                  }
                  """
              )
            ),
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>com.github.spotbugs</groupId>
                            <artifactId>spotbugs-annotations</artifactId>
                            <version>4.9.3</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example.foobar</groupId>
                    <artifactId>foobar-core</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>com.github.spotbugs</groupId>
                            <artifactId>spotbugs-annotations</artifactId>
                            <version>4.9.3</version>
                        </dependency>
                        <dependency>
                            <groupId>org.jspecify</groupId>
                            <artifactId>jspecify</artifactId>
                            <version>1.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            )
          )
        );
    }
}
