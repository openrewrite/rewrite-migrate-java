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

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.maven.Assertions.pomXml;

@SuppressWarnings("LanguageMismatch")
class JavaxXmlBindMigrationToJakartaXmlBindTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder()
                .scanRuntimeClasspath("org.openrewrite.java.migrate.jakarta")
                .build()
                .activateRecipes("org.openrewrite.java.migrate.jakarta.JavaxXmlBindMigrationToJakartaXmlBind"));
    }

    @Language("java")
    private static final String XML_ELEMENT_STUB = """
            package javax.xml.bind.annotation;
            public @interface XmlElement {}
            """;

    @Language("java")
    private static final String JAKARTA_XML_ELEMENT_STUB = """
            package jakarta.xml.bind.annotation;
            public @interface XmlElement {}
            """;

    @Language("java")
    private static final String SUN_NAMESPACE_PREFIX_MAPPER_STUB = """
            package com.sun.xml.bind.marshaller;
            public abstract class NamespacePrefixMapper {
                public abstract String[] getPreDeclaredNamespaceUris();
                public abstract String getPreferredPrefix(String namespaceUri, String suggestion, boolean requirePrefix);
            }
            """;

    @Language("java")
    private static final String GLASSFISH_NAMESPACE_PREFIX_MAPPER_STUB = """
            package org.glassfish.jaxb.runtime.marshaller;
            public abstract class NamespacePrefixMapper {
                public abstract String[] getPreDeclaredNamespaceUris();
                public abstract String getPreferredPrefix(String namespaceUri, String suggestion, boolean requirePrefix);
            }
            """;

    @DocumentExample
    @Test
    void dontRetainJaxbApiWhenJacksonNotPresent() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion().dependsOn(XML_ELEMENT_STUB, JAKARTA_XML_ELEMENT_STUB)),
                //language=java
                java(
                        """
                                import javax.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """,
                        """
                                import jakarta.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """
                ),
                buildGradle(
                        //language=gradle
                        """
                                plugins {
                                    id "java-library"
                                }

                                repositories {
                                    mavenCentral()
                                }

                                dependencies {
                                    implementation "javax.xml.bind:jaxb-api:2.3.1"
                                }
                                """,
                        spec -> spec.after(buildGradle ->
                                assertThat(buildGradle)
                                        .contains("jakarta.xml.bind:jakarta.xml.bind-api")
                                        .doesNotContain("javax.xml.bind:jaxb-api")
                                        .actual())
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/504")
    @Test
    void retainJaxbApiWhenJacksonJaxbAnnotationsPresent() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi())
                        .parser(JavaParser.fromJavaVersion().dependsOn(XML_ELEMENT_STUB, JAKARTA_XML_ELEMENT_STUB)),
                //language=java
                java(
                        """
                                import javax.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """,
                        """
                                import jakarta.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """
                ),
                buildGradle(
                        //language=gradle
                        """
                                plugins {
                                    id "java-library"
                                }

                                repositories {
                                    mavenCentral()
                                }

                                dependencies {
                                    implementation "javax.xml.bind:jaxb-api:2.3.1"
                                    api "com.fasterxml.jackson.module:jackson-module-jaxb-annotations:2.16.0"
                                }
                                """,
                        spec -> spec.after(buildGradle ->
                                assertThat(buildGradle)
                                        .contains("jakarta.xml.bind:jakarta.xml.bind-api")
                                        .contains("javax.xml.bind:jaxb-api")
                                        .contains("jackson-module-jaxb-annotations")
                                        .actual())
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/504")
    @Test
    void retainJaxbApiWhenJacksonJaxbAnnotationsPresentMaven() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(XML_ELEMENT_STUB, JAKARTA_XML_ELEMENT_STUB)),
                //language=java
                java(
                        """
                                import javax.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """,
                        """
                                import jakarta.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """
                ),
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>com.example.jaxb</groupId>
                                    <artifactId>jaxb-example</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>javax.xml.bind</groupId>
                                            <artifactId>jaxb-api</artifactId>
                                            <version>2.3.1</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>com.fasterxml.jackson.module</groupId>
                                            <artifactId>jackson-module-jaxb-annotations</artifactId>
                                            <version>2.16.0</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom ->
                                assertThat(pom)
                                        .contains("jakarta.xml.bind")
                                        .contains("jakarta.xml.bind-api")
                                        .contains("javax.xml.bind")
                                        .contains("jaxb-api")
                                        .contains("jackson-module-jaxb-annotations")
                                        .actual())
                )
        );
    }

    @Test
    void addJakartaApiNextToJaxbApiForLegacyJjwt() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(XML_ELEMENT_STUB, JAKARTA_XML_ELEMENT_STUB)),
                //language=java
                java(
                        """
                                import javax.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """,
                        """
                                import jakarta.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """
                ),
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>jwt-example</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>io.jsonwebtoken</groupId>
                                            <artifactId>jjwt</artifactId>
                                            <version>0.9.1</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>javax.xml.bind</groupId>
                                            <artifactId>jaxb-api</artifactId>
                                            <version>2.3.0</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom ->
                                assertThat(pom)
                                        .contains("<artifactId>jakarta.xml.bind-api</artifactId>")
                                        .contains("<artifactId>jaxb-api</artifactId>")
                                        .actual())
                )
        );
    }

    @Test
    void addJaxbApiForLegacyJjwtGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                buildGradle(
                        //language=gradle
                        """
                                plugins {
                                    id "java-library"
                                }

                                repositories {
                                    mavenCentral()
                                }

                                dependencies {
                                    implementation "io.jsonwebtoken:jjwt:0.9.1"
                                }
                                """,
                        //language=gradle
                        """
                                plugins {
                                    id "java-library"
                                }

                                repositories {
                                    mavenCentral()
                                }

                                dependencies {
                                    implementation "io.jsonwebtoken:jjwt:0.9.1"

                                    runtimeOnly "javax.xml.bind:jaxb-api:2.3.1"
                                }
                                """
                )
        );
    }

    @Test
    void addJaxbApiForLegacyJjwt() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>jwt-example</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>io.jsonwebtoken</groupId>
                                            <artifactId>jjwt</artifactId>
                                            <version>0.9.1</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>jwt-example</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>io.jsonwebtoken</groupId>
                                            <artifactId>jjwt</artifactId>
                                            <version>0.9.1</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>javax.xml.bind</groupId>
                                            <artifactId>jaxb-api</artifactId>
                                            <version>2.3.1</version>
                                            <scope>runtime</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Test
    void migrateNamespacePrefixMapper() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .dependsOn(SUN_NAMESPACE_PREFIX_MAPPER_STUB, GLASSFISH_NAMESPACE_PREFIX_MAPPER_STUB)),
                //language=java
                java(
                        """
                                import com.sun.xml.bind.marshaller.NamespacePrefixMapper;

                                public class MyPrefixMapper extends NamespacePrefixMapper {
                                    @Override
                                    public String[] getPreDeclaredNamespaceUris() {
                                        return new String[0];
                                    }

                                    @Override
                                    public String getPreferredPrefix(String namespaceUri, String suggestion, boolean requirePrefix) {
                                        return suggestion;
                                    }
                                }
                                """,
                        """
                                import org.glassfish.jaxb.runtime.marshaller.NamespacePrefixMapper;

                                public class MyPrefixMapper extends NamespacePrefixMapper {
                                    @Override
                                    public String[] getPreDeclaredNamespaceUris() {
                                        return new String[0];
                                    }

                                    @Override
                                    public String getPreferredPrefix(String namespaceUri, String suggestion, boolean requirePrefix) {
                                        return suggestion;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateOneGfwJaxbApi() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(XML_ELEMENT_STUB, JAKARTA_XML_ELEMENT_STUB)),
                //language=java
                java(
                        """
                                import javax.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """,
                        """
                                import jakarta.xml.bind.annotation.XmlElement;

                                public class Test {
                                    @XmlElement
                                    private String name;
                                }
                                """
                ),
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>com.example.jaxb</groupId>
                                    <artifactId>jaxb-example</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>one.gfw</groupId>
                                            <artifactId>jaxb-api</artifactId>
                                            <version>2.3.1.1</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom ->
                                assertThat(pom)
                                        .doesNotContain("one.gfw")
                                        .doesNotContain("<artifactId>jaxb-api</artifactId>")
                                        .containsPattern("<groupId>jakarta.xml.bind</groupId>\\s*<artifactId>jakarta.xml.bind-api</artifactId>\\s*<version>3\\.0\\.\\d+</version>")
                                        .actual())
                )
        );
    }

    @Test
    void addApiForUnattributedJdkAnnotation() {
        rewriteRun(
                // The input refers to `XmlTransient`, which is not on the classpath, so it has no type.
                spec -> spec.typeValidationOptions(TypeValidation.all().identifiers(false)),
                mavenProject("app",
                        srcMainJava(
                                java(
                                        """
                                                import javax.xml.bind.annotation.XmlTransient;
                                                class A {
                                                    @XmlTransient
                                                    String value;
                                                }
                                                """,
                                        """
                                                import jakarta.xml.bind.annotation.XmlTransient;
                                                class A {
                                                    @XmlTransient
                                                    String value;
                                                }
                                                """,
                                        // Saved Java 8 models can have Unknown JAXB types instead of the parser's shallow types.
                                        source -> source.mapBeforeRecipe(cu -> (J.CompilationUnit)
                                                new JavaIsoVisitor<Integer>() {
                                                    @Override
                                                    public J.Identifier visitIdentifier(J.Identifier id, Integer p) {
                                                        return id.getType() != null && id.getType().toString().startsWith("javax.xml.bind") ?
                                                                id.withType(JavaType.Unknown.getInstance()) : id;
                                                    }

                                                    @Override
                                                    public J.FieldAccess visitFieldAccess(J.FieldAccess fa, Integer p) {
                                                        J.FieldAccess f = super.visitFieldAccess(fa, p);
                                                        return f.getType() != null && f.getType().toString().startsWith("javax.xml.bind") ?
                                                                f.withType(JavaType.Unknown.getInstance()) : f;
                                                    }
                                                }.visit(cu, 0))
                                )
                        ),
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0</version>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>jakarta.xml.bind-api</artifactId>")
                                        .doesNotContain("<scope>test</scope>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void upgradeMoxyProvider() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.eclipse.persistence</groupId>
                                            <artifactId>org.eclipse.persistence.moxy</artifactId>
                                            <version>2.5.1</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(pom -> assertThat(pom)
                                .containsPattern("<version>3\\.0\\.\\d+</version>")
                                .doesNotContain("<version>2.5.1</version>")
                                .actual())
                )
        );
    }

    @Test
    void retainsJavaxApiForUnmigratedArquillianRecorder() {
        rewriteRun(
                spec -> spec.cycles(3).expectedCyclesThatMakeChanges(1),
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.arquillian.extension</groupId>
                                            <artifactId>arquillian-recorder-screenshooter-impl-base</artifactId>
                                            <version>1.1.6.Final</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>jakarta.xml.bind</groupId>
                                            <artifactId>jakarta.xml.bind-api</artifactId>
                                            <version>2.3.3</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        source -> source.after(pom -> assertThat(pom)
                                .contains("<groupId>javax.xml.bind</groupId>")
                                .contains("<artifactId>jaxb-api</artifactId>")
                                .contains("<scope>runtime</scope>")
                                .containsPattern("<version>3\\.0\\.\\d+</version>").actual())
                )
        );
    }

    @Test
    void retainsApiInRecorderModule() {
        rewriteRun(
                mavenProject("parent",
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>example</groupId>
                                            <artifactId>parent</artifactId>
                                            <version>1</version>
                                            <packaging>pom</packaging>
                                            <modules><module>child</module></modules>
                                        </project>
                                        """
                        ),
                        mavenProject("child",
                                pomXml(
                                        """
                                                <project>
                                                    <modelVersion>4.0.0</modelVersion>
                                                    <parent>
                                                        <groupId>example</groupId>
                                                        <artifactId>parent</artifactId>
                                                        <version>1</version>
                                                    </parent>
                                                    <artifactId>child</artifactId>
                                                    <dependencies>
                                                        <dependency>
                                                            <groupId>org.arquillian.extension</groupId>
                                                            <artifactId>arquillian-recorder-screenshooter-impl-base</artifactId>
                                                            <version>1.1.6.Final</version>
                                                        </dependency>
                                                        <dependency>
                                                            <groupId>jakarta.xml.bind</groupId>
                                                            <artifactId>jakarta.xml.bind-api</artifactId>
                                                            <version>2.3.3</version>
                                                        </dependency>
                                                    </dependencies>
                                                </project>
                                                """,
                                        source -> source.after(pom -> assertThat(pom)
                                                .contains("<groupId>javax.xml.bind</groupId>")
                                                .contains("<artifactId>jaxb-api</artifactId>")
                                                .contains("<scope>runtime</scope>").actual())
                                )
                        )
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void keepJaxbApiForLegacyJjwt() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <groupId>com.example</groupId>
                                        <artifactId>jwt-example</artifactId>
                                        <version>1.0.0</version>
                                        <dependencies>
                                            <dependency>
                                                <groupId>io.jsonwebtoken</groupId>
                                                <artifactId>jjwt</artifactId>
                                                <version>0.9.1</version>
                                            </dependency>
                                            <dependency>
                                                <groupId>javax.xml.bind</groupId>
                                                <artifactId>jaxb-api</artifactId>
                                                <version>2.3.0</version>
                                            </dependency>
                                        </dependencies>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void keepJaxbApiForLegacyJjwtGradle() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi()),
                    buildGradle(
                            //language=gradle
                            """
                                    plugins {
                                        id "java-library"
                                    }

                                    repositories {
                                        mavenCentral()
                                    }

                                    dependencies {
                                        implementation "io.jsonwebtoken:jjwt:0.9.1"
                                        implementation "javax.xml.bind:jaxb-api:2.3.1"
                                    }
                                    """
                    )
            );
        }

        @Test
        void noJaxbApiForModernJjwt() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <groupId>com.example</groupId>
                                        <artifactId>jwt-example</artifactId>
                                        <version>1.0.0</version>
                                        <dependencies>
                                            <dependency>
                                                <groupId>io.jsonwebtoken</groupId>
                                                <artifactId>jjwt</artifactId>
                                                <version>0.12.6</version>
                                            </dependency>
                                        </dependencies>
                                    </project>
                                    """
                    )
            );
        }
    }
}
