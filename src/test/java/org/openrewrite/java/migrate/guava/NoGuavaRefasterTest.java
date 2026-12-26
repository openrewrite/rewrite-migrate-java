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
package org.openrewrite.java.migrate.guava;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class NoGuavaRefasterTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new NoGuavaRefasterRecipes())
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void preconditionsCheckNotNullToObjectsRequireNonNull() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Preconditions;

                                class A {
                                    Object foo(Object obj) {
                                        return Preconditions.checkNotNull(obj);
                                    }
                                }
                                """,
                        """
                                import static java.util.Objects.requireNonNull;

                                class A {
                                    Object foo(Object obj) {
                                        return requireNonNull(obj);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preconditionsCheckNotNullToObjectsRequireNonNullStringArgument() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Preconditions;

                                class A {
                                    String foo(String str) {
                                        return Preconditions.checkNotNull(str);
                                    }
                                }
                                """,
                        """
                                import static java.util.Objects.requireNonNull;

                                class A {
                                    String foo(String str) {
                                        return requireNonNull(str);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preconditionsCheckNotNullToObjectsRequireNonNullTwoArguments() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Preconditions;

                                class A {
                                    Object foo(Object obj) {
                                        return Preconditions.checkNotNull(obj, "foo");
                                    }
                                }
                                """,
                        """
                                import static java.util.Objects.requireNonNull;

                                class A {
                                    Object foo(Object obj) {
                                        return requireNonNull(obj, "foo");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preconditionsCheckNotNullToObjectsRequireNonNullTwoArgumentsSecondObject() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Preconditions;

                                class A {
                                    Object foo(Object obj, StringBuilder description) {
                                        return Preconditions.checkNotNull(obj, description);
                                    }
                                }
                                """,
                        """
                                import static java.lang.String.valueOf;
                                import static java.util.Objects.requireNonNull;

                                class A {
                                    Object foo(Object obj, StringBuilder description) {
                                        return requireNonNull(obj, valueOf(description));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preconditionsCheckNotNullToObjectsRequireNonNullStatic() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static com.google.common.base.Preconditions.checkNotNull;

                                class A {
                                    Object foo(Object obj) {
                                        return checkNotNull(obj);
                                    }
                                }
                                """,
                        """
                                import static java.util.Objects.requireNonNull;

                                class A {
                                    Object foo(Object obj) {
                                        return requireNonNull(obj);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preconditionsCheckNotNullWithTemplateArgument() {
        // There's no direct replacement for this three arg lenient format variant
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Preconditions;

                                class A {
                                    Object foo(Object obj) {
                                        return Preconditions.checkNotNull(obj, "%s", "foo");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void mapsNewConcurrentMap() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.collect.Maps;

                                import java.util.concurrent.ConcurrentMap;

                                class A {
                                    ConcurrentMap<String, Integer> counts = Maps.newConcurrentMap();
                                }
                                """,
                        """
                                import java.util.concurrent.ConcurrentHashMap;
                                import java.util.concurrent.ConcurrentMap;

                                class A {
                                    ConcurrentMap<String, Integer> counts = new ConcurrentHashMap<>();
                                }
                                """
                )
        );
    }

    @Test
    void setsNewTreeSet() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.collect.Sets;

                                import java.util.Comparator;
                                import java.util.TreeSet;

                                class A {
                                    TreeSet<String> natural = Sets.newTreeSet();
                                    TreeSet<String> reversed = Sets.newTreeSet(Comparator.reverseOrder());
                                }
                                """,
                        """
                                import java.util.Comparator;
                                import java.util.TreeSet;

                                class A {
                                    TreeSet<String> natural = new TreeSet<>();
                                    TreeSet<String> reversed = new TreeSet<>(Comparator.reverseOrder());
                                }
                                """
                )
        );
    }

    @Test
    void stringsNullToEmpty() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Strings;

                                class A {
                                    String orEmpty(String s) {
                                        return Strings.nullToEmpty(s);
                                    }
                                }
                                """,
                        """
                                import java.util.Objects;

                                class A {
                                    String orEmpty(String s) {
                                        return Objects.toString(s, "");
                                    }
                                }
                                """
                ),
                //language=java
                java(
                        """
                                import com.google.common.base.Objects;
                                import com.google.common.base.Strings;

                                class B {
                                    boolean same(String a, String b) {
                                        return Objects.equal(a, b);
                                    }

                                    String orEmpty(String s) {
                                        return Strings.nullToEmpty(s);
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Objects;

                                class B {
                                    boolean same(String a, String b) {
                                        return Objects.equal(a, b);
                                    }

                                    String orEmpty(String s) {
                                        return java.util.Objects.toString(s, "");
                                    }
                                }
                                """
                )
        );
    }
}
