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
package org.openrewrite.java.migrate.net;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.java.Assertions.java;

class URLConstructorToURICreateTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new URLConstructorToURICreate());
    }

    @DocumentExample
    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/191")
    @Test
    void urlConstructor() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.net.URL;

                                class Test {
                                    void urlConstructor(String spec) throws Exception {
                                        URL url1 = new URL(spec);
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/620")
    @Test
    void urlCheckAbsolutePath() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.net.URL;

                                class Test {
                                    void urlConstructor() {
                                        URL url1 = new URL("https://test.com");
                                    }
                                }
                                """,
                        """
                                import java.net.URI;
                                import java.net.URL;

                                class Test {
                                    void urlConstructor() {
                                        URL url1 = URI.create("https://test.com").toURL();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removeUrlImport() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.net.URL;

                                class Test {
                                    void foo() {
                                        System.out.println(new URL("https://test.com"));
                                    }
                                }
                                """,
                        """
                                import java.net.URI;

                                class Test {
                                    void foo() {
                                        System.out.println(URI.create("https://test.com").toURL());
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/620")
    @Test
    void gradleUrl() {
        rewriteRun(
                //language=groovy
                buildGradle(
                        """
                                import java.net.URL
                                import java.util.concurrent.atomic.AtomicReference

                                def url = new AtomicReference<URL>()
                                url.set(new URL('https://www.reactive-streams.org/reactive-streams-1.0.3-javadoc/'))
                                """,
                        """
                                import java.net.URI
                                import java.net.URL
                                import java.util.concurrent.atomic.AtomicReference

                                def url = new AtomicReference<URL>()
                                url.set(URI.create('https://www.reactive-streams.org/reactive-streams-1.0.3-javadoc/').toURL())
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/620")
    @Test
    void urlCheckConstantAbsolutePath() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.net.URL;

                                class Test {
                                    private String goodURL = "https://test.com";
                                    private String badURL = "not/valid/url";
                                    void urlConstructor() {
                                        URL url1 = new URL(goodURL);
                                    }
                                }
                                """,
                        """
                                import java.net.URI;
                                import java.net.URL;

                                class Test {
                                    private String goodURL = "https://test.com";
                                    private String badURL = "not/valid/url";
                                    void urlConstructor() {
                                        URL url1 = URI.create(goodURL).toURL();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void urlCheckLocalVariableAbsolutePath() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.net.URL;

                                class Test {
                                    void urlConstructor() {
                                        String goodURL = "https://test.com";
                                        URL url1 = new URL(goodURL);
                                    }
                                }
                                """,
                        """
                                import java.net.URI;
                                import java.net.URL;

                                class Test {
                                    void urlConstructor() {
                                        String goodURL = "https://test.com";
                                        URL url1 = URI.create(goodURL).toURL();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/620")
    @Test
    void urlCheckRelativePath() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                //language=java
                java(
                        """
                                import java.net.URL;

                                class Test {
                                    void urlConstructor() {
                                        URL url1 = new URL("TEST-INF/test/testCase.wsdl");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void convertedWhereOnlyAnotherLocalOfItsNameIsReassigned() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.net.URL;

                                class Test {
                                    void m(boolean secure) throws Exception {
                                        if (secure) {
                                            String u = "https://test.com";
                                            System.out.println(new URL(u));
                                        } else {
                                            String u = "http://test.com";
                                            u = "not/valid/url";
                                            System.out.println(u);
                                        }
                                    }
                                }
                                """,
                        """
                                import java.net.URI;

                                class Test {
                                    void m(boolean secure) throws Exception {
                                        if (secure) {
                                            String u = "https://test.com";
                                            System.out.println(URI.create(u).toURL());
                                        } else {
                                            String u = "http://test.com";
                                            u = "not/valid/url";
                                            System.out.println(u);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void lambdaParameter() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URL;
                                    import java.util.function.Consumer;

                                    class Test {
                                        Consumer<String> foo() {
                                            return (url) -> System.out.println(new URL(url));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void urlCheckReassignedVariablePath() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URL;

                                    class Test {
                                        void urlConstructor() throws Exception {
                                            String url = "https://test.com";
                                            url = "not/valid/url";
                                            URL url1 = new URL(url);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void urlCheckFieldShadowedByLaterLocalPath() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URL;

                                    class Test {
                                        private String url = "not/valid/url";

                                        void urlConstructor() throws Exception {
                                            System.out.println(new URL(url));
                                            String url = "https://test.com";
                                            System.out.println(url);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void urlCheckFieldReassignedInAnotherMethodPath() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URL;

                                    class Test {
                                        private String url = "https://test.com";

                                        void setUrl() {
                                            this.url = "not/valid/url";
                                        }

                                        void urlConstructor() throws Exception {
                                            System.out.println(new URL(url));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/620")
        @Test
        void urlCheckConstantRelativePath() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URL;

                                    class Test {
                                        private String goodURL = "https://test.com";
                                        private String badURL = "not/valid/url";
                                        void urlConstructor() {
                                            URL url1 = new URL(badURL);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/620")
        @Test
        void urlCheckNullPath() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URL;

                                    class Test {
                                        void urlConstructor() {
                                            URL url1 = new URL(null);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/620")
        @Test
        void urlCheckMethodInvocationParameter() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.net.URL;

                                    class Test {
                                        void urlConstructor(String spec) throws Exception {
                                            URL url1 = new URL(getString());
                                        }

                                        String getString() {
                                            return "myURL";
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void loopVariableIsNotALaterLocalOfItsName() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.net.URL;
                                    import java.util.List;

                                    class Test {
                                        void m(List<String> list) throws Exception {
                                            for (String u : list) {
                                                System.out.println(new URL(u));
                                            }
                                            String u = "https://test.com";
                                            System.out.println(u);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void fieldAssignedFromAnotherClassOfTheFile() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.net.URL;

                                    class Test {
                                        static String u = "https://test.com";
                                        void m() throws Exception {
                                            System.out.println(new URL(u));
                                        }
                                    }

                                    class Other {
                                        void n() {
                                            Test.u = "not/valid/url";
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
