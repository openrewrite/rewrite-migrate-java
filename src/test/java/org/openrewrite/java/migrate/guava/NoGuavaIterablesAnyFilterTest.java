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
import static org.openrewrite.java.Assertions.javaVersion;

class NoGuavaIterablesAnyFilterTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new NoGuavaIterablesAnyFilter())
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void replaceIterablesAny() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.ArrayList;
                                import java.util.Collection;
                                import java.util.Objects;

                                import com.google.common.base.Predicate;
                                import com.google.common.collect.Iterables;

                                class Test {
                                    boolean test(Collection<Object> collection, Predicate<Object> isNotNull) {
                                        return Iterables.any(collection, isNotNull);
                                    }
                                }
                                """,
                        """
                                import java.util.ArrayList;
                                import java.util.Collection;
                                import java.util.Objects;

                                import com.google.common.base.Predicate;

                                class Test {
                                    boolean test(Collection<Object> collection, Predicate<Object> isNotNull) {
                                        return collection.stream().anyMatch(isNotNull);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void iterablesAnyWithIterable() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.lang.Iterable;

                                import com.google.common.base.Predicate;
                                import com.google.common.collect.Iterables;

                                class Test {
                                    boolean test(Iterable<Object> iterable, Predicate<Object> isNotNull) {
                                        return Iterables.any(iterable, isNotNull);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceIterablesFilter() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Collection;

                                import com.google.common.base.Predicate;
                                import com.google.common.collect.Iterables;

                                class Test {
                                    Iterable<Object> test(Collection<Object> collection, Predicate<Object> isNotNull) {
                                        return Iterables.filter(collection, isNotNull);
                                    }
                                }
                                """,
                        """
                                import java.util.Collection;

                                import com.google.common.base.Predicate;

                                class Test {
                                    Iterable<Object> test(Collection<Object> collection, Predicate<Object> isNotNull) {
                                        return collection.stream().filter(isNotNull).toList();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void iterablesFilterWithIterable() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.lang.Iterable;

                                import com.google.common.base.Predicate;
                                import com.google.common.collect.Iterables;

                                class Test {
                                    Iterable<Object> test(Iterable<Object> iterable, Predicate<Object> isNotNull) {
                                        return Iterables.filter(iterable, isNotNull);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceIterablesFilterBeforeJava16() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Collection;

                                import com.google.common.base.Predicate;
                                import com.google.common.collect.Iterables;

                                class Test {
                                    Iterable<Object> test(Collection<Object> collection, Predicate<Object> isNotNull) {
                                        return Iterables.filter(collection, isNotNull);
                                    }
                                }
                                """,
                        """
                                import java.util.Collection;
                                import java.util.stream.Collectors;

                                import com.google.common.base.Predicate;

                                class Test {
                                    Iterable<Object> test(Collection<Object> collection, Predicate<Object> isNotNull) {
                                        return collection.stream().filter(isNotNull).collect(Collectors.toList());
                                    }
                                }
                                """,
                        spec -> spec.markers(javaVersion(11))
                )
        );
    }
}
