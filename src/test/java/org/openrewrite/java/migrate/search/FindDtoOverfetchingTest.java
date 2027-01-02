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
package org.openrewrite.java.migrate.search;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class FindDtoOverfetchingTest implements RewriteTest {

    @ParameterizedTest
    @SuppressWarnings("ResultOfMethodCallIgnored")
    @ValueSource(strings = {
      "java.time.LocalDate", "java.time.*"
    })
    void findDtoOverfetching(String dtoType) {
        rewriteRun(
          spec -> spec.recipe(new FindDtoOverfetching(dtoType)),
          //language=java
          java(
            """
              import java.time.LocalDate;

              class Test {
                  void test(LocalDate date) {
                        date.getDayOfMonth();
                        date.getDayOfYear();
                  }

                  void test2(LocalDate date) {
                        date.getDayOfMonth();
                  }
              }
              """,
            """
              import java.time.LocalDate;

              class Test {
                  void test(LocalDate date) {
                        date.getDayOfMonth();
                        date.getDayOfYear();
                  }

                  /*~~(The only value this method reads from the DTO is `dayOfMonth`. Pass just that value if nothing else here needs the DTO.)~~>*/void test2(LocalDate date) {
                        date.getDayOfMonth();
                  }
              }
              """
          )
        );
    }

    @Test
    void mustHaveSelect() {
        rewriteRun(
          spec -> spec.recipe(new FindDtoOverfetching("animals.Dog")),
          //language=java
          java(
            """
              package animals;

              public class Dog {
                  String name;
                  String breed;

                  public String getName() {
                      return getBreed();
                  }

                  public String getBreed() {
                      return breed;
                  }
              }
              """
          )
        );
    }

    @Test
    void mustBeParameter() {
        rewriteRun(
          spec -> spec.recipe(new FindDtoOverfetching("animals.Dog")),
          //language=java
          java(
            """
              package animals;

              public class Dog {
                  String name;
                  String breed;

                  public String getName() {
                      return new Dog().getBreed();
                  }

                  public String getBreed() {
                      return breed;
                  }
              }
              """
          )
        );
    }

    @Language("java")
    private static final String DOG = """
      class Dog {
          String name;
          String breed;

          String getName() {
              return name;
          }

          String getBreed() {
              return breed;
          }

          boolean isOld() {
              return false;
          }
      }
      """;

    @Test
    void otherUsesOfParameter() {
        rewriteRun(
          spec -> spec.recipe(new FindDtoOverfetching("Dog")),
          java(DOG),
          //language=java
          java(
            """
              class Test {
                  String booleanGetter(Dog dog) {
                      return dog.isOld() ? "" : dog.getName();
                  }

                  String passedOn(Dog dog) {
                      booleanGetter(dog);
                      return dog.getName();
                  }

                  String field(Dog dog) {
                      return dog.breed + dog.getName();
                  }

                  Runnable anonymousClass(Dog dog) {
                      dog.getName();
                      return new Runnable() {
                          @Override
                          public void run() {
                              dog.getBreed();
                          }
                      };
                  }
              }
              """
          )
        );
    }

    @Test
    void eachParameterOnItsOwn() {
        rewriteRun(
          spec -> spec.recipe(new FindDtoOverfetching("Dog")),
          java(DOG),
          //language=java
          java(
            """
              class Test {
                  boolean sameBreed(Dog one, Dog other) {
                      return one.getBreed().equals(other.getName() + other.getBreed());
                  }
              }
              """,
            """
              class Test {
                  /*~~(The only value this method reads from the DTO is `breed`. Pass just that value if nothing else here needs the DTO.)~~>*/boolean sameBreed(Dog one, Dog other) {
                      return one.getBreed().equals(other.getName() + other.getBreed());
                  }
              }
              """
          )
        );
    }
}
