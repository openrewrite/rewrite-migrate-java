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
package org.openrewrite.java.migrate.lang;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class ReplaceUnusedVariablesWithUnderscoreTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new ReplaceUnusedVariablesWithUnderscore())
                .parser(JavaParser.fromJavaVersion())
                .allSources(s -> s.markers(javaVersion(25)));
    }

    @DocumentExample
    @Test
    void replaceUnusedForEachVariable() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.List;

                                class Test {
                                    int countOrders(List<String> orders) {
                                        int total = 0;
                                        for (String order : orders) {
                                            total++;
                                        }
                                        return total;
                                    }
                                }
                                """,
                        """
                                import java.util.List;

                                class Test {
                                    int countOrders(List<String> orders) {
                                        int total = 0;
                                        for (String _ : orders) {
                                            total++;
                                        }
                                        return total;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceUnusedCatchVariable() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    void parseNumber(String s) {
                                        try {
                                            Integer.parseInt(s);
                                        } catch (NumberFormatException ex) {
                                            System.out.println("Bad number: " + s);
                                        }
                                    }
                                }
                                """,
                        """
                                class Test {
                                    void parseNumber(String s) {
                                        try {
                                            Integer.parseInt(s);
                                        } catch (NumberFormatException _) {
                                            System.out.println("Bad number: " + s);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceUnusedLambdaParameter() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.stream.Stream;
                                import java.util.stream.Collectors;

                                class Test {
                                    void example() {
                                        Stream.of("a", "b", "c")
                                            .collect(Collectors.toMap(String::toUpperCase, item -> "NODATA"));
                                    }
                                }
                                """,
                        """
                                import java.util.stream.Stream;
                                import java.util.stream.Collectors;

                                class Test {
                                    void example() {
                                        Stream.of("a", "b", "c")
                                            .collect(Collectors.toMap(String::toUpperCase, _ -> "NODATA"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceUnusedParenthesizedLambdaParameter() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.stream.Stream;
                                import java.util.stream.Collectors;

                                class Test {
                                    void example() {
                                        Stream.of("a", "b", "c")
                                            .collect(Collectors.toMap(String::toUpperCase, (item) -> "NODATA"));
                                    }
                                }
                                """,
                        """
                                import java.util.stream.Stream;
                                import java.util.stream.Collectors;

                                class Test {
                                    void example() {
                                        Stream.of("a", "b", "c")
                                            .collect(Collectors.toMap(String::toUpperCase, _ -> "NODATA"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceUnusedTypedLambdaParameterKeepsParentheses() {
        rewriteRun(
                //language=java
                java(
                        """
                                package com.helloworld;

                                public class Main {
                                    interface Handler {
                                        String handle(RequestContext context);
                                    }

                                    static class RequestContext {}

                                    Handler route() {
                                        return (RequestContext rc) -> {
                                            return "result";
                                        };
                                    }
                                }
                                """,
                        """
                                package com.helloworld;

                                public class Main {
                                    interface Handler {
                                        String handle(RequestContext context);
                                    }

                                    static class RequestContext {}

                                    Handler route() {
                                        return (RequestContext _) -> {
                                            return "result";
                                        };
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void handleNestedLoops() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.List;

                                class Test {
                                    void example(List<List<String>> matrix) {
                                        for (List<String> row : matrix) {
                                            for (String item : row) {
                                                System.out.println();
                                            }
                                        }
                                    }
                                }
                                """,
                        """
                                import java.util.List;

                                class Test {
                                    void example(List<List<String>> matrix) {
                                        for (List<String> row : matrix) {
                                            for (String _ : row) {
                                                System.out.println();
                                            }
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void handleNestedLoopsBothUnused() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.List;

                                class Test {
                                    void test(List<List<String>> matrix) {
                                        int count = 0;
                                        for (List<String> row : matrix) {
                                            for (String item : matrix.get(0)) {
                                                count++;
                                            }
                                        }
                                    }
                                }
                                """,
                        """
                                import java.util.List;

                                class Test {
                                    void test(List<List<String>> matrix) {
                                        int count = 0;
                                        for (List<String> _ : matrix) {
                                            for (String _ : matrix.get(0)) {
                                                count++;
                                            }
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceBiConsumerBothParametersUnused() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.function.BiConsumer;

                                class Test {
                                    void test() {
                                        BiConsumer<String, String> consumer = (first, second) -> System.out.println();
                                    }
                                }
                                """,
                        """
                                import java.util.function.BiConsumer;

                                class Test {
                                    void test() {
                                        BiConsumer<String, String> consumer = (_, _) -> System.out.println();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void replaceUnusedInNestedLambda() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.stream.Stream;

                                class Test {
                                    void test() {
                                        Stream.of("a").forEach(outer -> {
                                            Stream.of("b").forEach(inner -> System.out.println());
                                        });
                                    }
                                }
                                """,
                        """
                                import java.util.stream.Stream;

                                class Test {
                                    void test() {
                                        Stream.of("a").forEach(_ -> {
                                            Stream.of("b").forEach(_ -> System.out.println());
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doNotReplaceWhenOuterVariableUsedInInnerLambda() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.stream.Stream;

                                class Test {
                                    void test() {
                                        Stream.of("a").forEach(outer -> {
                                            Stream.of("b").forEach(inner -> System.out.println(outer));
                                        });
                                    }
                                }
                                """,
                        """
                                import java.util.stream.Stream;

                                class Test {
                                    void test() {
                                        Stream.of("a").forEach(outer -> {
                                            Stream.of("b").forEach(_ -> System.out.println(outer));
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "++number; // Weird, but allowed",
            "number++;",
    })
    void doNotReplaceModifyingOperator(String body) {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.List;
                                import java.util.stream.Stream;

                                class Test {
                                    int forloop(List<Integer> numbers) {
                                        for (int number : numbers) {
                                            %s
                                        }
                                    }
                                }
                                """.formatted(body)
                )
        );
    }

    @Test
    void doNotReplaceWhenLambdaParamIsAssignmentTarget() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.function.BinaryOperator;

                                class Test {
                                    void test() {
                                        BinaryOperator<String> op = (a, b) -> a = "value";
                                    }
                                }
                                """,
                        """
                                import java.util.function.BinaryOperator;

                                class Test {
                                    void test() {
                                        BinaryOperator<String> op = (a, _) -> a = "value";
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doNotReplaceWhenSecondLambdaParamIsAssignmentTarget() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.function.BinaryOperator;

                                class Test {
                                    void test() {
                                        BinaryOperator<String> op = (a, b) -> b = "value";
                                    }
                                }
                                """,
                        """
                                import java.util.function.BinaryOperator;

                                class Test {
                                    void test() {
                                        BinaryOperator<String> op = (_, b) -> b = "value";
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void doNotReplaceUsedForEachVariable() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.util.List;

                                    class Test {
                                        void processOrders(List<String> orders) {
                                            for (String order : orders) {
                                                System.out.println(order);
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotReplaceUsedCatchVariable() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        void parseNumber(String s) {
                                            try {
                                                Integer.parseInt(s);
                                            } catch (NumberFormatException ex) {
                                                System.out.println("Error: " + ex.getMessage());
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotReplaceUsedLambdaParameter() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.util.stream.Stream;
                                    import java.util.stream.Collectors;

                                    class Test {
                                        void example() {
                                            Stream.of("a", "b", "c")
                                                .collect(Collectors.toMap(String::toUpperCase, item -> item.length()));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noChangeOnJava21() {
            rewriteRun(
                    spec -> spec.allSources(s -> s.markers(javaVersion(21))),
                    //language=java
                    java(
                            """
                                    import java.util.List;

                                    class Test {
                                        int countOrders(List<String> orders) {
                                            int total = 0;
                                            for (String order : orders) {
                                                total++;
                                            }
                                            return total;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotReplaceUsedInMethodReference() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.util.stream.Stream;

                                    class Test {
                                        void test() {
                                            Stream.of("a").forEach(item -> System.out.println(item.toString()));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotReplaceUnrelatedVariables() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.util.List;

                                    class Test {
                                        int countOrders(List<String> orders) {
                                            for (String order : orders) {
                                                String o = order;
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotReplaceWhenSingleLambdaParamIsAssignmentTarget() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.util.function.UnaryOperator;

                                    class Test {
                                        void test() {
                                            UnaryOperator<String> op = a -> a = "value";
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
