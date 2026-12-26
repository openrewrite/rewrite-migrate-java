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
import org.openrewrite.DocumentExample;
import org.openrewrite.staticanalysis.InstanceOfPatternMatch;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class IfElseIfConstructToSwitchTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new IfElseIfConstructToSwitch())
                .allSources(s -> s.markers(javaVersion(21)));
    }

    @DocumentExample
    @Test
    void defaultSwitchBlockWithNullCheckAndFinalElseStatement() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj == null) {
                                            formatted = "null";
                                        } else if (obj instanceof Integer i)
                                            formatted = String.format("int %d", i);
                                        else if (obj instanceof Long l) {
                                            formatted = String.format("long %d", l);
                                        } else if (obj instanceof Double d) {
                                            formatted = String.format("double %f", d);
                                        } else if (obj instanceof String s) {
                                            String str = "String";
                                            formatted = String.format("%s %s", str, s);
                                        } else {
                                            formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        switch (obj) {
                                            case null -> formatted = "null";
                                            case Integer i -> formatted = String.format("int %d", i);
                                            case Long l -> formatted = String.format("long %d", l);
                                            case Double d -> formatted = String.format("double %f", d);
                                            case String s -> {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            default -> formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preserveSingleStatementBranchComment() {
        rewriteRun(
                java(
                        """
                                class Test {
                                    void use(Object value) {}
                                    void test(Object value) {
                                        if (value instanceof String s) {
                                            use(s);
                                        } else if (value instanceof Integer i) { // integers need special handling
                                            use(i);
                                        } else {
                                            use(value);
                                        }
                                    }
                                }
                                """,
                        """
                                class Test {
                                    void use(Object value) {}
                                    void test(Object value) {
                                        switch (value) {
                                            case String s -> use(s);
                                            case Integer i -> { // integers need special handling
                                                use(i);
                                            }
                                            case null, default -> use(value);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void defaultSwitchBlockWithSeparateNullCheckAndFinalElseStatement() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj == null) {
                                            formatted = "null";
                                        }
                                        if (obj instanceof Integer i)
                                            formatted = String.format("int %d", i);
                                        else if (obj instanceof Long l) {
                                            formatted = String.format("long %d", l);
                                        } else if (obj instanceof Double d) {
                                            formatted = String.format("double %f", d);
                                        } else if (obj instanceof String s) {
                                            String str = "String";
                                            formatted = String.format("%s %s", str, s);
                                        } else {
                                            formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj == null) {
                                            formatted = "null";
                                        }
                                        switch (obj) {
                                            case Integer i -> formatted = String.format("int %d", i);
                                            case Long l -> formatted = String.format("long %d", l);
                                            case Double d -> formatted = String.format("double %f", d);
                                            case String s -> {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            case null, default -> formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void defaultSwitchBlockWithNullCheck() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj == null) {
                                            formatted = "null";
                                        } else if (obj instanceof Integer i)
                                            formatted = String.format("int %d", i);
                                        else if (obj instanceof Long l) {
                                            formatted = String.format("long %d", l);
                                        } else if (obj instanceof Double d) {
                                            formatted = String.format("double %f", d);
                                        } else if (obj instanceof String s) {
                                            String str = "String";
                                            formatted = String.format("%s %s", str, s);
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        switch (obj) {
                                            case null -> formatted = "null";
                                            case Integer i -> formatted = String.format("int %d", i);
                                            case Long l -> formatted = String.format("long %d", l);
                                            case Double d -> formatted = String.format("double %f", d);
                                            case String s -> {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            default -> {}
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void worksWithFieldAccesses() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    static String fieldAccess(Tester test) {
                                        String formatted = "initialValue";
                                        if (test.obj == null) {
                                            formatted = "null";
                                        } else if (test.obj instanceof Integer i)
                                            formatted = String.format("int %d", i);
                                        else if (test.obj instanceof Long l) {
                                            formatted = String.format("long %d", l);
                                        } else if (test.obj instanceof Double d) {
                                            formatted = String.format("double %f", d);
                                        } else if (test.obj instanceof String s) {
                                            String str = "String";
                                            formatted = String.format("%s %s", str, s);
                                        }
                                        return formatted;
                                    }

                                    private static class Tester {
                                        private Object obj;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String fieldAccess(Tester test) {
                                        String formatted = "initialValue";
                                        switch (test.obj) {
                                            case null -> formatted = "null";
                                            case Integer i -> formatted = String.format("int %d", i);
                                            case Long l -> formatted = String.format("long %d", l);
                                            case Double d -> formatted = String.format("double %f", d);
                                            case String s -> {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            default -> {}
                                        }
                                        return formatted;
                                    }

                                    private static class Tester {
                                        private Object obj;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void parameterizedArrayPatternsPreserveBodies() {
        rewriteRun(
                java(
                        """
                                class Test {
                                    void accept(Object value) {
                                        if (value instanceof Class<?>[] classes) {
                                            consume(classes);
                                        } else if (value instanceof Enum<?>[] enums) {
                                            consume(enums);
                                        } else if (value instanceof String text) {
                                            consume(text);
                                        }
                                    }
                                    void consume(Object value) {}
                                }
                                """
                )
        );
    }

    @Test
    void nestedAndQualifiedParameterizedArrayPatterns() {
        rewriteRun(
                java(
                        """
                                class Test {
                                    void accept(Object value) {
                                        if (value instanceof Class<?>[][] classes) {
                                            // Keep both statements and the comment.
                                            consume(classes);
                                            consume(classes.length);
                                        } else if (value instanceof java.util.Map.Entry<?, ?>[] entries) {
                                            consume(entries);
                                        } else if (value instanceof int[] integers) {
                                            consume(integers);
                                        }
                                    }
                                    void consume(Object value) {}
                                }
                                """
                )
        );
    }

    @Test
    void worksWithGenericsAndArrays() {
        rewriteRun(
                //language=java
                java(
                        """
                                public class AnotherClass {
                                    public static class SubClass<T> {}
                                }
                                """
                ),
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj == null) {
                                            formatted = "null";
                                        } else if (obj instanceof String str)
                                            formatted = String.format("string %s", str);
                                        else if (obj instanceof String[] strings) {
                                            formatted = String.format("strings %s", (Object) strings);
                                        } else if (obj instanceof Class<?> clazz) {
                                            formatted = String.format("class %s", clazz.getSimpleName());
                                        } else if (obj instanceof AnotherClass.SubClass<?> subClazz) {
                                            formatted = String.format("sub-class %s", subClazz);
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        switch (obj) {
                                            case null -> formatted = "null";
                                            case String str -> formatted = String.format("string %s", str);
                                            case String[] strings -> formatted = String.format("strings %s", (Object) strings);
                                            case Class<?> clazz -> formatted = String.format("class %s", clazz.getSimpleName());
                                            case AnotherClass.SubClass<?> subClazz -> formatted = String.format("sub-class %s", subClazz);
                                            default -> {}
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void defaultSwitchBlockFinalElseStatement() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj instanceof Integer i)
                                            formatted = String.format("int %d", i);
                                        else if (obj instanceof Long l) {
                                            formatted = String.format("long %d", l);
                                        } else if (obj instanceof Double d) {
                                            formatted = String.format("double %f", d);
                                        } else if (obj instanceof String s) {
                                            String str = "String";
                                            formatted = String.format("%s %s", str, s);
                                        } else {
                                            formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        switch (obj) {
                                            case Integer i -> formatted = String.format("int %d", i);
                                            case Long l -> formatted = String.format("long %d", l);
                                            case Double d -> formatted = String.format("double %f", d);
                                            case String s -> {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            case null, default -> formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void nullCheckWithNonJdkTypes() {
        rewriteRun(
                java(
                        """
                                public class Dog {}
                                """
                ),
                java(
                        """
                                public class Cat {}
                                """
                ),
                //language=java
                java(
                        """
                                class Test {
                                    static String describe(Object obj) {
                                        String result;
                                        if (obj == null) {
                                            result = "nothing";
                                        } else if (obj instanceof Dog d) {
                                            result = "dog";
                                        } else if (obj instanceof Cat c) {
                                            result = "cat";
                                        } else {
                                            result = "unknown";
                                        }
                                        return result;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String describe(Object obj) {
                                        String result;
                                        switch (obj) {
                                            case null -> result = "nothing";
                                            case Dog d -> result = "dog";
                                            case Cat c -> result = "cat";
                                            default -> result = "unknown";
                                        }
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void threeNonJdkTypes() {
        rewriteRun(
                java(
                        """
                                public class Dog {}
                                """
                ),
                java(
                        """
                                public class Cat {}
                                """
                ),
                java(
                        """
                                public class Bird {}
                                """
                ),
                //language=java
                java(
                        """
                                class Test {
                                    static String describe(Object obj) {
                                        String result;
                                        if (obj instanceof Dog d) {
                                            result = "dog";
                                        } else if (obj instanceof Cat c) {
                                            result = "cat";
                                        } else if (obj instanceof Bird b) {
                                            result = "bird";
                                        } else {
                                            result = "unknown";
                                        }
                                        return result;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String describe(Object obj) {
                                        String result;
                                        switch (obj) {
                                            case Dog d -> result = "dog";
                                            case Cat c -> result = "cat";
                                            case Bird b -> result = "bird";
                                            case null, default -> result = "unknown";
                                        }
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void switchBlockForNestedClasses() {
        rewriteRun(
                java(
                        """
                                public class Tester {
                                    public static class A {}

                                    public static class B {}
                                }
                                """
                ),
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted;
                                        if (obj == null) {
                                            formatted = "null";
                                        } else if (obj instanceof Tester.A a)
                                            formatted = "nested1";
                                        else if (obj instanceof Tester.B b) {
                                            formatted = "nested2";
                                        } else {
                                            formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted;
                                        switch (obj) {
                                            case null -> formatted = "null";
                                            case Tester.A a -> formatted = "nested1";
                                            case Tester.B b -> formatted = "nested2";
                                            default -> formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void singleExpressionsUnwrapped() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj == null) {
                                            formatted = "null";
                                        } else if (obj instanceof Integer i)
                                            formatted = String.format("int %d", i);
                                        else if (obj instanceof Long l) {
                                            formatted = String.format("long %d", l);
                                        } else {
                                            formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        switch (obj) {
                                            case null -> formatted = "null";
                                            case Integer i -> formatted = String.format("int %d", i);
                                            case Long l -> formatted = String.format("long %d", l);
                                            default -> formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void singleStatementsNotUnwrapped() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        if (obj == null) {
                                            formatted = "null";
                                        } else if (obj instanceof Long l) {
                                            if (formatted.equals("initialValue")) {
                                                formatted = String.format("long %d", l);
                                            }
                                        } else {
                                            formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """,
                        """
                                class Test {
                                    static String formatter(Object obj) {
                                        String formatted = "initialValue";
                                        switch (obj) {
                                            case null -> formatted = "null";
                                            case Long l -> {
                                                if (formatted.equals("initialValue")) {
                                                    formatted = String.format("long %d", l);
                                                }
                                            }
                                            default -> formatted = "unknown";
                                        }
                                        return formatted;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void continueAndNestedBreakKeepTheirTarget() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.List;

                                class Test {
                                    void b() {}
                                    void test(List<Object> xs) {
                                        for (Object o : xs) {
                                            if (o instanceof String s) {
                                                continue;
                                            } else if (o instanceof Integer i) {
                                                while (true) {
                                                    break;
                                                }
                                            } else {
                                                b();
                                            }
                                        }
                                    }
                                }
                                """,
                        """
                                import java.util.List;

                                class Test {
                                    void b() {}
                                    void test(List<Object> xs) {
                                        for (Object o : xs) {
                                            switch (o) {
                                                case String s -> {
                                                    continue;
                                                }
                                                case Integer i -> {
                                                    while (true) {
                                                        break;
                                                    }
                                                }
                                                case null, default -> b();
                                            }
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void subtypePatternBeforeSupertype() {
        rewriteRun(
                //language=java
                java(
                        """
                                class Test {
                                    void a(String s) {}
                                    void b(CharSequence cs) {}
                                    void c() {}
                                    void test(Object o) {
                                        if (o instanceof String s) {
                                            a(s);
                                        } else if (o instanceof CharSequence cs) {
                                            b(cs);
                                        } else {
                                            c();
                                        }
                                    }
                                }
                                """,
                        """
                                class Test {
                                    void a(String s) {}
                                    void b(CharSequence cs) {}
                                    void c() {}
                                    void test(Object o) {
                                        switch (o) {
                                            case String s -> a(s);
                                            case CharSequence cs -> b(cs);
                                            case null, default -> c();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class Throws {
        @Test
        void throwsSingleLine() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null)
                                                throw new IllegalArgumentException("You did not enter the test yet");
                                            else if (obj instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else {
                                                formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """,
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            switch (obj) {
                                                case null -> throw new IllegalArgumentException("You did not enter the test yet");
                                                case Long l -> formatted = String.format("long %d", l);
                                                default -> formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void throwsFromBlock() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                throw new IllegalArgumentException("You did not enter the test yet");
                                            } else if (obj instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else {
                                                formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """,
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            switch (obj) {
                                                case null -> throw new IllegalArgumentException("You did not enter the test yet");
                                                case Long l -> formatted = String.format("long %d", l);
                                                default -> formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void throwsFromMultiStatementBlock() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                formatted = "You did not enter the test yet";
                                                throw new IllegalArgumentException(formatted);
                                            } else if (obj instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else {
                                                formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """,
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            switch (obj) {
                                                case null -> {
                                                    formatted = "You did not enter the test yet";
                                                    throw new IllegalArgumentException(formatted);
                                                }
                                                case Long l -> formatted = String.format("long %d", l);
                                                default -> formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Nested
    class NoChange {

        @Test
        void noSwitchBlockWhenNoLabelSpecified() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                formatted = "null";
                                            } else if (obj instanceof Integer)
                                                formatted = String.format("int %d", (Integer) obj);
                                            else if (obj instanceof Long) {
                                                formatted = String.format("long %d", (Long) obj);
                                            } else if (obj instanceof Double) {
                                                formatted = String.format("double %f", (Double) obj);
                                            } else if (obj instanceof String) {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, (String) obj);
                                            } else {
                                                formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWhenOnly2Branches() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String nullCheckAndIf(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                formatted = "null";
                                            } else if (obj instanceof Integer)
                                                formatted = String.format("int %d", (Integer) obj);
                                            return formatted;
                                        }

                                        static String ifElse(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj instanceof Integer) {
                                                formatted = String.format("int %d", (Integer) obj);
                                            } else {
                                                formatted = "unknown";
                                            }
                                            return formatted;
                                        }

                                        static String ifElseIf(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj instanceof Integer)
                                                formatted = String.format("int %d", (Integer) obj);
                                            else if (obj instanceof Long) {
                                                formatted = String.format("long %d", (Long) obj);
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWithDifferentVariablesBeingChecked() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            Object anotherObj = obj;
                                            if (obj == null) {
                                                formatted = "null";
                                            } else if (obj instanceof Integer i)
                                                formatted = String.format("int %d", i);
                                            else if (obj instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else if (obj instanceof Double d) {
                                                formatted = String.format("double %f", d);
                                            } else if (anotherObj instanceof String s) {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            } else {
                                                formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockForMethodInvocations() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String methodInvocation(Tester test) {
                                            String formatted = "initialValue";
                                            if (test.getObj() == null) {
                                                formatted = "null";
                                            } else if (test.getObj() instanceof Integer i)
                                                formatted = String.format("int %d", i);
                                            else if (test.getObj() instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else if (test.getObj() instanceof Double d) {
                                                formatted = String.format("double %f", d);
                                            } else if (test.getObj() instanceof String s) {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            return formatted;
                                        }
                                    }

                                    private static class Tester {
                                        private Object obj;

                                        //Calling the getter might change the value which triggers another flow to occur with if-else-if statements due to multiple invocations of the method vs a single invocation. (eg. Iterators, result sets...)
                                        public Object getObj() {
                                            Object toReturn = obj;
                                            if (obj == null) {
                                                obj = "it was null";
                                            }
                                            return toReturn;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWhenNullBlockReturns() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                return "null";
                                            } else if (obj instanceof Integer i)
                                                formatted = String.format("int %d", i);
                                            else if (obj instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else if (obj instanceof Double d) {
                                                formatted = String.format("double %f", d);
                                            } else if (obj instanceof String s) {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWhenInstanceOfBlockReturns() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                formatted = "null";
                                            } else if (obj instanceof Integer i)
                                                return String.format("int %d", i);
                                            else if (obj instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else if (obj instanceof Double d) {
                                                formatted = String.format("double %f", d);
                                            } else if (obj instanceof String s) {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWithTrailingNonEqualsBinaryCheck() {
            // https://github.com/openrewrite/rewrite-migrate-java/issues/1108
            // The trailing `else if (o != null)` is not a recognised null check and must not be silently dropped.
            rewriteRun(
                    //language=java
                    java(
                            """
                                    public class A {
                                        void test(Object o) {
                                            if (o instanceof String s) {
                                                System.out.println(s);
                                            } else if (o instanceof Integer i) {
                                                System.out.println(i);
                                            } else if (o instanceof Boolean b) {
                                                System.out.println(b);
                                            } else if (o != null) {
                                                System.out.println(o);
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWhenElseBlockReturns() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                formatted = "null";
                                            } else if (obj instanceof Integer i)
                                                formatted = String.format("int %d", i);
                                            else if (obj instanceof Long l) {
                                                formatted = String.format("long %d", l);
                                            } else if (obj instanceof Double d) {
                                                formatted = String.format("double %f", d);
                                            } else if (obj instanceof String s) {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, s);
                                            } else {
                                                return "Unknown test result";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWhenNullCheckIsOnAnotherVariable() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        void a() {}
                                        void b(Integer i) {}
                                        void c(Long l) {}
                                        void d() {}
                                        void test(Object o, Object other) {
                                            if (other == null) {
                                                a();
                                            } else if (o instanceof Integer i) {
                                                b(i);
                                            } else if (o instanceof Long l) {
                                                c(l);
                                            } else {
                                                d();
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWithSecondNullCheck() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        void a() {}
                                        void b(Integer i) {}
                                        void c() {}
                                        void d(Long l) {}
                                        void test(Object o) {
                                            if (o == null) {
                                                a();
                                            } else if (o instanceof Integer i) {
                                                b(i);
                                            } else if (o == null) {
                                                c();
                                            } else if (o instanceof Long l) {
                                                d(l);
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWhenBranchBreaksOutOfEnclosingLoop() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.util.List;

                                    class Test {
                                        void a(Integer i) {}
                                        void b() {}
                                        void test(List<Object> xs) {
                                            for (Object o : xs) {
                                                if (o instanceof String s) {
                                                    break;
                                                } else if (o instanceof Integer i) {
                                                    a(i);
                                                } else {
                                                    b();
                                                }
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void noSwitchBlockWhenSupertypePatternPrecedesSubtype() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class Test {
                                        void a(CharSequence cs) {}
                                        void b(String s) {}
                                        void c() {}
                                        void test(Object o) {
                                            if (o instanceof CharSequence cs) {
                                                a(cs);
                                            } else if (o instanceof String s) {
                                                b(s);
                                            } else {
                                                c();
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Test
    void voidMethodInvocationsWithChainedInstanceOfPatternMatch() {
        rewriteRun(
                spec -> spec.recipes(new InstanceOfPatternMatch(), new IfElseIfConstructToSwitch()),
                //language=java
                java(
                        """
                                package com.example;
                                public class Container {
                                    public void add(Object o) {}
                                }
                                """
                ),
                //language=java
                java(
                        """
                                package com.example;
                                public class Reference {}
                                """
                ),
                //language=java
                java(
                        """
                                package com.example;
                                public class Element {}
                                """
                ),
                //language=java
                java(
                        """
                                package com.example;
                                public class Qualifier {}
                                """
                ),
                //language=java
                java(
                        """
                                package com.example;
                                class Test {
                                    private void addTo(Container container, Object obj) {
                                        if (obj instanceof Reference) {
                                            container.add((Reference) obj);
                                        } else if (obj instanceof Element) {
                                            container.add((Element) obj);
                                        } else {
                                            container.add((Qualifier) obj);
                                        }
                                    }
                                }
                                """,
                        """
                                package com.example;
                                class Test {
                                    private void addTo(Container container, Object obj) {
                                        switch (obj) {
                                            case Reference reference -> container.add(reference);
                                            case Element element -> container.add(element);
                                            case null, default -> container.add((Qualifier) obj);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void noChangeWhenInstanceofTypeMissing() {
        // Missing type info on the instanceof's type can cause JavaTemplate to mis-parse
        // the generated switch, leaking parameter stubs. Stay conservative when types are unknown.
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                //language=java
                java(
                        """
                                package com.example;
                                import com.example.missing.Container;
                                import com.example.missing.Reference;
                                import com.example.missing.Element;
                                import com.example.missing.Qualifier;
                                class Test {
                                    private void addTo(Container container, Object obj) {
                                        if (obj instanceof Reference reference) {
                                            container.add(reference);
                                        } else if (obj instanceof Element element) {
                                            container.add(element);
                                        } else {
                                            container.add((Qualifier) obj);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void noChangeWhenInstanceofTypeUnresolvable() {
        // https://github.com/openrewrite/rewrite/issues/7458
        // Previously converted to switch even with unresolvable types; now conservative to
        // avoid mis-parsed templates leaking JavaTemplate parameter stubs.
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                //language=java
                java(
                        """
                                package com.example;
                                import com.example.missing.Http2Frame;
                                import com.example.missing.Http2ResetFrame;
                                import com.example.missing.Http2GoAwayFrame;
                                class Test {
                                    protected void incrementCounter(Http2Frame frame) {
                                        long errorCode;
                                        if (frame instanceof Http2ResetFrame resetFrame) {
                                            errorCode = resetFrame.errorCode();
                                        } else if (frame instanceof Http2GoAwayFrame goAwayFrame) {
                                            errorCode = goAwayFrame.errorCode();
                                        } else {
                                            errorCode = -1;
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class AddLabels {
        @Test
        void switchBlockWhenPreviousRecipeAddedLabels() {
            rewriteRun(
                    spec -> spec.recipes(new InstanceOfPatternMatch(), new IfElseIfConstructToSwitch()),
                    //language=java
                    java(
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            if (obj == null) {
                                                formatted = "null";
                                            } else if (obj instanceof Integer)
                                                formatted = String.format("int %d", (Integer) obj);
                                            else if (obj instanceof Long) {
                                                formatted = String.format("long %d", (Long) obj);
                                            } else if (obj instanceof Double) {
                                                formatted = String.format("double %f", (Double) obj);
                                            } else if (obj instanceof String) {
                                                String str = "String";
                                                formatted = String.format("%s %s", str, (String) obj);
                                            } else {
                                                formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """,
                            """
                                    class Test {
                                        static String formatter(Object obj) {
                                            String formatted = "initialValue";
                                            switch (obj) {
                                                case null -> formatted = "null";
                                                case Integer integer -> formatted = String.format("int %d", integer);
                                                case Long long1 -> formatted = String.format("long %d", long1);
                                                case Double double1 -> formatted = String.format("double %f", double1);
                                                case String string -> {
                                                    String str = "String";
                                                    formatted = String.format("%s %s", str, string);
                                                }
                                                default -> formatted = "unknown";
                                            }
                                            return formatted;
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
