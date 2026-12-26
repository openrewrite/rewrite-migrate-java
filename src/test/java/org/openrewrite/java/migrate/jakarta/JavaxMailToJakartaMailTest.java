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
package org.openrewrite.java.migrate.jakarta;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class JavaxMailToJakartaMailTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
                .classpathFromResources(new InMemoryExecutionContext(), "mail-1.4.7", "javax.mail-api-1.6.2"))
                .recipeFromResource(
                        "/META-INF/rewrite/jakarta-ee-9.yml",
                        "org.openrewrite.java.migrate.jakarta.JavaxMailToJakartaMail");
    }

    @DocumentExample
    @Test
    void switchesJavaxMailApiDependencyToJakartaMailApiDependency() {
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
                                                    <groupId>javax.mail</groupId>
                                                    <artifactId>javax.mail-api</artifactId>
                                                    <version>1.4.7</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<groupId>jakarta.mail</groupId>")
                                        .contains("<artifactId>jakarta.mail-api</artifactId>")
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .doesNotContain("<groupId>javax.mail</groupId>")
                                        .doesNotContain("<artifactId>javax.mail-api</artifactId>")
                                        .actual())
                        )
                ),
                srcMainJava(
                        //language=java
                        java(
                                """
                                        import javax.mail.Session;
                                        public class TestApplication {
                                        }
                                        """,
                                """
                                        import jakarta.mail.Session;
                                        public class TestApplication {
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void preserveProvidedMailImplementationForMainSource() {
        rewriteRun(
                mavenProject("app",
                        srcMainJava(
                                java(
                                        "import javax.mail.Session; class A { Session session; }",
                                        "import jakarta.mail.Session; class A { Session session; }"
                                )
                        ),
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>javax.mail</groupId>
                                                    <artifactId>mail</artifactId>
                                                    <version>1.4.7</version>
                                                    <scope>provided</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>com.sun.mail</groupId>
                                                    <artifactId>jakarta.mail</artifactId>
                                                    <version>2.0.2</version>
                                                    <scope>provided</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void addCompileMailApiBesideRuntimeImplementation() {
        rewriteRun(
                mavenProject("app",
                        srcMainJava(
                                java(
                                        "import javax.mail.Session; class A { Session session; }",
                                        "import jakarta.mail.Session; class A { Session session; }"
                                )
                        ),
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>javax.mail</groupId>
                                                    <artifactId>mail</artifactId>
                                                    <version>1.4.7</version>
                                                    <scope>runtime</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>jakarta.mail</groupId>
                                                    <artifactId>jakarta.mail-api</artifactId>
                                                    <version>2.0.2</version>
                                                </dependency>
                                                <dependency>
                                                    <groupId>com.sun.mail</groupId>
                                                    <artifactId>jakarta.mail</artifactId>
                                                    <version>2.0.2</version>
                                                    <scope>runtime</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void switchesJavaxMailDependencyToJakartaMailImplementation() {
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
                                                    <groupId>javax.mail</groupId>
                                                    <artifactId>mail</artifactId>
                                                    <version>1.3.3</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<groupId>com.sun.mail</groupId>")
                                        .contains("<artifactId>jakarta.mail</artifactId>")
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .doesNotContain("<groupId>javax.mail</groupId>")
                                        .doesNotContain("<artifactId>mail</artifactId>")
                                        .doesNotContain("<artifactId>jakarta.mail-api</artifactId>")
                                        .actual())
                        ),
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.mail.Session;
                                                public class TestApplication {
                                                }
                                                """,
                                        """
                                                import jakarta.mail.Session;
                                                public class TestApplication {
                                                }
                                                """
                                )
                        )
                ),
                mavenProject(
                        "SunMail",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>sun-mail</artifactId>
                                            <version>0.0.1-SNAPSHOT</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>com.sun.mail</groupId>
                                                    <artifactId>javax.mail</artifactId>
                                                    <version>1.6.2</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<groupId>com.sun.mail</groupId>")
                                        .contains("<artifactId>jakarta.mail</artifactId>")
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .doesNotContain("<artifactId>javax.mail</artifactId>")
                                        .doesNotContain("<artifactId>jakarta.mail-api</artifactId>")
                                        .actual())
                        )
                ),
                mavenProject(
                        "JakartaNamedMail",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>jakarta-named-mail</artifactId>
                                            <version>0.0.1-SNAPSHOT</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>com.sun.mail</groupId>
                                                    <artifactId>jakarta.mail</artifactId>
                                                    <version>1.6.7</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>jakarta.mail</artifactId>")
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .doesNotContain("<artifactId>jakarta.mail-api</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void overrideImplementationVersionManagedByParent() {
        rewriteRun(
                mavenProject("app",
                        srcMainJava(
                                java(
                                        "import javax.mail.Session; class A { Session session; }",
                                        "import jakarta.mail.Session; class A { Session session; }"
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
                                                <version>2.2.6.RELEASE</version>
                                            </parent>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>com.sun.mail</groupId>
                                                    <artifactId>jakarta.mail</artifactId>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("<sun-mail.version>2.0.\\d+</sun-mail.version>")
                                        .doesNotContain("<artifactId>jakarta.mail-api</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void addsJakartaMailApiDependencyIfJavaxMailApiOnlyExistingInTransitive() {
        rewriteRun(
                mavenProject(
                        "Sample",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.mail.Session;
                                                public class TestApplication {
                                                }
                                                """,
                                        """
                                                import jakarta.mail.Session;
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
                                                    <artifactId>spring-boot-autoconfigure</artifactId>
                                                    <version>2.1.0.RELEASE</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<groupId>jakarta.mail</groupId>")
                                        .contains("<artifactId>jakarta.mail-api</artifactId>")
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .actual())
                        )
                ),
                mavenProject(
                        "SpringBootMail",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.mail.Session;
                                                public class Mailer {
                                                }
                                                """,
                                        """
                                                import jakarta.mail.Session;
                                                public class Mailer {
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
                                            <artifactId>boot-mail</artifactId>
                                            <version>0.0.1-SNAPSHOT</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework.boot</groupId>
                                                    <artifactId>spring-boot-starter-mail</artifactId>
                                                    <version>2.7.18</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>jakarta.mail-api</artifactId>")
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void addsJakartaMailApiDependencyWhenOnlyUsingMailInternetContentType() {
        rewriteRun(
                mavenProject(
                        "Sample",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.mail.internet.ContentType;
                                                public class TestApplication {
                                                    ContentType contentType;
                                                }
                                                """,
                                        """
                                                import jakarta.mail.internet.ContentType;
                                                public class TestApplication {
                                                    ContentType contentType;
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
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<groupId>jakarta.mail</groupId>")
                                        .contains("<artifactId>jakarta.mail-api</artifactId>")
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void upgradesJakartaMailApiDependencyIfAlreadyExistingAtALowerVersion() {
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
                                                    <groupId>jakarta.mail</groupId>
                                                    <artifactId>jakarta.mail-api</artifactId>
                                                    <version>1.6.8</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .containsPattern("<version>2.0.\\d+</version>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void ignoresJakartaMailApiDependencyIfAlreadyExisting() {
        rewriteRun(
                mavenProject(
                        "Sample",
                        srcMainJava(
                                //language=java
                                java(
                                        """
                                                import javax.mail.Session;
                                                public class TestApplication {
                                                }
                                                """,
                                        """
                                                import jakarta.mail.Session;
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
                                                    <groupId>jakarta.mail</groupId>
                                                    <artifactId>jakarta.mail-api</artifactId>
                                                    <version>2.0.2</version>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }
}
