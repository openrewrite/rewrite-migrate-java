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

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.ExecutionContext;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Result;
import org.openrewrite.SourceFile;
import org.openrewrite.internal.InMemoryLargeSourceSet;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.migrate.table.PackageHtmlConversions;
import org.openrewrite.java.tree.J;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;
import org.openrewrite.tree.ParseError;
import org.openrewrite.xml.XmlParser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.migrate.table.PackageHtmlConversions.Outcome.*;
import static org.openrewrite.test.SourceSpecs.text;
import static org.openrewrite.xml.Assertions.html;

class ConvertPackageHtmlToPackageInfoTest implements RewriteTest {

    private static final Charset WINDOWS_1252 = Charset.forName("Windows-1252");
    private static final String DIRECTORY = "src/main/java/com/acme/util/";
    private static final String PACKAGE_HTML = DIRECTORY + "package.html";
    private static final String PACKAGE_INFO = DIRECTORY + "package-info.java";

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ConvertPackageHtmlToPackageInfo());
    }

    private static SourceSpecs strings() {
        return java(
                """
                        package com.acme.util;

                        public class Strings {
                        }
                        """,
                spec -> spec.path(DIRECTORY + "Strings.java")
        );
    }

    private static SourceSpecs converted(String before) {
        return html(before, null, spec -> spec.path(PACKAGE_HTML));
    }

    private static SourceSpecs generated(String after) {
        return java(null, after, spec -> spec.path(PACKAGE_INFO));
    }

    @DocumentExample
    @Test
    void convertBody() {
        rewriteRun(
                spec -> spec.dataTable(PackageHtmlConversions.Row.class, rows ->
                        assertThat(rows).containsExactly(new PackageHtmlConversions.Row(PACKAGE_HTML, CONVERTED, null))),
                strings(),
                converted(
                        """
                                <!DOCTYPE HTML PUBLIC "-//W3C//DTD HTML 3.2 Final//EN">
                                <html>
                                  <head>
                                    <title>Utilities</title>
                                  </head>
                                  <body bgcolor="white">
                                    Utilities for <b>text</b>, such as {@link com.acme.util.Strings}.

                                    <p>Use {@code Strings} &amp; friends.</p>
                                    <ul>
                                      <li>One</li>
                                    </ul>

                                    @since 1.2
                                    @see com.acme.util.Strings
                                  </body>
                                </html>
                                """
                ),
                generated(
                        """
                                /**
                                 * Utilities for <b>text</b>, such as {@link com.acme.util.Strings}.
                                 *
                                 * <p>Use {@code Strings} &amp; friends.</p>
                                 * <ul>
                                 *   <li>One</li>
                                 * </ul>
                                 *
                                 * @since 1.2
                                 * @see com.acme.util.Strings
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void bodyOnOneLine() {
        rewriteRun(
                strings(),
                converted("<html><body>Utilities.</body></html>"),
                generated(
                        """
                                /**
                                 * Utilities.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void keepLicenseOutsideBody() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <!--
                                /*
                                 * Copyright 2005 Acme.
                                 *
                                 * Licensed under the Acme License.
                                 */
                                -->
                                <html>
                                <head>
                                <!-- Generated by hand -->
                                </head>
                                <body>
                                Utilities.
                                </body>
                                </html>
                                """
                ),
                generated(
                        """
                                /*
                                 * Copyright 2005 Acme.
                                 *
                                 * Licensed under the Acme License.
                                 */
                                /**
                                 * Utilities.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void keepLicenseOnTheLinesOfItsDelimiters() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <!-- /* Copyright 2005 Acme */ -->
                                <!--
                                  /** Licensed under the
                                    * Acme License. */
                                -->
                                <html><body>Utilities.</body></html>
                                """
                ),
                generated(
                        """
                                /*
                                 * Copyright 2005 Acme
                                 */
                                /*
                                 * Licensed under the
                                 * Acme License.
                                 */
                                /**
                                 * Utilities.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void keepIndentationInPre() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <html>
                                <body>
                                    Example:
                                    <PRE>
                                if (blank) {
                                    return;
                                }

                                    </PRE>
                                    Done.
                                </body>
                                </html>
                                """
                ),
                generated(
                        """
                                /**
                                 * Example:
                                 * <PRE>
                                 * if (blank) {
                                 *     return;
                                 * }
                                 *
                                 *     </PRE>
                                 * Done.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void escapeCommentEndAndUnicodeEscapes(@TempDir Path temp) {
        rewriteRun(
                strings(),
                converted(
                        """
                                <html>
                                <body>
                                Matches src/*/java in C:\\users, "\\u00e9" and {@code \\u00e9}, but not \\\\users.
                                </body>
                                </html>
                                """
                ),
                java(
                        null,
                        """
                                /**
                                 * Matches src/*&#47;java in C:\\u005cusers, "\\u005cu00e9" and {@code \\u005cu00e9}, but not \\\\users.
                                 */
                                package com.acme.util;
                                """,
                        spec -> spec.path(PACKAGE_INFO).afterRecipe(cu -> {
                            assertThat(cu.getPackageDeclaration().getPackageName()).isEqualTo("com.acme.util");
                            Path packageInfo = Files.writeString(temp.resolve("package-info.java"), cu.printAll());
                            assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, packageInfo.toString())).isZero();
                        })
                )
        );
    }

    @Test
    void sloppyHtml() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <HTML>
                                <BODY BGCOLOR=white>
                                Utilities.
                                <P>
                                First
                                <UL>
                                <LI>One
                                <LI>Two<BR>
                                </UL>
                                <P>Last
                                </BODY>
                                </HTML>
                                """
                ),
                generated(
                        """
                                /**
                                 * Utilities.
                                 * <P>
                                 * First
                                 * <UL>
                                 * <LI>One
                                 * <LI>Two<BR>
                                 * </UL>
                                 * <P>Last
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void pageThatDoesNotParseAsMarkup() {
        rewriteRun(
                strings(),
                text(
                        """
                                <!-- Copyright 2005 Acme -->
                                <HTML>
                                <BODY>
                                Utilities.
                                </pre>
                                </BODY>
                                </HTML>
                                """,
                        null,
                        spec -> spec.path(PACKAGE_HTML)
                ),
                generated(
                        """
                                /*
                                 * Copyright 2005 Acme
                                 */
                                /**
                                 * Utilities.
                                 * </pre>
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void strayEndTagDoesNotEndBody() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <html>
                                <body>
                                <ul>
                                <li>One
                                </ul> </p>

                                <p>Last.
                                </body>
                                </html>
                                """
                ),
                generated(
                        """
                                /**
                                 * <ul>
                                 * <li>One
                                 * </ul> </p>
                                 *
                                 * <p>Last.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void contentOfMain() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <html>
                                <body>
                                <main role="main">
                                Utilities.
                                </main>
                                </body>
                                </html>
                                """
                ),
                generated(
                        """
                                /**
                                 * Utilities.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void licenseInHead() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <!DOCTYPE HTML PUBLIC "-//W3C//DTD HTML 3.2 Final//EN">
                                <html><head><title>
                                acme
                                <!--
                                  Copyright Acme.
                                -->
                                </title><link rel="stylesheet" href="style.css"></head>
                                <body>Utilities.</body></html>
                                """
                ),
                generated(
                        """
                                /*
                                 * Copyright Acme.
                                 */
                                /**
                                 * Utilities.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void contentBeforeMain() {
        rewriteRun(
                strings(),
                converted("<html><body><h1>Utilities</h1><main>Text.</main></body></html>"),
                generated(
                        """
                                /**
                                 * <h1>Utilities</h1><main>Text.</main>
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void sourcePackageNamedResources() {
        rewriteRun(
                java("package acme.resources; class Messages {}", spec -> spec.path("src/acme/resources/Messages.java")),
                html("<html><body>Messages.</body></html>", null, spec -> spec.path("src/acme/resources/package.html")),
                java(
                        null,
                        """
                                /**
                                 * Messages.
                                 */
                                package acme.resources;
                                """,
                        spec -> spec.path("src/acme/resources/package-info.java")
                )
        );
    }

    @Test
    void bodyTagsInComments() {
        rewriteRun(
                strings(),
                converted(
                        """
                                <html>
                                <!-- <body>Template</body> -->
                                <body>
                                Utilities. <!-- </body> -->
                                </body>
                                </html>
                                """
                ),
                generated(
                        """
                                /**
                                 * Utilities. <!-- </body> -->
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void pageThatFailsToParse() {
        ExecutionContext ctx = new InMemoryExecutionContext(t -> {
        });
        SourceFile page = new XmlParser().parse(ctx, "<html><body><p><code>Utilities.</p></body></html>").findFirst().orElseThrow()
                .withSourcePath(Path.of(PACKAGE_HTML));
        assertThat(page).isInstanceOf(ParseError.class);
        SourceFile source = JavaParser.fromJavaVersion().build().parse(ctx, "package com.acme.util; class Strings {}").findFirst().orElseThrow()
                .withSourcePath(Path.of(DIRECTORY + "Strings.java"));

        List<Result> results = new ConvertPackageHtmlToPackageInfo()
                .run(new InMemoryLargeSourceSet(List.of(page, source)), ctx).getChangeset().getAllResults();

        assertThat(results).hasSize(2);
        assertThat(results).filteredOn(result -> result.getAfter() == null).singleElement()
                .extracting(Result::getBefore).isSameAs(page);
        assertThat(results).filteredOn(result -> result.getBefore() == null).singleElement()
                .extracting(result -> result.getAfter().printAll()).isEqualTo(
                """
                        /**
                         * <p><code>Utilities.</p>
                         */
                        package com.acme.util;
                        """
        );
    }

    @Test
    void keepBytesInTheEncodingOfTheProject() {
        rewriteRun(
                java(
                        "package com.acme.util; class Café {}",
                        spec -> spec.path(DIRECTORY + "Café.java")
                                .mapBeforeRecipe(cu -> (J.CompilationUnit) cu.withCharset(WINDOWS_1252))
                ),
                html(
                        "<html><body>Café.</body></html>",
                        null,
                        spec -> spec.path(PACKAGE_HTML).mapBeforeRecipe(page -> page.withCharset(WINDOWS_1252))
                ),
                java(
                        null,
                        """
                                /**
                                 * Café.
                                 */
                                package com.acme.util;
                                """,
                        spec -> spec.path(PACKAGE_INFO)
                                .afterRecipe(cu -> assertThat(cu.getCharset()).isEqualTo(WINDOWS_1252))
                )
        );
    }

    @Test
    void windowsLineEndings() {
        rewriteRun(
                strings(),
                converted("<html>\r\n<body>\r\nUtilities.\r\n@since 1.2\r\n</body>\r\n</html>\r\n"),
                generated("/**\r\n * Utilities.\r\n * @since 1.2\r\n */\r\npackage com.acme.util;\r\n")
        );
    }

    @Test
    void escapeCharactersWhenProjectEncodingDiffers() {
        rewriteRun(
                java("package com.acme.util; class Ascii {}", spec -> spec.path(DIRECTORY + "Ascii.java")),
                java(
                        "package com.acme.util; class Café {}",
                        spec -> spec.path(DIRECTORY + "Café.java")
                                .mapBeforeRecipe(cu -> (J.CompilationUnit) cu.withCharset(StandardCharsets.ISO_8859_1))
                ),
                converted("<html><body>Café \\→ bar.</body></html>"),
                java(
                        null,
                        """
                                /**
                                 * Caf\\u00e9 \\u005c\\u2192 bar.
                                 */
                                package com.acme.util;
                                """,
                        spec -> spec.path(PACKAGE_INFO)
                                .afterRecipe(cu -> assertThat(cu.getCharset()).isEqualTo(StandardCharsets.ISO_8859_1))
                )
        );
    }

    @Test
    void declaredLatin1() {
        rewriteRun(
                strings(),
                html(
                        """
                                <html>
                                <head><meta http-equiv="Content-Type" content="text/html; charset=iso-8859-1"></head>
                                <body>Café.</body>
                                </html>
                                """,
                        null,
                        spec -> spec.path(PACKAGE_HTML).mapBeforeRecipe(page -> page.withCharset(WINDOWS_1252))
                ),
                generated(
                        """
                                /**
                                 * Caf\\u00e9.
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Test
    void generatedFileBelongsToTheSameProject() {
        rewriteRun(
                mavenProject("util",
                        strings(),
                        converted("<html><body>Utilities.</body></html>"),
                        java(
                                null,
                                """
                                        /**
                                         * Utilities.
                                         */
                                        package com.acme.util;
                                        """,
                                spec -> spec.path(PACKAGE_INFO)
                                        .afterRecipe(cu -> assertThat(cu.getMarkers().findFirst(JavaProject.class)).isPresent())
                        )
                )
        );
    }

    @Test
    void mergeIntoPackageInfoWithoutJavadoc() {
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "jaxb-api-2.3.1"))
                        .dataTable(PackageHtmlConversions.Row.class, rows ->
                                assertThat(rows).containsExactly(new PackageHtmlConversions.Row(PACKAGE_HTML, MERGED, null))),
                converted(
                        """
                                <!-- Copyright 2005 Acme -->
                                <html>
                                <body>
                                Utilities.
                                </body>
                                </html>
                                """
                ),
                java(
                        """
                                /*
                                 * Copyright 2020 Acme
                                 */
                                @XmlSchema(namespace = "https://acme.com")
                                package com.acme.util;

                                import javax.xml.bind.annotation.XmlSchema;
                                """,
                        """
                                /*
                                 * Copyright 2020 Acme
                                 */
                                /**
                                 * Utilities.
                                 */
                                @XmlSchema(namespace = "https://acme.com")
                                package com.acme.util;

                                import javax.xml.bind.annotation.XmlSchema;
                                """,
                        spec -> spec.path(PACKAGE_INFO)
                )
        );
    }

    @Test
    void mergeLicenseIntoPackageInfoWithoutOne() {
        rewriteRun(
                converted("<!-- Copyright 2005 Acme --><html><body>Utilities.</body></html>"),
                java(
                        """
                                @Deprecated
                                package com.acme.util;
                                """,
                        """
                                /*
                                 * Copyright 2005 Acme
                                 */
                                /**
                                 * Utilities.
                                 */
                                @Deprecated
                                package com.acme.util;
                                """,
                        spec -> spec.path(PACKAGE_INFO)
                )
        );
    }

    @Test
    void mergeWithLineEndingsOfPackageInfo() {
        rewriteRun(
                converted("<!-- Copyright 2005 Acme -->\n<html>\n<body>\nUtilities.\n@since 1.2\n</body>\n</html>\n"),
                java(
                        "@Deprecated\r\npackage com.acme.util;\r\n",
                        "/*\r\n * Copyright 2005 Acme\r\n */\r\n/**\r\n * Utilities.\r\n * @since 1.2\r\n */\r\n@Deprecated\r\npackage com.acme.util;\r\n",
                        spec -> spec.path(PACKAGE_INFO)
                )
        );
    }

    @Test
    void javaBestPracticesKeepsTraditionalJavadoc() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.JavaBestPractices"),
                strings(),
                converted("<html><body><p>Utilities.</p></body></html>"),
                generated(
                        """
                                /**
                                 * <p>Utilities.</p>
                                 */
                                package com.acme.util;
                                """
                )
        );
    }

    @Nested
    class NoChange {

        private static void assertSkipped(RecipeSpec spec, String reason) {
            spec.dataTable(PackageHtmlConversions.Row.class, rows ->
                    assertThat(rows).singleElement().satisfies(row -> {
                        assertThat(row.getOutcome()).isEqualTo(SKIPPED);
                        assertThat(row.getReason()).contains(reason);
                    }));
        }

        private static SourceSpecs kept(String page) {
            return html(page, spec -> spec.path(PACKAGE_HTML));
        }

        @Test
        void packageInfoWithJavadoc() {
            rewriteRun(
                    spec -> assertSkipped(spec, "already has Javadoc"),
                    kept("<html><body>Utilities.</body></html>"),
                    java(
                            """
                                    /** Text utilities. */
                                    @Deprecated
                                    package com.acme.util;
                                    """,
                            spec -> spec.path(PACKAGE_INFO)
                    )
            );
        }

        @Test
        void packageInfoWithMarkdownJavadoc() {
            rewriteRun(
                    spec -> assertSkipped(spec, "already has Javadoc"),
                    kept("<html><body>Utilities.</body></html>"),
                    java(
                            """
                                    /// Text utilities.
                                    package com.acme.util;
                                    """,
                            spec -> spec.path(PACKAGE_INFO)
                    )
            );
        }

        @Test
        void noJavaSources() {
            rewriteRun(
                    spec -> assertSkipped(spec, "no Java sources"),
                    kept("<html><body>Utilities.</body></html>")
            );
        }

        @Test
        void conflictingPackages() {
            rewriteRun(
                    spec -> assertSkipped(spec, "different packages"),
                    strings(),
                    java("package com.acme.other; class Other {}", spec -> spec.path(DIRECTORY + "Other.java")),
                    kept("<html><body>Utilities.</body></html>")
            );
        }

        @Test
        void defaultPackage() {
            rewriteRun(
                    spec -> assertSkipped(spec, "default package"),
                    java("class Strings {}", spec -> spec.path("src/Strings.java")),
                    html("<html><body>Utilities.</body></html>", spec -> spec.path("src/package.html"))
            );
        }

        @Test
        void emptyBody() {
            rewriteRun(
                    spec -> assertSkipped(spec, "empty"),
                    strings(),
                    kept("<html><body> </body></html>")
            );
        }

        @Test
        void withoutBody() {
            rewriteRun(
                    spec -> assertSkipped(spec, "have a <body>"),
                    strings(),
                    kept("<html><head><title>Utilities</title></head></html>")
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "/* NOTICE: This file has been changed. */\n<html><body>Utilities.</body></html>",
                "<html><body>Utilities.</body><body>More.</body></html>",
                "<html><body><main>Utilities.</main><img src=\"doc-files/diagram.png\"></body></html>"
        })
        void contentOutsideBody(String page) {
            rewriteRun(
                    spec -> assertSkipped(spec, "outside of its <body>"),
                    strings(),
                    kept(page)
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "<html><head><meta charset=\"windows-1251\"></head><body>Òåêñò</body></html>",
                "<html><body>•\\u</body></html>"
        })
        void bytesThatAreNotSafeToKeep(String page) {
            rewriteRun(
                    spec -> assertSkipped(spec, "encoding"),
                    java(
                            "package com.acme.util; class Café {}",
                            spec -> spec.path(DIRECTORY + "Café.java")
                                    .mapBeforeRecipe(cu -> (J.CompilationUnit) cu.withCharset(WINDOWS_1252))
                    ),
                    html(page, spec -> spec.path(PACKAGE_HTML).mapBeforeRecipe(doc -> doc.withCharset(WINDOWS_1252)))
            );
        }

        @Test
        void resource() {
            rewriteRun(
                    spec -> assertSkipped(spec, "are resources"),
                    java("package com.acme; class Fixture {}", spec -> spec.path("src/test/resources/com/acme/Fixture.java")),
                    html("<html><body>Fixture.</body></html>", spec -> spec.path("src/test/resources/com/acme/package.html"))
            );
        }

        @Test
        void commentEndInCodeTag() {
            rewriteRun(
                    spec -> assertSkipped(spec, "can not be escaped"),
                    strings(),
                    kept("<html><body>Ends with {@code if (a) { b(); } /* c */}.</body></html>")
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {"Caf\uFFFD", "\u001B$B%F\u001B(B"})
        void undecodableCharacters(String text) {
            rewriteRun(
                    spec -> assertSkipped(spec, "could not be decoded"),
                    strings(),
                    kept("<html><body>" + text + "</body></html>")
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "<html><body>ƒeƒXƒg</body></html>",
                "<html><head><meta charset=\"Shift_JIS\"></head><body>ƒeƒXƒg</body></html>",
                "<html><body>ƒeƒXƒg {@code charset=iso-8859-1}</body></html>"
        })
        void notDeclaredInTheCharsetItWasReadIn(String page) {
            rewriteRun(
                    spec -> assertSkipped(spec, "encoding"),
                    strings(),
                    html(page, spec -> spec.path(PACKAGE_HTML).mapBeforeRecipe(doc -> doc.withCharset(WINDOWS_1252)))
            );
        }

        @Test
        void overviewAndDocFiles() {
            rewriteRun(
                    strings(),
                    html("<html><body>Overview.</body></html>", spec -> spec.path("src/main/java/overview.html")),
                    html("<html><body>Notes.</body></html>", spec -> spec.path(DIRECTORY + "doc-files/notes.html"))
            );
        }
    }
}
