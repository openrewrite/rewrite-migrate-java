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

class NoGuavaPredicatesAndOrTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new NoGuavaPredicatesAndOr())
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void replacePredicatesAnd() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> combined = Predicates.and(isNotNull, isNotEmpty);
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> combined = isNotNull.and(isNotEmpty);
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesOr() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> combined = Predicates.or(isNotNull, isNotEmpty);
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> combined = isNotNull.or(isNotEmpty);
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesAndWithLambdas() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<String> combined = Predicates.and(s -> s != null, s -> s.length() > 5);
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<String> combined = ((Predicate<String>) s -> s != null).and(s -> s.length() > 5);
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesOrWithLambdas() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<String> combined = Predicates.or(s -> s != null, s -> s.length() > 5);
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<String> combined = ((Predicate<String>) s -> s != null).or(s -> s.length() > 5);
                                }
                                """
                )
        );
    }

    @Test
    void castWritesTypeArgumentsAsSource() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                import java.util.List;

                                class Test {
                                    Predicate<List<? extends Number>> nonEmpty(Predicate<List<? extends Number>> other) {
                                        return Predicates.and(l -> !l.isEmpty(), other);
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                import java.util.List;

                                class Test {
                                    Predicate<List<? extends Number>> nonEmpty(Predicate<List<? extends Number>> other) {
                                        return ((Predicate<List<? extends Number>>) l -> !l.isEmpty()).and(other);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void castImportsFunctionalType() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicates;

                                import java.util.stream.Stream;

                                class Test {
                                    long count(Stream<String> strings) {
                                        return strings.filter(Predicates.and(s -> s != null, s -> !s.isEmpty())).count();
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                import java.util.stream.Stream;

                                class Test {
                                    long count(Stream<String> strings) {
                                        return strings.filter(((Predicate<String>) s -> s != null).and(s -> !s.isEmpty())).count();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesAndWithMethodReference() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> combined = Predicates.and(Objects::nonNull, s -> s.length() > 5);
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> combined = ((Predicate<String>) Objects::nonNull).and(s -> s.length() > 5);
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesAndNestedCalls() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<Integer> isPositive = n -> n > 0;
                                    Predicate<Integer> isEven = n -> n % 2 == 0;
                                    Predicate<Integer> isLessThan100 = n -> n < 100;
                                    Predicate<Integer> combined = Predicates.and(isPositive, Predicates.and(isEven, isLessThan100));
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<Integer> isPositive = n -> n > 0;
                                    Predicate<Integer> isEven = n -> n % 2 == 0;
                                    Predicate<Integer> isLessThan100 = n -> n < 100;
                                    Predicate<Integer> combined = isPositive.and(isEven.and(isLessThan100));
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesOrNestedCalls() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<Integer> isPositive = n -> n > 0;
                                    Predicate<Integer> isEven = n -> n % 2 == 0;
                                    Predicate<Integer> isLessThan100 = n -> n < 100;
                                    Predicate<Integer> combined = Predicates.and(isPositive, Predicates.or(isEven, isLessThan100));
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<Integer> isPositive = n -> n > 0;
                                    Predicate<Integer> isEven = n -> n % 2 == 0;
                                    Predicate<Integer> isLessThan100 = n -> n < 100;
                                    Predicate<Integer> combined = isPositive.and(isEven.or(isLessThan100));
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/893")
    @Test
    void replacePredicatesAndWithMoreThanTwoParameters() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> containsA = s -> s.contains("A");
                                    Predicate<String> combined = Predicates.and(isNotNull, isNotEmpty, containsA);
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> containsA = s -> s.contains("A");
                                    Predicate<String> combined = isNotNull.and(isNotEmpty).and(containsA);
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/893")
    @Test
    void replacePredicatesOrWithMoreThanTwoParameters() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> containsA = s -> s.contains("A");
                                    Predicate<String> combined = Predicates.or(isNotNull, isNotEmpty, containsA);
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;

                                class Test {
                                    Predicate<String> isNotNull = s -> s != null;
                                    Predicate<String> isNotEmpty = s -> !s.isEmpty();
                                    Predicate<String> containsA = s -> s.contains("A");
                                    Predicate<String> combined = isNotNull.or(isNotEmpty).or(containsA);
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesAndWithOtherClassMethodAsParameters() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> getNotNullPredicate() {
                                        return Objects::nonNull;
                                    }
                                    Predicate<String> getMaxLengthPredicate() {
                                        return s -> s.length() > 5;
                                    }
                                    Predicate<String> combined = Predicates.and(getNotNullPredicate(), getMaxLengthPredicate());
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> getNotNullPredicate() {
                                        return Objects::nonNull;
                                    }
                                    Predicate<String> getMaxLengthPredicate() {
                                        return s -> s.length() > 5;
                                    }
                                    Predicate<String> combined = getNotNullPredicate().and(getMaxLengthPredicate());
                                }
                                """
                )
        );
    }

    @Test
    void replacePredicatesAndWithNotMethodAsParameters() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> getNotNullPredicate() {
                                        return Objects::nonNull;
                                    }
                                    Predicate<String> getMaxLengthPredicate() {
                                        return s -> s.length() > 5;
                                    }
                                    Predicate<String> combined = Predicates.and(Predicates.not(getNotNullPredicate()), getMaxLengthPredicate());
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> getNotNullPredicate() {
                                        return Objects::nonNull;
                                    }
                                    Predicate<String> getMaxLengthPredicate() {
                                        return s -> s.length() > 5;
                                    }
                                    Predicate<String> combined = Predicates.not(getNotNullPredicate()).and(getMaxLengthPredicate());
                                }
                                """
                )
        );
    }


    @Test
    void replacePredicatesAndWithEqualToMethodAsParameters() {
        //language=java
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> getNotNullPredicate() {
                                        return Objects::nonNull;
                                    }
                                    Predicate<String> getMaxLengthPredicate() {
                                        return s -> s.length() < 10;
                                    }
                                    Predicate<String> combined = Predicates.and(Predicates.equalTo("MyTest"), getMaxLengthPredicate());
                                }
                                """,
                        """
                                import com.google.common.base.Predicate;
                                import com.google.common.base.Predicates;
                                import java.util.Objects;

                                class Test {
                                    Predicate<String> getNotNullPredicate() {
                                        return Objects::nonNull;
                                    }
                                    Predicate<String> getMaxLengthPredicate() {
                                        return s -> s.length() < 10;
                                    }
                                    Predicate<String> combined = Predicates.equalTo("MyTest").and(getMaxLengthPredicate());
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void doNotReplaceWhenCastNeedsTypeVariable() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import com.google.common.base.Predicate;
                                    import com.google.common.base.Predicates;

                                    class Test {
                                        <T> Predicate<T> nonNull(Predicate<T> other) {
                                            return Predicates.and(t -> t != null, other);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotReplacePredicatesAndWithNotHandledPredicatesMethodAsFirstParameter() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import com.google.common.base.Predicate;
                                    import com.google.common.base.Predicates;

                                    import java.util.Collection;
                                    import java.util.Objects;

                                    class Test {
                                        Predicate<String> getMinSizePredicate() {
                                            return new Predicate<String>() {
                                                @Override
                                                public boolean apply(String input) {
                                                    return input.length() > 5;
                                                }
                                            };
                                        }

                                        public void test(Collection<String> aCollection) {
                                            Predicate<String> combined = Predicates.and(Predicates.in(aCollection), getMinSizePredicate());
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotReplacePredicatesAndWithNotHandledPredicatesMethodAsSecondParameter() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import com.google.common.base.Predicate;
                                    import com.google.common.base.Predicates;

                                    import java.util.Collection;
                                    import java.util.Objects;

                                    class Test {
                                        Predicate<String> getMinSizePredicate() {
                                            return new Predicate<String>() {
                                                @Override
                                                public boolean apply(String input) {
                                                    return input.length() > 5;
                                                }
                                            };
                                        }

                                        public void test(Collection<String> aCollection) {
                                            Predicate<String> combined = Predicates.and(getMinSizePredicate(), Predicates.in(aCollection));
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
