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
package org.openrewrite.java.migrate.jakarta;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.java.Assertions.srcMainResources;
import static org.openrewrite.test.SourceSpecs.text;
import static org.openrewrite.maven.Assertions.pomXml;

class JavaxValidationMigrationToJakartaValidationTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(
                Environment.builder()
                        .scanRuntimeClasspath("org.openrewrite.java.migrate")
                        .build()
                        .activateRecipes("org.openrewrite.java.migrate.jakarta.JavaxValidationMigrationToJakartaValidation")
        );
    }

    @DocumentExample
    @Test
    void javaxValidationToJakartaValidation() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(
                        //language=java
                        """
                                package javax.validation.constraints;
                                import java.lang.annotation.*;
                                @Documented
                                @Retention(RetentionPolicy.RUNTIME)
                                @Target({ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE, ElementType.CONSTRUCTOR, ElementType.PARAMETER, ElementType.TYPE_USE})
                                public @interface NotNull {
                                    String message() default "{javax.validation.constraints.NotNull.message}";
                                    Class<?>[] groups() default {};
                                    Class<?>[] payload() default {};
                                }
                                """,
                        //language=java
                        """
                                package jakarta.validation.constraints;
                                import java.lang.annotation.*;
                                @Documented
                                @Retention(RetentionPolicy.RUNTIME)
                                @Target({ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE, ElementType.CONSTRUCTOR, ElementType.PARAMETER, ElementType.TYPE_USE})
                                public @interface NotNull {
                                    String message() default "{jakarta.validation.constraints.NotNull.message}";
                                    Class<?>[] groups() default {};
                                    Class<?>[] payload() default {};
                                }
                                """
                )),
                //language=java
                java(
                        """
                                import javax.validation.constraints.NotNull;

                                public class Example {
                                    @NotNull
                                    private String name;
                                }
                                """,
                        """
                                import jakarta.validation.constraints.NotNull;

                                public class Example {
                                    @NotNull
                                    private String name;
                                }
                                """
                )
        );
    }

    @Test
    void migrateLegacyHibernateValidatorProvider() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.hibernate</groupId>
                                            <artifactId>hibernate-validator</artifactId>
                                            <version>4.3.0.Final</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .containsPattern("""
                                        <groupId>org\\.hibernate\\.validator</groupId>\\s*\
                                        <artifactId>hibernate-validator</artifactId>\\s*\
                                        <version>7\\.0\\.\\d+\\.Final</version>\\s*\
                                        <scope>test</scope>""")
                                .doesNotContain("<groupId>org.hibernate</groupId>")
                                .actual())
                )
        );
    }

    @Test
    void migratesVersionlessMavenCoordinateLiteral() {
        rewriteRun(
                java(
                        """
                                class Deployment {
                                    String coordinate = "javax.validation:validation-api";
                                    String unrelated = "example:validation-api";
                                }
                                """,
                        """
                                class Deployment {
                                    String coordinate = "jakarta.validation:jakarta.validation-api";
                                    String unrelated = "example:validation-api";
                                }
                                """
                )
        );
    }

    @Test
    void sunIstackNotNullToJakartaValidationAddsDependency() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "istack-commons-runtime-4.1.2", "jakarta.validation-api-3.0.2")),
                mavenProject(
                        "Sample",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import com.sun.istack.NotNull;

                                                public class Example {
                                                    @NotNull
                                                    private String name;

                                                    public void setName(@NotNull String name) {
                                                        this.name = name;
                                                    }
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotNull;

                                                public class Example {
                                                    @NotNull
                                                    private String name;

                                                    public void setName(@NotNull String name) {
                                                        this.name = name;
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
                                            <groupId>com.example</groupId>
                                            <artifactId>demo</artifactId>
                                            <version>0.0.1-SNAPSHOT</version>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>demo</artifactId>
                                            <version>0.0.1-SNAPSHOT</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>jakarta.validation</groupId>
                                                    <artifactId>jakarta.validation-api</artifactId>
                                                    <version>3.0.2</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void addsJakartaValidationApiDependencyWhenNoExplicitValidationDependencyDeclared() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "Sample",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotNull;
                                                public class TestApplication {
                                                    @NotNull
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotNull;
                                                public class TestApplication {
                                                    @NotNull
                                                    private String name;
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
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern(
                                                """
                                                        <groupId>jakarta\\.validation</groupId>\\s*\
                                                        <artifactId>jakarta\\.validation-api</artifactId>\\s*\
                                                        <version>3\\.0\\.\\d+</version>""").actual())
                        )
                )
        );
    }

    @Test
    void pinsTransitiveJavaxNamespacedValidationApiInPlainSpringLibrary() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank(message = "name is required")
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank(message = "name is required")
                                                    private String name;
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
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework</groupId>
                                                    <artifactId>spring-context</artifactId>
                                                    <version>5.3.39</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("""
                                                <dependencyManagement>\\s*\
                                                <dependencies>\\s*\
                                                <!-- jakarta\\.validation-api 2\\.x still ships the javax\\.validation packages -->\\s*\
                                                <dependency>\\s*\
                                                <groupId>jakarta\\.validation</groupId>\\s*\
                                                <artifactId>jakarta\\.validation-api</artifactId>\\s*\
                                                <version>3\\.0\\.\\d+</version>""")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void renamesDirectJavaxValidationApiInPlainSpringLibrary() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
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
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework</groupId>
                                                    <artifactId>spring-context</artifactId>
                                                    <version>5.3.39</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>javax.validation</groupId>
                                                    <artifactId>validation-api</artifactId>
                                                    <version>2.0.1.Final</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("""
                                                <groupId>jakarta\\.validation</groupId>\\s*\
                                                <artifactId>jakarta\\.validation-api</artifactId>\\s*\
                                                <version>3\\.0\\.\\d+</version>""")
                                        .doesNotContain("<groupId>javax.validation</groupId>")
                                        .doesNotContain("<dependencyManagement>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void upgradesDirectHibernateValidator6() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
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
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.hibernate.validator</groupId>
                                                    <artifactId>hibernate-validator</artifactId>
                                                    <version>6.2.5.Final</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("<version>7\\.0\\.\\d+\\.Final</version>")
                                        .doesNotContain("<dependencyManagement>")
                                        .doesNotContain("<artifactId>jakarta.validation-api</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void pinsTransitiveHibernateValidator6AndValidationApi() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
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
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.glassfish.jersey.ext</groupId>
                                                    <artifactId>jersey-bean-validation</artifactId>
                                                    <version>2.39.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("""
                                                <groupId>jakarta\\.validation</groupId>\\s*\
                                                <artifactId>jakarta\\.validation-api</artifactId>\\s*\
                                                <version>3\\.0\\.\\d+</version>""")
                                        .containsPattern("""
                                                <groupId>org\\.hibernate\\.validator</groupId>\\s*\
                                                <artifactId>hibernate-validator</artifactId>\\s*\
                                                <version>7\\.0\\.\\d+\\.Final</version>""")
                                        .containsPattern("""
                                                <!-- Hibernate Validator 7 needs a jakarta\\.el implementation -->\\s*\
                                                <dependency>\\s*\
                                                <groupId>org\\.glassfish</groupId>\\s*\
                                                <artifactId>jakarta\\.el</artifactId>\\s*\
                                                <version>4\\.0\\.\\d+</version>""")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void doesNotPinValidationApiInModuleWithoutJavaxValidationUsage() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "uses-validation",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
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
                                            <artifactId>uses-validation</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<dependencyManagement>")
                                        .actual())
                        )
                ),
                mavenProject(
                        "no-validation",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                public class Plain {
                                                    private String name;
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
                                            <artifactId>no-validation</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void doesNotAddDirectDependencyWhenBoot3StarterSuppliesIt() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <parent>
                                                <groupId>org.springframework.boot</groupId>
                                                <artifactId>spring-boot-starter-parent</artifactId>
                                                <version>3.0.13</version>
                                            </parent>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework.boot</groupId>
                                                    <artifactId>spring-boot-starter-validation</artifactId>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void movesEveryClassOfAModule() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;

                                                public class Account {
                                                    @NotBlank(message = "{account.name.blank}")
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;

                                                public class Account {
                                                    @NotBlank(message = "{account.name.blank}")
                                                    private String name;
                                                }
                                                """
                                ),
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                import javax.validation.constraints.Pattern;

                                                public class Address {
                                                    @NotBlank(message = "{address.zip.blank}")
                                                    @Pattern(regexp = "[0-9]{5}", message = "{address.zip.pattern}")
                                                    private String zip;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                import jakarta.validation.constraints.Pattern;

                                                public class Address {
                                                    @NotBlank(message = "{address.zip.blank}")
                                                    @Pattern(regexp = "[0-9]{5}", message = "{address.zip.pattern}")
                                                    private String zip;
                                                }
                                                """
                                ),
                                //language=java
                                java(
                                        """
                                                import javax.validation.ConstraintValidator;
                                                import javax.validation.ConstraintValidatorContext;
                                                import javax.validation.constraints.NotNull;

                                                public class ZipValidator implements ConstraintValidator<NotNull, String> {
                                                    @Override
                                                    public boolean isValid(String value, ConstraintValidatorContext context) {
                                                        return value != null;
                                                    }
                                                }
                                                """,
                                        """
                                                import jakarta.validation.ConstraintValidator;
                                                import jakarta.validation.ConstraintValidatorContext;
                                                import jakarta.validation.constraints.NotNull;

                                                public class ZipValidator implements ConstraintValidator<NotNull, String> {
                                                    @Override
                                                    public boolean isValid(String value, ConstraintValidatorContext context) {
                                                        return value != null;
                                                    }
                                                }
                                                """
                                )
                        ),
                        srcMainResources(
                                text(
                                        """
                                                account.name.blank=Name is required
                                                address.zip.pattern=Zip must have five digits
                                                """,
                                        spec -> spec.path("ValidationMessages.properties")
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>javax.validation</groupId>
                                                    <artifactId>validation-api</artifactId>
                                                    <version>2.0.1.Final</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>jakarta.validation-api</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void movesEveryClassThroughJakartaEe10() {
        rewriteRun(
                spec -> spec.recipe(Environment.builder()
                        .scanRuntimeClasspath("org.openrewrite.java.migrate")
                        .build()
                        .activateRecipes("org.openrewrite.java.migrate.jakarta.JakartaEE10"))
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                srcMainJava(
                        //language=java
                        java(
                                """
                                        import javax.validation.constraints.NotBlank;

                                        public class Account {
                                            @NotBlank(message = "{account.name.blank}")
                                            private String name;
                                        }
                                        """,
                                """
                                        import jakarta.validation.constraints.NotBlank;

                                        public class Account {
                                            @NotBlank(message = "{account.name.blank}")
                                            private String name;
                                        }
                                        """
                        ),
                        //language=java
                        java(
                                """
                                        import javax.validation.constraints.NotBlank;
                                        import javax.validation.constraints.Pattern;

                                        public class Address {
                                            @NotBlank(message = "{address.zip.blank}")
                                            @Pattern(regexp = "[0-9]{5}", message = "{address.zip.pattern}")
                                            private String zip;
                                        }
                                        """,
                                """
                                        import jakarta.validation.constraints.NotBlank;
                                        import jakarta.validation.constraints.Pattern;

                                        public class Address {
                                            @NotBlank(message = "{address.zip.blank}")
                                            @Pattern(regexp = "[0-9]{5}", message = "{address.zip.pattern}")
                                            private String zip;
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void pinsTransitiveJavaxNamespacedValidationApiOnGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """
                                )
                        ),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            implementation 'org.springframework:spring-context:5.3.39'
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                        }
                                        """,
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            constraints {
                                                implementation('jakarta.validation:jakarta.validation-api:3.0.0') {
                                                    because 'jakarta.validation-api 2.x still ships the javax.validation packages'
                                                }
                                            }

                                            implementation 'org.springframework:spring-context:5.3.39'
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void renamesDirectJavaxValidationApiOnGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """
                                )
                        ),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            implementation 'org.springframework:spring-context:5.3.39'
                                            implementation 'javax.validation:validation-api:2.0.1.Final'
                                        }
                                        """,
                                spec -> spec.after(gradle -> assertThat(gradle)
                                        .containsPattern("implementation 'jakarta\\.validation:jakarta\\.validation-api:3\\.0\\.\\d+'")
                                        .doesNotContain("javax.validation:validation-api")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void leavesSpringBoot2VersionsToSpringBootUpgrade() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <parent>
                                                <groupId>org.springframework.boot</groupId>
                                                <artifactId>spring-boot-starter-parent</artifactId>
                                                <version>2.7.18</version>
                                            </parent>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework.boot</groupId>
                                                    <artifactId>spring-boot-starter-validation</artifactId>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void pinsOnlyTheDeclaredCompileConfigurationsOnGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """
                                )
                        ),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        configurations {
                                            docs
                                        }
                                        dependencies {
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                            docs 'io.swagger.core.v3:swagger-core:2.2.20'
                                            testImplementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                        }
                                        """,
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        configurations {
                                            docs
                                        }
                                        dependencies {
                                            constraints {
                                                implementation('jakarta.validation:jakarta.validation-api:3.0.0') {
                                                    because 'jakarta.validation-api 2.x still ships the javax.validation packages'
                                                }
                                            }

                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                            docs 'io.swagger.core.v3:swagger-core:2.2.20'
                                            testImplementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void pinsOnceWhenGradleModuleAlsoHasCompileOnlyDependencies() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """,
                                        """
                                                import jakarta.validation.constraints.NotBlank;
                                                public class Customer {
                                                    @NotBlank
                                                    private String name;
                                                }
                                                """
                                )
                        ),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            compileOnly 'org.projectlombok:lombok:1.18.36'
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                        }
                                        """,
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            constraints {
                                                implementation('jakarta.validation:jakarta.validation-api:3.0.0') {
                                                    because 'jakarta.validation-api 2.x still ships the javax.validation packages'
                                                }
                                            }

                                            compileOnly 'org.projectlombok:lombok:1.18.36'
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                        }
                                        """
                        )
                )
        );
    }

    private static SourceSpecs customer() {
        return srcMainJava(
                //language=java
                java(
                        """
                                import javax.validation.constraints.NotBlank;
                                public class Customer {
                                    @NotBlank
                                    private String name;
                                }
                                """,
                        """
                                import jakarta.validation.constraints.NotBlank;
                                public class Customer {
                                    @NotBlank
                                    private String name;
                                }
                                """
                )
        );
    }

    @Test
    void pinsValidationApiInLibraryThatOnlyTestsWithSpringBoot() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.springframework.boot</groupId>
                                                    <artifactId>spring-boot-starter-test</artifactId>
                                                    <version>2.7.18</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("""
                                                <dependencyManagement>\\s*\
                                                <dependencies>\\s*\
                                                <!-- jakarta\\.validation-api 2\\.x still ships the javax\\.validation packages -->\\s*\
                                                <dependency>\\s*\
                                                <groupId>jakarta\\.validation</groupId>\\s*\
                                                <artifactId>jakarta\\.validation-api</artifactId>\\s*\
                                                <version>3\\.0\\.\\d+</version>""")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void leavesModuleWithSpringBootParentToItsPlatform() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <parent>
                                                <groupId>org.springframework.boot</groupId>
                                                <artifactId>spring-boot-starter-parent</artifactId>
                                                <version>2.7.18</version>
                                            </parent>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void leavesModuleImportingSpringBootBomToItsPlatform() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0.0</version>
                                            <dependencyManagement>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.springframework.boot</groupId>
                                                        <artifactId>spring-boot-dependencies</artifactId>
                                                        <version>2.7.18</version>
                                                        <type>pom</type>
                                                        <scope>import</scope>
                                                    </dependency>
                                                </dependencies>
                                            </dependencyManagement>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void leavesGradleModuleOnSpringBootPlatformToIt() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            implementation platform('org.springframework.boot:spring-boot-dependencies:2.7.18')
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void pinsOnlyTheMavenModuleThatUsesJavaxValidation() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>parent</artifactId>
                                    <version>1.0.0</version>
                                    <packaging>pom</packaging>
                                    <modules>
                                        <module>uses-validation</module>
                                        <module>no-validation</module>
                                    </modules>
                                    <dependencyManagement>
                                        <dependencies>
                                            <dependency>
                                                <groupId>io.swagger.core.v3</groupId>
                                                <artifactId>swagger-core</artifactId>
                                                <version>2.2.20</version>
                                            </dependency>
                                        </dependencies>
                                    </dependencyManagement>
                                </project>
                                """
                ),
                mavenProject(
                        "uses-validation",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <parent>
                                                <groupId>com.example</groupId>
                                                <artifactId>parent</artifactId>
                                                <version>1.0.0</version>
                                            </parent>
                                            <artifactId>uses-validation</artifactId>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("""
                                                <groupId>jakarta\\.validation</groupId>\\s*\
                                                <artifactId>jakarta\\.validation-api</artifactId>\\s*\
                                                <version>3\\.0\\.\\d+</version>""")
                                        .actual())
                        )
                ),
                mavenProject(
                        "no-validation",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                public class Plain {
                                                    private String name;
                                                }
                                                """
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <parent>
                                                <groupId>com.example</groupId>
                                                <artifactId>parent</artifactId>
                                                <version>1.0.0</version>
                                            </parent>
                                            <artifactId>no-validation</artifactId>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void movesDirectJavaxElImplementationToJakartaEl4() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.hibernate.validator</groupId>
                                                    <artifactId>hibernate-validator</artifactId>
                                                    <version>6.2.5.Final</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.glassfish</groupId>
                                                    <artifactId>javax.el</artifactId>
                                                    <version>3.0.0</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("<version>7\\.0\\.\\d+\\.Final</version>")
                                        .containsPattern("""
                                                <groupId>org\\.glassfish</groupId>\\s*\
                                                <artifactId>jakarta\\.el</artifactId>\\s*\
                                                <version>4\\.0\\.\\d+</version>""")
                                        .doesNotContain("<artifactId>javax.el</artifactId>")
                                        .doesNotContain("<dependencyManagement>")
                                        .satisfies(p -> assertThat(p.split("<artifactId>jakarta\\.el</artifactId>", -1)).hasSize(2))
                                        .actual())
                        )
                )
        );
    }

    @Test
    void addsJakartaEl4BesideTransitiveJavaxElImplementation() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>library</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.glassfish.jersey.ext</groupId>
                                                    <artifactId>jersey-bean-validation</artifactId>
                                                    <version>2.25.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("""
                                                <groupId>org\\.glassfish</groupId>\\s*\
                                                <artifactId>jakarta\\.el</artifactId>\\s*\
                                                <version>4\\.0\\.\\d+</version>\\s*\
                                                <scope>runtime</scope>""")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void leavesElImplementationOfSpringBootModuleToItsPlatform() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <parent>
                                                <groupId>org.springframework.boot</groupId>
                                                <artifactId>spring-boot-starter-parent</artifactId>
                                                <version>2.7.18</version>
                                            </parent>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.glassfish.jersey.ext</groupId>
                                                    <artifactId>jersey-bean-validation</artifactId>
                                                    <version>2.39.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void movesDirectJavaxElImplementationToJakartaEl4OnGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        customer(),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            implementation 'org.hibernate.validator:hibernate-validator:6.2.5.Final'
                                            implementation 'org.glassfish:javax.el:3.0.0'
                                        }
                                        """,
                                spec -> spec.after(gradle -> assertThat(gradle)
                                        .containsPattern("implementation 'org\\.hibernate\\.validator:hibernate-validator:7\\.0\\.\\d+\\.Final'")
                                        .containsPattern("implementation 'org\\.glassfish:jakarta\\.el:4\\.0\\.\\d+'")
                                        .doesNotContain("javax.el")
                                        .satisfies(g -> assertThat(g.split("jakarta\\.el", -1)).hasSize(2))
                                        .actual())
                        )
                )
        );
    }

    @Test
    void addsJakartaEl4BesideTransitiveJavaxElImplementationOnGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        customer(),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            implementation 'org.glassfish.jersey.ext:jersey-bean-validation:2.25.1'
                                        }
                                        """,
                                spec -> spec.after(gradle -> assertThat(gradle)
                                        .containsPattern("runtimeOnly [\"']org\\.glassfish:jakarta\\.el:4\\.0\\.\\d+[\"']")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void leavesModuleImportingQuarkusBomToItsPlatform() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0.0</version>
                                            <dependencyManagement>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>io.quarkus</groupId>
                                                        <artifactId>quarkus-bom</artifactId>
                                                        <version>2.16.12.Final</version>
                                                        <type>pom</type>
                                                        <scope>import</scope>
                                                    </dependency>
                                                </dependencies>
                                            </dependencyManagement>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.glassfish.jersey.ext</groupId>
                                                    <artifactId>jersey-bean-validation</artifactId>
                                                    <version>2.25.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void leavesGradleModuleOnSpringDependencyManagementPluginToIt() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                            id 'io.spring.dependency-management' version '1.1.7'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencyManagement {
                                            imports {
                                                mavenBom 'org.springframework.boot:spring-boot-dependencies:2.7.18'
                                            }
                                        }
                                        dependencies {
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                            implementation 'org.glassfish.jersey.ext:jersey-bean-validation:2.25.1'
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void leavesSpringBootAppWithoutBootBomToItsPlatform() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework.boot</groupId>
                                                    <artifactId>spring-boot-starter-web</artifactId>
                                                    <version>2.7.18</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>io.swagger.core.v3</groupId>
                                                    <artifactId>swagger-core</artifactId>
                                                    <version>2.2.20</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.glassfish.jersey.ext</groupId>
                                                    <artifactId>jersey-bean-validation</artifactId>
                                                    <version>2.25.1</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void leavesGradleSpringBootAppWithoutBootBomToItsPlatform() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "app",
                        customer(),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            implementation 'org.springframework.boot:spring-boot-starter-web:2.7.18'
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                            implementation 'org.glassfish.jersey.ext:jersey-bean-validation:2.25.1'
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void pinsValidationApiInGradleLibraryThatOnlyTestsWithSpringBoot() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                mavenProject(
                        "library",
                        customer(),
                        //language=groovy
                        buildGradle(
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            implementation 'io.swagger.core.v3:swagger-core:2.2.20'
                                            testImplementation 'org.springframework.boot:spring-boot-starter-test:2.7.18'
                                        }
                                        """,
                                spec -> spec.after(gradle -> assertThat(gradle)
                                        .contains("implementation('jakarta.validation:jakarta.validation-api:3.0.0')")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void raisesElVersionPropertyOfParentPom() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "validation-api-2.0.1.Final")),
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>parent</artifactId>
                                    <version>1.0.0</version>
                                    <packaging>pom</packaging>
                                    <properties>
                                        <hibernate-validator.version>6.1.7.Final</hibernate-validator.version>
                                        <javax.el.version>3.0.0</javax.el.version>
                                    </properties>
                                    <modules>
                                        <module>validation</module>
                                    </modules>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .containsPattern("<hibernate-validator\\.version>7\\.0\\.\\d+\\.Final</hibernate-validator\\.version>")
                                .containsPattern("<javax\\.el\\.version>4\\.0\\.\\d+</javax\\.el\\.version>")
                                .actual())
                ),
                mavenProject(
                        "validation",
                        customer(),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <parent>
                                                <groupId>com.example</groupId>
                                                <artifactId>parent</artifactId>
                                                <version>1.0.0</version>
                                            </parent>
                                            <artifactId>validation</artifactId>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.hibernate.validator</groupId>
                                                    <artifactId>hibernate-validator</artifactId>
                                                    <version>${hibernate-validator.version}</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.glassfish</groupId>
                                                    <artifactId>javax.el</artifactId>
                                                    <version>${javax.el.version}</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>jakarta.el</artifactId>")
                                        .actual())
                        )
                )
        );
    }
}
