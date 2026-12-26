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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class PreferJavaUtilPredicateTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResource(
                "/META-INF/rewrite/no-guava.yml",
                "org.openrewrite.java.migrate.guava.PreferJavaUtilPredicate")
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void changeTypeAndMethodName() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Predicate;

                                class A {
                                    public static Predicate<String> makeStringPredicate() {
                                        return new Predicate<String>() {
                                            @Override
                                            public boolean apply(String input) {
                                                return input.isEmpty();
                                            }
                                        };
                                    }
                                }
                                """,
                        """
                                import java.util.function.Predicate;

                                class A {
                                    public static Predicate<String> makeStringPredicate() {
                                        return new Predicate<String>() {
                                            @Override
                                            public boolean test(String input) {
                                                return input.isEmpty();
                                            }
                                        };
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void predicatesNotToPredicate() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class A {
                                    public static Predicate<String> notEmptyPredicate() {
                                        Predicate<String> isEmpty = String::isEmpty;
                                        return Predicates.not(isEmpty);
                                    }
                                }
                                """,
                        """
                                import java.util.function.Predicate;

                                class A {
                                    public static Predicate<String> notEmptyPredicate() {
                                        Predicate<String> isEmpty = String::isEmpty;
                                        return Predicate.not(isEmpty);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void combinePredicates() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class A {
                                    Predicate<String> both(Predicate<String> a, Predicate<String> b) {
                                        return Predicates.and(a, b);
                                    }
                                }
                                """,
                        """
                                import java.util.function.Predicate;

                                class A {
                                    Predicate<String> both(Predicate<String> a, Predicate<String> b) {
                                        return a.and(b);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void predicatesNotBeforeJava11() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class A {
                                    Predicate<String> notEmpty(Predicate<String> isEmpty) {
                                        return Predicates.not(isEmpty);
                                    }
                                }
                                """,
                        """
                                import java.util.function.Predicate;

                                class A {
                                    Predicate<String> notEmpty(Predicate<String> isEmpty) {
                                        return isEmpty.negate();
                                    }
                                }
                                """,
                        spec -> spec.markers(javaVersion(8))
                )
        );
    }

    @Test
    void predicatesNotOfLambdaOrExpressionBeforeJava11() {
        rewriteRun(
                spec -> spec.allSources(s -> s.markers(javaVersion(8))),
                //language=java
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Lambda {
                                    Predicate<String> notEmpty() {
                                        return Predicates.not(s -> s.isEmpty());
                                    }

                                    Predicate<String> notEither(Predicate<String> isEmpty) {
                                        return Predicates.not(isEmpty);
                                    }
                                }
                                """
                ),

                //language=java
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class MethodReference {
                                    Predicate<String> notEmpty() {
                                        return Predicates.not(String::isEmpty);
                                    }
                                }
                                """
                ),

                //language=java
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Conditional {
                                    Predicate<String> notEither(boolean flag, Predicate<String> a, Predicate<String> b) {
                                        return Predicates.not(flag ? a : b);
                                    }
                                }
                                """,
                        """
                                import java.util.function.Predicate;

                                class Conditional {
                                    Predicate<String> notEither(boolean flag, Predicate<String> a, Predicate<String> b) {
                                        return (flag ? a : b).negate();
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/899")
        @Test
        void doNotChangeWhenUsingCollectionsFilter() {
            // Collections2.filter requires Guava Predicate as last parameter
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import com.google.common.base.Predicate;
                                    import com.google.common.collect.Collections2;
                                    import java.util.Collection;

                                    class Test {
                                        Predicate<String> notEmpty = new Predicate<String>() {
                                            @Override public boolean apply(String s) {
                                                return !s.isEmpty();
                                            }
                                        };

                                        public Collection<String> filterCollection(Collection<String> input) {
                                            return Collections2.filter(input, notEmpty);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotCombinePredicatesPassedToGuava() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import com.google.common.base.Predicate;
                                    import com.google.common.base.Predicates;
                                    import com.google.common.collect.Iterables;

                                    class A {
                                        Iterable<String> both(Iterable<String> strings, Predicate<String> a, Predicate<String> b) {
                                            return Iterables.filter(strings, Predicates.and(a, b));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotConvertWhenAnAndCallStaysOnGuava() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import com.google.common.base.Predicate;
                                    import com.google.common.base.Predicates;

                                    class A {
                                        Predicate<String> isA = Predicates.equalTo("a");
                                        Predicate<String> isNotNullA = Predicates.and(isA, Predicates.notNull());
                                    }
                                    """
                    )
            );
        }

        @Test
        void keepPredicatesNotOfSupertypeBeforeJava11() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import com.google.common.base.Predicate;
                                    import com.google.common.base.Predicates;

                                    class A {
                                        Predicate<String> notNull(Predicate<Object> isNull) {
                                            return Predicates.not(isNull);
                                        }
                                    }
                                    """,
                            spec -> spec.markers(javaVersion(8))
                    )
            );
        }
    }
}
