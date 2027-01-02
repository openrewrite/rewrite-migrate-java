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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class SwitchCaseEnumGuardToLabelTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new SwitchCaseEnumGuardToLabel())
          .allSources(s -> s.markers(javaVersion(21)));
    }

    @DocumentExample
    @Test
    void enumValuesPatternMatching() {
        rewriteRun(
          java(
            """
              package suits;
              public enum Suit {
                  CLUBS, DIAMONDS, HEARTS, SPADES, JOKER, SCORECARD
              }
              """
          ),
          //language=java
          java(
            """
              import suits.Suit;
              class Test {
                  void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Suit s when s == Suit.CLUBS -> System.out.println("Clubs");
                          case Suit s when s.equals(Suit.DIAMONDS) -> System.out.println("Diamonds");
                          case Suit s when Suit.HEARTS.equals(s) -> {
                              System.out.println("Hearts");
                          }
                          case Suit s when Suit.SPADES == s -> System.out.println("Spades");
                          case Suit s when Suit.JOKER == s -> System.out.println(s);
                          case Integer i -> System.out.println("Sorry?");
                          case String s -> System.out.println("Sorry?");
                          default -> System.out.println("Sorry?");
                      }
                  }
              }
              """,
            """
              import suits.Suit;
              class Test {
                  void score(Object obj) {
                      switch (obj) {
                          case null -> System.out.println("You did not enter the test yet");
                          case Suit.CLUBS -> System.out.println("Clubs");
                          case Suit.DIAMONDS -> System.out.println("Diamonds");
                          case Suit.HEARTS -> {
                              System.out.println("Hearts");
                          }
                          case Suit.SPADES -> System.out.println("Spades");
                          case Suit.JOKER -> System.out.println(Suit.JOKER);
                          case Integer i -> System.out.println("Sorry?");
                          case String s -> System.out.println("Sorry?");
                          default -> System.out.println("Sorry?");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void staticImportedEnumValue() {
        rewriteRun(
          java(
            """
              package suits;
              public enum Suit {
                  CLUBS, DIAMONDS, HEARTS, SPADES, JOKER
              }
              """
          ),
          //language=java
          java(
            """
              import suits.Suit;
              import static suits.Suit.JOKER;
              class Test {
                  void score(Object obj) {
                      switch (obj) {
                          case Suit s when JOKER == s -> System.out.println(s);
                      }
                  }
              }
              """,
            """
              import static suits.Suit.JOKER;
              class Test {
                  void score(Object obj) {
                      switch (obj) {
                          case JOKER -> System.out.println(JOKER);
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void noChangeWithIntendedUse() {
        rewriteRun(
          java(
            """
              package suits;
              public enum Suit {
                  CLUBS, DIAMONDS, HEARTS, SPADES, JOKER
              }
              """
          ),
          //language=java
          java(
            """
              import suits.Suit;
              import static suits.Suit.HEARTS;
              class Test {
                  void score(Object obj) {
                      switch (obj) {
                          case Suit.SPADES -> System.out.println(Suit.SPADES);
                          case HEARTS -> System.out.println(HEARTS);
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void keepFieldWithNameOfLabelVariable() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  enum Suit { CLUBS, JOKER }

                  static class Card {
                      Suit s = Suit.CLUBS;
                  }

                  void score(Suit suit, Card card) {
                      switch (suit) {
                          case Suit s when s == Suit.JOKER -> System.out.println(card.s + " " + s);
                          case Suit s -> System.out.println(s);
                      }
                  }
              }
              """,
            """
              class Test {
                  enum Suit { CLUBS, JOKER }

                  static class Card {
                      Suit s = Suit.CLUBS;
                  }

                  void score(Suit suit, Card card) {
                      switch (suit) {
                          case Suit.JOKER -> System.out.println(card.s + " " + Suit.JOKER);
                          case Suit s -> System.out.println(s);
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void statementsAfterColon() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  enum Suit { CLUBS, JOKER }

                  String score(Suit suit) {
                      switch (suit) {
                          case Suit s when s == Suit.JOKER:
                              return "joker " + s;
                          case Suit s:
                              return "other " + s;
                      }
                  }
              }
              """,
            """
              class Test {
                  enum Suit { CLUBS, JOKER }

                  String score(Suit suit) {
                      switch (suit) {
                          case Suit.JOKER:
                              return "joker " + Suit.JOKER;
                          case Suit s:
                              return "other " + s;
                      }
                  }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRUMP", "trump", "other", "Suit.DEFAULT", "this.trump"})
    void noChangeWhenComparedWithVariable(String variable) {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  enum Suit {
                      CLUBS, JOKER;
                      static final Suit DEFAULT = CLUBS;
                  }

                  static final Suit TRUMP = Suit.JOKER;
                  Suit trump = Suit.JOKER;

                  void score(Suit suit, Suit other) {
                      switch (suit) {
                          case Suit s when s == %s -> System.out.println("trump");
                          case Suit s -> System.out.println(s);
                      }
                  }
              }
              """.formatted(variable)
          )
        );
    }

    @Test
    void otherVariableOfTheSameName() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  enum Suit { CLUBS, HEARTS }

                  String name(Suit card) {
                      return switch (card) {
                          case Suit s when s == Suit.HEARTS -> {
                              Object other = new Object() {
                                  final Suit s = Suit.CLUBS;

                                  @Override
                                  public String toString() {
                                      return this.s.name();
                                  }
                              };
                              yield s.name() + other;
                          }
                          case Suit s -> "";
                      };
                  }
              }
              """,
            """
              class Test {
                  enum Suit { CLUBS, HEARTS }

                  String name(Suit card) {
                      return switch (card) {
                          case Suit.HEARTS -> {
                              Object other = new Object() {
                                  final Suit s = Suit.CLUBS;

                                  @Override
                                  public String toString() {
                                      return this.s.name();
                                  }
                              };
                              yield Suit.HEARTS.name() + other;
                          }
                          case Suit s -> "";
                      };
                  }
              }
              """
          )
        );
    }

    @Test
    void genericSelector() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.List;

              class Test {
                  enum Suit { CLUBS, HEARTS }

                  <T> void typeVariable(T card) {
                      switch (card) {
                          case Suit s when s == Suit.HEARTS -> System.out.println("hearts");
                          default -> System.out.println("other");
                      }
                  }

                  String wildcard(Comparable<?> card) {
                      return switch (card) {
                          case Suit s when s == Suit.HEARTS -> "hearts";
                          default -> "other";
                      };
                  }

                  String element(List<?> cards) {
                      return switch (cards.get(0)) {
                          case Suit s when s == Suit.HEARTS -> "hearts";
                          default -> "other";
                      };
                  }

                  String element2(List<? extends Comparable<Suit>> cards) {
                      return switch (cards.get(0)) {
                          case Suit s when s == Suit.HEARTS -> "hearts";
                          default -> "other";
                      };
                  }
              }
              """
          ),
          //language=java
          java(
            """
              class NoWildcard {
                  enum Suit { CLUBS, HEARTS }

                  String m(Comparable<Suit> card) {
                      return switch (card) {
                          case Suit s when s == Suit.HEARTS -> "hearts";
                          default -> "other";
                      };
                  }
              }
              """,
            """
              class NoWildcard {
                  enum Suit { CLUBS, HEARTS }

                  String m(Comparable<Suit> card) {
                      return switch (card) {
                          case Suit.HEARTS -> "hearts";
                          default -> "other";
                      };
                  }
              }
              """
          )
        );
    }
}
