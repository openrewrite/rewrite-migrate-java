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

@SuppressWarnings("UnusedAssignment")
class UseEnumSetOfTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new UseEnumSetOf(null))
                .allSources(s -> s.markers(javaVersion(9)));
    }

    @DocumentExample
    @Test
    void changeDeclaration() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Set;

                                class Test {
                                    public enum Color {
                                        RED, GREEN, BLUE
                                    }
                                    public void method() {
                                        Set<Color> warm = Set.of(Color.RED, Color.GREEN);
                                    }
                                }
                                """,
                        """
                                import java.util.EnumSet;
                                import java.util.Set;

                                class Test {
                                    public enum Color {
                                        RED, GREEN, BLUE
                                    }
                                    public void method() {
                                        Set<Color> warm = EnumSet.of(Color.RED, Color.GREEN);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void changeAssignment() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Set;

                                class Test {
                                    public enum Color {
                                        RED, GREEN, BLUE
                                    }
                                    public void method() {
                                        Set<Color> warm;
                                        warm = Set.of(Color.RED);
                                    }
                                }
                                """,
                        """
                                import java.util.EnumSet;
                                import java.util.Set;

                                class Test {
                                    public enum Color {
                                        RED, GREEN, BLUE
                                    }
                                    public void method() {
                                        Set<Color> warm;
                                        warm = EnumSet.of(Color.RED);
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/490")
    @Test
    void dontHaveArgs() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Set;
                                import java.util.concurrent.TimeUnit;
                                class Test {

                                    public void method() {
                                        Set<TimeUnit> warm = Set.of();
                                    }
                                }
                                """,
                        """
                                import java.util.EnumSet;
                                import java.util.Set;
                                import java.util.concurrent.TimeUnit;

                                class Test {

                                    public void method() {
                                        Set<TimeUnit> warm = EnumSet.noneOf(TimeUnit.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void noArgsOfNestedEnumImportsItsOwner() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Locale.Category;
                                import java.util.Set;

                                class Test {
                                    public void method() {
                                        Set<Category> categories = Set.of();
                                    }
                                }
                                """,
                        """
                                import java.util.EnumSet;
                                import java.util.Locale;
                                import java.util.Locale.Category;
                                import java.util.Set;

                                class Test {
                                    public void method() {
                                        Set<Category> categories = EnumSet.noneOf(Locale.Category.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void noArgsOfNestedEnumInUnnamedPackage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Set;

                                class Test {
                                    enum Color { RED, GREEN }

                                    public void method() {
                                        Set<Color> warm = Set.of();
                                    }
                                }
                                """,
                        """
                                import java.util.EnumSet;
                                import java.util.Set;

                                class Test {
                                    enum Color { RED, GREEN }

                                    public void method() {
                                        Set<Color> warm = EnumSet.noneOf(Test.Color.class);
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/516")
        @Test
        void dontChangeVarargs() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.Set;

                                    class Test {
                                        public enum Color {
                                            RED, GREEN, BLUE
                                        }
                                        public void method(final Color... colors) {
                                            Set<Color> s = Set.of(colors);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/516")
        @Test
        void dontChangeArray() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.Set;

                                    class Test {
                                        public enum Color {
                                            RED, GREEN, BLUE
                                        }
                                        public void method() {
                                            Color[] colors = {};
                                            Set<Color> s = Set.of(colors);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/1157")
        @Test
        void dontConvertEmptySetOfInStaticField() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.helloworld;

                                    import java.util.Set;

                                    public enum ConfigType {
                                      ENUM,
                                      BOOLEAN,
                                      INTEGER;

                                      public static final Set<ConfigProperty> SUBSCRIBE_TO_ALL = Set.<ConfigProperty>of();
                                    }
                                    """,
                            spec -> spec.markers(javaVersion(25))),
                    java(
                            """
                                    package com.helloworld;

                                    import static com.helloworld.ConfigType.BOOLEAN;
                                    import static com.helloworld.ConfigType.ENUM;
                                    import static com.helloworld.ConfigType.INTEGER;

                                    public enum ConfigProperty {
                                      TRIAL_TYPE(ENUM),
                                      IS_TRIAL_ENABLED(BOOLEAN),
                                      MIN_ACCOUNT_AGE_MINUTES(INTEGER);

                                      ConfigProperty(final ConfigType type) {}
                                    }
                                    """,
                            spec -> spec.markers(javaVersion(25))));
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/958")
        @Test
        void retainEmptySetOf() {
            //language=java
            rewriteRun(
                    spec -> spec.recipe(new UseEnumSetOf(false)),
                    java(
                            """
                                    import java.util.Set;

                                    class Test {
                                        public enum Color {
                                            RED, GREEN, BLUE
                                        }
                                        public void method() {
                                            Set<Color> warm = Set.of();
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
