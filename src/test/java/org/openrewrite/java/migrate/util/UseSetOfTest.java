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
package org.openrewrite.java.migrate.util;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class UseSetOfTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UseSetOf())
                .allSources(s -> s.markers(javaVersion(10)));
    }

    @DocumentExample
    @Test
    void anonymousHashSetWithAdd() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    Set<String> s = new HashSet<>() {{
                                        add("a");
                                        add("b");
                                    }};
                                }
                                """,
                        """
                                import java.util.Set;

                                class Test {
                                    Set<String> s = Set.of("a", "b");
                                }
                                """
                )
        );
    }

    @Test
    void anonymousHashSetInMethod() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    void foo() {
                                        Set<String> s = new HashSet<>() {{
                                            add("x");
                                            add("y");
                                            add("z");
                                        }};
                                    }
                                }
                                """,
                        """
                                import java.util.Set;

                                class Test {
                                    void foo() {
                                        Set<String> s = Set.of("x", "y", "z");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void anonymousHashSetWithNonStringTypes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    private static final String CONST = "constant";

                                    void foo() {
                                        new HashSet<>() {{
                                            add(CONST);
                                            add("literal");
                                        }};
                                    }
                                }
                                """,
                        """
                                import java.util.Set;

                                class Test {
                                    private static final String CONST = "constant";

                                    void foo() {
                                        Set.of(CONST, "literal");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void singleElement() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    Set<Integer> s = new HashSet<>() {{
                                        add(1);
                                    }};
                                }
                                """,
                        """
                                import java.util.Set;

                                class Test {
                                    Set<Integer> s = Set.of(1);
                                }
                                """
                )
        );
    }

    @Test
    void transformsWhenUsedAsMethodArgument() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    void process(Set<String> set) {}

                                    void foo() {
                                        process(new HashSet<>() {{
                                            add("a");
                                        }});
                                    }
                                }
                                """,
                        """
                                import java.util.Set;

                                class Test {
                                    void process(Set<String> set) {}

                                    void foo() {
                                        process(Set.of("a"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void prosePreservesCommentsOnAddStatements() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    void m() {
                                        Set<String> tags = new HashSet<>();
                                        // primary
                                        tags.add("alpha");
                                        tags.add("beta");
                                    }
                                }
                                """,
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    void m() {
                                        Set<String> tags = new HashSet<>(Set.of(
                                                // primary
                                                "alpha",
                                                "beta"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void proseAddChainCollapsedIntoHashSetConstructor() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    void m() {
                                        Set<String> tags = new HashSet<>();
                                        tags.add("alpha");
                                        tags.add("beta");
                                        tags.add("gamma");
                                    }
                                }
                                """,
                        """
                                import java.util.HashSet;
                                import java.util.Set;

                                class Test {
                                    void m() {
                                        Set<String> tags = new HashSet<>(Set.of(
                                                "alpha",
                                                "beta",
                                                "gamma"));
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void doesNotChangeHashSetWithConstructorArgs() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.HashSet;
                                    import java.util.Set;

                                    class Test {
                                        Set<String> existing = Set.of("x");
                                        Set<String> s = new HashSet<>(existing) {{
                                            add("a");
                                        }};
                                    }
                                    """
                    )
            );
        }

        @Test
        void doesNotChangeWhenContainsNonAddStatements() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.HashSet;
                                    import java.util.Set;

                                    class Test {
                                        Set<String> s = new HashSet<>() {{
                                            add("a");
                                            System.out.println("debug");
                                            add("b");
                                        }};
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/1181")
        @Test
        void doNotChangeLinkedHashSetBuiltWithAddStatements() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.LinkedHashSet;

                                    class Test {
                                        void m() {
                                            LinkedHashSet<String> tags = new LinkedHashSet<>();
                                            tags.add("alpha");
                                            tags.add("beta");
                                            tags.add("gamma");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/1181")
        @Test
        void doNotChangeTreeSetBuiltWithAddStatements() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.Set;
                                    import java.util.TreeSet;

                                    class Test {
                                        void m() {
                                            Set<String> tags = new TreeSet<>();
                                            tags.add("alpha");
                                            tags.add("beta");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/1181")
        @Test
        void doNotChangeAnonymousLinkedHashSet() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.LinkedHashSet;
                                    import java.util.Set;

                                    class Test {
                                        static final Set<String> ORDERED = new LinkedHashSet<>() {{
                                            add("alpha");
                                            add("beta");
                                        }};
                                    }
                                    """
                    )
            );
        }

        @Test
        void proseSingleAddBelowThresholdLeftAlone() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.HashSet;
                                    import java.util.Set;

                                    class Test {
                                        void m() {
                                            Set<String> tags = new HashSet<>();
                                            tags.add("alpha");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void proseInterveningStatementStopsAccumulation() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.HashSet;
                                    import java.util.Set;

                                    class Test {
                                        void m() {
                                            Set<String> tags = new HashSet<>();
                                            tags.add("alpha");
                                            System.out.println("debug");
                                            tags.add("beta");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void proseArgReferencingTargetIsBail() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.HashSet;
                                    import java.util.Set;

                                    class Test {
                                        void m() {
                                            Set<String> tags = new HashSet<>();
                                            tags.add("first");
                                            tags.add("size:" + tags.size());
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void proseNullArgIsBail() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.HashSet;
                                    import java.util.Set;

                                    class Test {
                                        void m() {
                                            Set<String> tags = new HashSet<>();
                                            tags.add("alpha");
                                            tags.add(null);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void proseRawSetLeftAlone() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.HashSet;
                                    import java.util.Set;

                                    class Test {
                                        void m() {
                                            Set tags = new HashSet();
                                            tags.add("alpha");
                                            tags.add("beta");
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
