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
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class RefineSwitchCasesTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new RefineSwitchCases())
          .allSources(s -> s.markers(javaVersion(21)));
    }

    @DocumentExample
    @Test
    void refineCases() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Integer i -> {
                              if (i >= 5 && i <= 10)
                                  System.out.println("You got it");
                              else if (i >= 0 && i < 5)
                                  System.out.println("Shame");
                              else
                                  System.out.println("Sorry?");
                          }
                          case String s -> {
                              if (s.equalsIgnoreCase("YES"))
                                  System.out.println("You got it");
                              else if ("NO".equalsIgnoreCase(s))
                                  System.out.println("Shame");
                              else
                                  System.out.println("Sorry?");
                          }
                          default -> {
                              // Comment retained
                          }
                      }
                  }
              }
              """,
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Integer i when i >= 5 && i <= 10 ->
                              System.out.println("You got it");
                          case Integer i when i >= 0 && i < 5 ->
                              System.out.println("Shame");
                          case Integer i ->
                              System.out.println("Sorry?");
                          case String s when s.equalsIgnoreCase("YES") ->
                              System.out.println("You got it");
                          case String s when "NO".equalsIgnoreCase(s) ->
                              System.out.println("Shame");
                          case String s ->
                              System.out.println("Sorry?");
                          default -> {
                              // Comment retained
                          }
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void preferExpressionUsage() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Integer i -> {
                              if (i >= 5 && i <= 10)
                                  System.out.println("You got it");
                              else if (i >= 0 && i < 5) {
                                  System.out.println("Shame");
                              } else
                                  System.out.println("Sorry?");
                          }
                          case String s -> {
                              System.out.println("You got it");
                          }
                      }
                  }
              }
              """,
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Integer i when i >= 5 && i <= 10 ->
                              System.out.println("You got it");
                          case Integer i when i >= 0 && i < 5 ->
                              System.out.println("Shame");
                          case Integer i ->
                              System.out.println("Sorry?");
                          case String s -> {
                              System.out.println("You got it");
                          }
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void emptyBlockToAvoidDefault() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case Integer i -> {
                              if (i >= 5 && i <= 10)
                                  System.out.println("You got it");
                              else if (i >= 0 && i < 5) {
                                  System.out.println("Shame");
                              }
                          }
                          default -> System.out.println("Sorry?");
                      }
                  }
              }
              """,
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case Integer i when i >= 5 && i <= 10 ->
                              System.out.println("You got it");
                          case Integer i when i >= 0 && i < 5 ->
                              System.out.println("Shame");
                          case Integer i -> {}
                          default -> System.out.println("Sorry?");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void fieldReference() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Integer i -> {
                              if (i >= 5 && i <= 10)
                                  System.out.println("You got it");
                              else if (i >= 0 && i < Integer.MAX_VALUE)
                                  System.out.println("Shame");
                              else
                                  System.out.println("Sorry?");
                          }
                      }
                  }
              }
              """,
            """
              class Test {
                  static void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Integer i when i >= 5 && i <= 10 ->
                              System.out.println("You got it");
                          case Integer i when i >= 0 && i < Integer.MAX_VALUE ->
                              System.out.println("Shame");
                          case Integer i ->
                              System.out.println("Sorry?");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void keepBlockWhenInnerStatementIsIf() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  void handle(Object value) {
                      switch (value) {
                          case String s -> {
                              if (s.isEmpty()) {
                                  if (s.hashCode() > 0) {
                                      use(s);
                                  }
                              }
                          }
                          default -> {
                          }
                      }
                  }

                  void use(Object value) {}
              }
              """,
            """
              class Test {
                  void handle(Object value) {
                      switch (value) {
                          case String s when s.isEmpty() -> {
                              if (s.hashCode() > 0) {
                                  use(s);
                              }
                          }
                          case String s -> {}
                          default -> {}
                      }
                  }

                  void use(Object value) {}
              }
              """
          )
        );
    }

    @Test
    void wrapStatementsThatAreNoCaseBody() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  static String score(Object obj) {
                      switch (obj) {
                          case String s -> {
                              if (s.isEmpty())
                                  return "empty";
                          }
                          case Integer i -> {
                              if (i > 5) {
                                  return "big";
                              } else
                                  return "small";
                          }
                          default -> {
                          }
                      }
                      return "other";
                  }
              }
              """,
            """
              class Test {
                  static String score(Object obj) {
                      switch (obj) {
                          case String s when s.isEmpty() -> {
                              return "empty";
                          }
                          case String s -> {}
                          case Integer i when i > 5 -> {
                              return "big";
                          }
                          case Integer i -> {
                              return "small";
                          }
                          default -> {}
                      }
                      return "other";
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange{
        @ParameterizedTest
        @ValueSource(strings = {
          "if (i > 5) { i = 5; System.out.println(i); }",
          "if (i++ > 5) { System.out.println(i); }",
          "if (i > 5) { System.out.println(i); } else { i += 5; System.out.println(i); }"
        })
        void guardVariableIsAssigned(String statement) {
            rewriteRun(
              //language=java
              java(
                """
                  class Test {
                      void score(Object obj) {
                          switch (obj) {
                              case Integer i -> { %s }
                              default -> System.out.println("default");
                          }
                      }
                  }
                  """.formatted(statement)
              )
            );
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void constantCondition(boolean condition) {
            rewriteRun(
              //language=java
              java(
                """
                  class Test {
                      void score(Object obj) {
                          switch (obj) {
                              case Integer i -> { if (%s) { System.out.println(i); } }
                              default -> System.out.println("default");
                          }
                      }
                  }
                  """.formatted(condition)
              )
            );
        }

        @Test
        void noChangeWhenAlreadyGuarded() {
            rewriteRun(
              //language=java
              java(
                """
                  class Test {
                      static void score(Object obj) {
                          switch (obj) {
                              case Integer i when i == 7 -> {
                                  if (i >= 5 && i <= 10)
                                      System.out.println("You got it");
                                  else if (i >= 0 && i < 5)
                                      System.out.println("Shame");
                                  else
                                      System.out.println("Sorry?");
                              }
                          }
                      }
                  }
                  """
              )
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {"level > 1", "s.length() > level", "DEBUG"})
        void elseIfThatCannotBeAGuard(String condition) {
            rewriteRun(
              //language=java
              java(
                """
                  class Test {
                      static final boolean DEBUG = false;

                      static String score(Object obj, int level) {
                          level++;
                          switch (obj) {
                              case String s -> {
                                  if (s.isEmpty()) {
                                      return "empty";
                                  } else if (%s) {
                                      return "high";
                                  } else {
                                      return "low";
                                  }
                              }
                              default -> {
                              }
                          }
                          return "other";
                      }
                  }
                  """.formatted(condition)
              )
            );
        }

        @Test
        void enumConstantLabelWithGuardlessCondition() {
            rewriteRun(
              //language=java
              java(
                """
                  class Reproducer {
                      enum EnumOptions {
                          OPTION_ONE,
                          OPTION_TWO
                      }

                      boolean checkMethod() {
                          return true;
                      }

                      void handleOptionOne() {
                      }

                      void buildMenu(EnumOptions item) {
                          switch (item) {
                              case OPTION_ONE -> {
                                  if (checkMethod()) {
                                      handleOptionOne();
                                  }
                              }
                              case OPTION_TWO -> {
                              }
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void notFormattedWhenNotChanged() {
            rewriteRun(
              //language=java
              java(
                """
                  class Test {
                      void score(Object obj) {
                          switch (obj) {
                              default -> {
                              }
                          }
                      }
                  }
                  """
              )
            );
        }
    }
}
