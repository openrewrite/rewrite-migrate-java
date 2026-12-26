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
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class FileuploadToFileUpload2Test implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.jakarta.FileuploadToFileUpload2")
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "commons-fileupload-1.5",
                        "commons-fileupload2-jakarta-2.0.0-M1",
                        "commons-fileupload2-jakarta-servlet5-2.0.0-M5"));
    }

    @DocumentExample
    @Test
    void changeCommonsFileuploadToJakartaServlet5() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.fileupload.servlet.ServletFileUpload;

                                class Upload {
                                    ServletFileUpload upload;
                                }
                                """,
                        """
                                import org.apache.commons.fileupload2.jakarta.servlet5.JakartaServletFileUpload;

                                class Upload {
                                    JakartaServletFileUpload upload;
                                }
                                """
                ),
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>commons-fileupload</groupId>
                                            <artifactId>commons-fileupload</artifactId>
                                            <version>1.5</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.apache.commons</groupId>
                                            <artifactId>commons-fileupload2-jakarta-servlet5</artifactId>
                                            <version>2.0.0-M5</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Test
    void changeCommonsFileupload2JakartaMilestoneToJakartaServlet5() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.apache.commons</groupId>
                                            <artifactId>commons-fileupload2-jakarta</artifactId>
                                            <version>2.0.0-M1</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.apache.commons</groupId>
                                            <artifactId>commons-fileupload2-jakarta-servlet5</artifactId>
                                            <version>2.0.0-M5</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Test
    void migrateFileupload1Types() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.fileupload.FileItem;
                                import org.apache.commons.fileupload.FileUploadException;
                                import org.apache.commons.fileupload.disk.DiskFileItemFactory;
                                import org.apache.commons.fileupload.servlet.FileCleanerCleanup;
                                import org.apache.commons.fileupload.servlet.ServletFileUpload;
                                import org.apache.commons.fileupload.servlet.ServletRequestContext;

                                class Upload {
                                    FileItem item;
                                    FileUploadException exception;
                                    DiskFileItemFactory factory;
                                    FileCleanerCleanup cleaner;
                                    ServletFileUpload upload;
                                    ServletRequestContext context;
                                }
                                """,
                        """
                                import org.apache.commons.fileupload2.core.FileItem;
                                import org.apache.commons.fileupload2.core.FileUploadException;
                                import org.apache.commons.fileupload2.core.DiskFileItemFactory;
                                import org.apache.commons.fileupload2.jakarta.servlet5.JakartaFileCleaner;
                                import org.apache.commons.fileupload2.jakarta.servlet5.JakartaServletFileUpload;
                                import org.apache.commons.fileupload2.jakarta.servlet5.JakartaServletRequestContext;

                                class Upload {
                                    FileItem item;
                                    FileUploadException exception;
                                    DiskFileItemFactory factory;
                                    JakartaFileCleaner cleaner;
                                    JakartaServletFileUpload upload;
                                    JakartaServletRequestContext context;
                                }
                                """
                )
        );
    }

    @Test
    void migrateFileupload2JakartaMilestonePackage() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.apache.commons.fileupload2.jakarta.JakartaServletFileUpload;

                                class Upload {
                                    JakartaServletFileUpload upload;
                                }
                                """,
                        """
                                import org.apache.commons.fileupload2.jakarta.servlet5.JakartaServletFileUpload;

                                class Upload {
                                    JakartaServletFileUpload upload;
                                }
                                """
                )
        );
    }

    @Test
    void migrateEveryModuleOfRepositoryUsingServletClasses() {
        rewriteRun(
                mavenProject("parent",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>parent</artifactId>
                                            <version>1.0</version>
                                            <packaging>pom</packaging>
                                            <modules>
                                                <module>web</module>
                                                <module>service</module>
                                            </modules>
                                            <dependencyManagement>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>commons-fileupload</groupId>
                                                        <artifactId>commons-fileupload</artifactId>
                                                        <version>1.5</version>
                                                    </dependency>
                                                </dependencies>
                                            </dependencyManagement>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>parent</artifactId>
                                            <version>1.0</version>
                                            <packaging>pom</packaging>
                                            <modules>
                                                <module>web</module>
                                                <module>service</module>
                                            </modules>
                                            <dependencyManagement>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.apache.commons</groupId>
                                                        <artifactId>commons-fileupload2-jakarta-servlet5</artifactId>
                                                        <version>2.0.0-M5</version>
                                                    </dependency>
                                                </dependencies>
                                            </dependencyManagement>
                                        </project>
                                        """
                        ),
                        mavenProject("web",
                                //language=java
                                java(
                                        """
                                                import org.apache.commons.fileupload.servlet.ServletFileUpload;

                                                class Upload {
                                                    ServletFileUpload upload;
                                                }
                                                """,
                                        """
                                                import org.apache.commons.fileupload2.jakarta.servlet5.JakartaServletFileUpload;

                                                class Upload {
                                                    JakartaServletFileUpload upload;
                                                }
                                                """
                                )
                        ),
                        mavenProject("service",
                                //language=java
                                java(
                                        """
                                                import org.apache.commons.fileupload.FileItem;

                                                class Store {
                                                    void save(FileItem item) {
                                                    }
                                                }
                                                """,
                                        """
                                                import org.apache.commons.fileupload2.core.FileItem;

                                                class Store {
                                                    void save(FileItem item) {
                                                    }
                                                }
                                                """
                                ),
                                //language=xml
                                pomXml(
                                        """
                                                <project>
                                                    <modelVersion>4.0.0</modelVersion>
                                                    <parent>
                                                        <groupId>com.example</groupId>
                                                        <artifactId>parent</artifactId>
                                                        <version>1.0</version>
                                                    </parent>
                                                    <artifactId>service</artifactId>
                                                    <dependencies>
                                                        <dependency>
                                                            <groupId>commons-fileupload</groupId>
                                                            <artifactId>commons-fileupload</artifactId>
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
                                                        <version>1.0</version>
                                                    </parent>
                                                    <artifactId>service</artifactId>
                                                    <dependencies>
                                                        <dependency>
                                                            <groupId>org.apache.commons</groupId>
                                                            <artifactId>commons-fileupload2-jakarta-servlet5</artifactId>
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
    void changeCommonsFileuploadToJakartaServlet5InGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                mavenProject("demo",
                        //language=java
                        java(
                                """
                                        import org.apache.commons.fileupload.servlet.ServletFileUpload;

                                        class Upload {
                                            ServletFileUpload upload;
                                        }
                                        """,
                                """
                                        import org.apache.commons.fileupload2.jakarta.servlet5.JakartaServletFileUpload;

                                        class Upload {
                                            JakartaServletFileUpload upload;
                                        }
                                        """
                        ),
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
                                            implementation 'commons-fileupload:commons-fileupload:1.5'
                                        }
                                        """,
                                """
                                        plugins {
                                            id 'java'
                                        }

                                        repositories {
                                            mavenCentral()
                                        }

                                        dependencies {
                                            implementation 'org.apache.commons:commons-fileupload2-jakarta-servlet5:2.0.0-M5'
                                        }
                                        """
                        )
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void keepFileupload1WithoutServletClasses() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.apache.commons.fileupload.MultipartStream;

                                    class Parts {
                                        MultipartStream stream;
                                    }
                                    """
                    ),
                    //language=xml
                    pomXml(
                            """
                                    <project>
                                        <modelVersion>4.0.0</modelVersion>
                                        <groupId>com.example</groupId>
                                        <artifactId>demo</artifactId>
                                        <version>1.0</version>
                                        <dependencies>
                                            <dependency>
                                                <groupId>commons-fileupload</groupId>
                                                <artifactId>commons-fileupload</artifactId>
                                                <version>1.5</version>
                                            </dependency>
                                        </dependencies>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void leaveJakartaServlet5Untouched() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.apache.commons.fileupload2.jakarta.servlet5.JakartaServletFileUpload;

                                    class Upload {
                                        JakartaServletFileUpload upload;
                                    }
                                    """
                    )
            );
        }
    }
}
