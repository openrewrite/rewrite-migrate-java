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
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.maven.Assertions.pomXml;

class JavaxJstlToJakartaJstlTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResource(
                "/META-INF/rewrite/jakarta-ee-9.yml",
                "org.openrewrite.java.migrate.jakarta.JavaxJstlToJakartaJstl");
    }

    @DocumentExample
    @Test
    void bundledJstlBecomesJakartaImplementation() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>0.0.1-SNAPSHOT</version>
                                    <packaging>war</packaging>
                                    <dependencies>
                                        <dependency>
                                            <groupId>javax.servlet</groupId>
                                            <artifactId>jstl</artifactId>
                                            <version>1.2</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .doesNotContain("javax.servlet")
                                .containsPattern(
                                        """
                                                <groupId>org\\.glassfish\\.web</groupId>\\s*\
                                                <artifactId>jakarta\\.servlet\\.jsp\\.jstl</artifactId>\\s*\
                                                <version>2\\.0\\.\\d+</version>""")
                                .actual())
                )
        );
    }

    @Test
    void apiAndImplementationPair() {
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
                                            <groupId>javax.servlet.jsp.jstl</groupId>
                                            <artifactId>javax.servlet.jsp.jstl-api</artifactId>
                                            <version>1.2.2</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>org.glassfish.web</groupId>
                                            <artifactId>javax.servlet.jsp.jstl</artifactId>
                                            <version>1.2.5</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .doesNotContain("javax.servlet")
                                .containsPattern(
                                        """
                                                <groupId>jakarta\\.servlet\\.jsp\\.jstl</groupId>\\s*\
                                                <artifactId>jakarta\\.servlet\\.jsp\\.jstl-api</artifactId>\\s*\
                                                <version>2\\.0\\.\\d+</version>""")
                                .containsPattern(
                                        """
                                                <groupId>org\\.glassfish\\.web</groupId>\\s*\
                                                <artifactId>jakarta\\.servlet\\.jsp\\.jstl</artifactId>\\s*\
                                                <version>2\\.0\\.\\d+</version>""")
                                .actual())
                )
        );
    }

    @Test
    void apacheTaglibs() {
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
                                            <groupId>org.apache.taglibs</groupId>
                                            <artifactId>taglibs-standard-spec</artifactId>
                                            <version>1.2.5</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>org.apache.taglibs</groupId>
                                            <artifactId>taglibs-standard-impl</artifactId>
                                            <version>1.2.5</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .doesNotContain("org.apache.taglibs")
                                .contains("<artifactId>jakarta.servlet.jsp.jstl-api</artifactId>")
                                .contains("<artifactId>jakarta.servlet.jsp.jstl</artifactId>")
                                .actual())
                )
        );
    }

    @Test
    void javaxNamespacedJakartaApiIsUpgraded() {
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
                                            <groupId>jakarta.servlet.jsp.jstl</groupId>
                                            <artifactId>jakarta.servlet.jsp.jstl-api</artifactId>
                                            <version>1.2.7</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .containsPattern("<version>2\\.0\\.\\d+</version>")
                                .actual())
                )
        );
    }

    @Test
    void separateJstl11ApiAndTaglibsStandard() {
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
                                            <groupId>javax.servlet</groupId>
                                            <artifactId>jstl</artifactId>
                                            <version>1.1.2</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>taglibs</groupId>
                                            <artifactId>standard</artifactId>
                                            <version>1.1.2</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .doesNotContain("<groupId>taglibs</groupId>")
                                .containsOnlyOnce("<artifactId>jakarta.servlet.jsp.jstl</artifactId>")
                                .actual())
                )
        );
    }

    @Test
    void javaCodeUsingTheJstlApi() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(
                        """
                                package javax.servlet.jsp.jstl.core;
                                public class Config {
                                    public static final String FMT_LOCALE = "javax.servlet.jsp.jstl.fmt.locale";
                                }
                                """
                )),
                //language=java
                java(
                        """
                                import javax.servlet.jsp.jstl.core.Config;

                                class Locales {
                                    String key = Config.FMT_LOCALE;
                                }
                                """,
                        """
                                import jakarta.servlet.jsp.jstl.core.Config;

                                class Locales {
                                    String key = Config.FMT_LOCALE;
                                }
                                """
                )
        );
    }
}
