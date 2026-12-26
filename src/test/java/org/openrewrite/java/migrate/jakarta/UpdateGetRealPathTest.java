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
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UpdateGetRealPathTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
                .classpathFromResources(new InMemoryExecutionContext(),
                        "jakarta.servlet-api-5.0.0"))
                .recipe(new UpdateGetRealPath());
    }

    @DocumentExample
    @Test
    void servletReplacements() {
        rewriteRun(
                //language=java
                java(
                        """
                                import jakarta.servlet.http.HttpServletRequest;
                                import jakarta.servlet.http.HttpServletRequestWrapper;
                                class Foo {
                                    void bar(HttpServletRequest request, HttpServletRequestWrapper wrapper) throws Exception {
                                        request.getRealPath("");
                                        wrapper.getRealPath("");
                                    }
                                }
                                """,
                        """
                                import jakarta.servlet.http.HttpServletRequest;
                                import jakarta.servlet.http.HttpServletRequestWrapper;
                                class Foo {
                                    void bar(HttpServletRequest request, HttpServletRequestWrapper wrapper) throws Exception {
                                        request.getServletContext().getRealPath("");
                                        wrapper.getServletContext().getRealPath("");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void nestedInArgumentsAndSelect() {
        rewriteRun(
                //language=java
                java(
                        """
                                import jakarta.servlet.ServletRequest;
                                import java.nio.file.Paths;
                                class Foo {
                                    void bar(ServletRequest request) {
                                        Paths.get(request.getRealPath("/"));
                                        request.getRealPath("/").length();
                                        System.out.println(request.getRealPath(request.getRealPath("/")));
                                    }
                                }
                                """,
                        """
                                import jakarta.servlet.ServletRequest;
                                import java.nio.file.Paths;
                                class Foo {
                                    void bar(ServletRequest request) {
                                        Paths.get(request.getServletContext().getRealPath("/"));
                                        request.getServletContext().getRealPath("/").length();
                                        System.out.println(request.getServletContext().getRealPath(request.getServletContext().getRealPath("/")));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void unqualifiedInsideWrapperSubclass() {
        rewriteRun(
                //language=java
                java(
                        """
                                import jakarta.servlet.http.HttpServletRequest;
                                import jakarta.servlet.http.HttpServletRequestWrapper;
                                class MyWrapper extends HttpServletRequestWrapper {
                                    MyWrapper(HttpServletRequest request) {
                                        super(request);
                                    }
                                    String root() {
                                        return getRealPath("/");
                                    }
                                }
                                """,
                        """
                                import jakarta.servlet.http.HttpServletRequest;
                                import jakarta.servlet.http.HttpServletRequestWrapper;
                                class MyWrapper extends HttpServletRequestWrapper {
                                    MyWrapper(HttpServletRequest request) {
                                        super(request);
                                    }
                                    String root() {
                                        return getServletContext().getRealPath("/");
                                    }
                                }
                                """
                )
        );
    }
}
