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
package org.openrewrite.java.migrate.lang;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

@SuppressWarnings("deprecation")
class MigrateClassNewInstanceToGetDeclaredConstructorNewInstanceTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateClassNewInstanceToGetDeclaredConstructorNewInstance())
          .allSources(s -> s.markers(javaVersion(9)));
    }

    @DocumentExample
    @Test
    void methodThrowsThrowable() {
        //language=java
        rewriteRun(
          java(
            """
              package com.abc;

              class A {
                 public void test() throws Throwable {
                     Class<?> class_ = Class.forName("org.openrewrite.Test");
                     class_.newInstance();
                 }
              }
              """,
            """
              package com.abc;

              class A {
                 public void test() throws Throwable {
                     Class<?> class_ = Class.forName("org.openrewrite.Test");
                     class_.getDeclaredConstructor().newInstance();
                 }
              }
              """
          )
        );
    }

    @Test
    void doesNotThrowExceptionOrThrowable() {
        //language=java
        rewriteRun(
          java(
            """
              package com.abc;

              class A {
                 public void test() throws ClassNotFoundException, InstantiationException, IllegalAccessException {
                     Class<?> class_ = Class.forName("org.openrewrite.Test");
                     class_.newInstance();
                 }
              }
              """
          )
        );
    }

    @Test
    void tryBlockCatchesException() {
        //language=java
        rewriteRun(
          java(
            """
              package com.abc;

              class A {
                  public void test() {
                      try {
                          Class<?> class_ = Class.forName("org.openrewrite.Test");
                          class_.newInstance();
                      } catch (Exception ex) {
                          System.out.println(ex.getMessage());
                      }
                  }
              }
              """,
            """
              package com.abc;

              class A {
                  public void test() {
                      try {
                          Class<?> class_ = Class.forName("org.openrewrite.Test");
                          class_.getDeclaredConstructor().newInstance();
                      } catch (Exception ex) {
                          System.out.println(ex.getMessage());
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void newInstanceInCatch() {
        //language=java
        rewriteRun(
          java(
            """
              package com.abc;

              class A {
                  public void test() throws IllegalAccessException, InstantiationException {
                      try {
                          System.out.println();
                      } catch (Exception ex) {
                          Class<?> class_ = Class.forName("org.openrewrite.Test");
                          class_.newInstance();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void newInstanceInCatchMethodDeclarationThrowsException() {
        //language=java
        rewriteRun(
          java(
            """
              package com.abc;

              class A {
                  public void test() throws Exception {
                      try {
                          System.out.println();
                      } catch (Exception ex) {
                          Class<?> class_ = Class.forName("org.openrewrite.Test");
                          class_.newInstance();
                      }
                  }
              }
              """,
            """
              package com.abc;

              class A {
                  public void test() throws Exception {
                      try {
                          System.out.println();
                      } catch (Exception ex) {
                          Class<?> class_ = Class.forName("org.openrewrite.Test");
                          class_.getDeclaredConstructor().newInstance();
                      }
                  }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      // The `throws` of the method doesn't cover a lambda
      "Factory f = () -> type.newInstance();",
      "Factory f = () -> { return type.newInstance(); };",
      // The `catch` doesn't cover `finally`
      "Factory f = () -> { try { return 1; } catch (Exception e) { return 2; } finally { type.newInstance(); } };",
      // These are for exceptions of the constructor, and for a class without a constructor that fits
      "try { type.newInstance(); } catch (IllegalStateException e) { }",
      "try { type.newInstance(); } catch (RuntimeException e) { } catch (Exception e) { }",
      "try { type.newInstance(); } catch (InstantiationException e) { }"
    })
    void doesNotChangeWhereNewExceptionsEndUpElsewhere(String statement) {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  interface Factory {
                      Object create() throws InstantiationException, IllegalAccessException;
                  }

                  void test(Class<?> type) throws Exception {
                      %s
                  }
              }
              """.formatted(statement)
          )
        );
    }

    @Test
    void lambdaThatMayThrowException() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.concurrent.Callable;

              class Test {
                  Callable<Object> test(Class<?> type) {
                      return () -> type.newInstance();
                  }
              }
              """,
            """
              import java.util.concurrent.Callable;

              class Test {
                  Callable<Object> test(Class<?> type) {
                      return () -> type.getDeclaredConstructor().newInstance();
                  }
              }
              """
          )
        );
    }
}
