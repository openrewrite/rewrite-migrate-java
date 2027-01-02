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
package org.openrewrite.java.migrate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ArrayStoreExceptionToTypeNotPresentExceptionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ArrayStoreExceptionToTypeNotPresentException());
    }

    @DocumentExample
    @Test
    void replaceCaughtException() {
        rewriteRun(
          //language=java
          java(
            """
              import java.lang.annotation.*;
              import java.util.*;

              public class Test {
                  public void testMethod() {
                      try {
                          Object o = "test";
                          o.getClass().getAnnotation(Override.class);
                      } catch (ArrayStoreException e) {
                          System.out.println("Caught Exception");
                      }
                      try {
                          Object.class.getAnnotation(Override.class);
                      } catch (ArrayStoreException e) {
                          System.out.println("Caught ArrayStoreException");
                      }
                  }
              }
              """,
            """
              import java.lang.annotation.*;
              import java.util.*;

              public class Test {
                  public void testMethod() {
                      try {
                          Object o = "test";
                          o.getClass().getAnnotation(Override.class);
                      } catch (ArrayStoreException | TypeNotPresentException e) {
                          System.out.println("Caught Exception");
                      }
                      try {
                          Object.class.getAnnotation(Override.class);
                      } catch (ArrayStoreException | TypeNotPresentException e) {
                          System.out.println("Caught ArrayStoreException");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void retainOtherCaughtExceptions() {
        rewriteRun(
          //language=java
          java(
            """
              public class Test {
                  public void testMethod() {
                      try {
                          Object o = "test";
                          o.getClass().getAnnotation(Override.class);
                      } catch (NullPointerException e) {
                          System.out.println("Caught Exception");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void retainArrayStoreExceptionWithoutClassGetAnnotation() {
        rewriteRun(
          //language=java
          java(
            """
              public class Test {
                  public void testMethod() {
                      try {
                          Object o = "test";
                      } catch (ArrayStoreException e) {
                          System.out.println("Caught Exception");
                      }
                  }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "{ type.getAnnotation(Override.class); } catch (ArrayStoreException e) { handle(e); }",
      "{ type.getAnnotation(Override.class); } catch (ArrayStoreException e) { e = null; }",
      "{ type.getAnnotation(Override.class); } catch (RuntimeException e) { }",
      "{ type.getAnnotation(Override.class); } catch (ArrayStoreException e) { } catch (TypeNotPresentException e) { }",
      "{ } catch (ArrayStoreException e) { type.getAnnotation(Override.class); }"
    })
    void retainWhereBothCannotBeCaught(String code) {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  void test(Class<?> type) throws Exception {
                      try %s
                  }

                  void handle(ArrayStoreException e) {
                  }

                  void log(Object... arguments) {
                  }
              }
              """.formatted(code)
          )
        );
    }

    @Test
    void useOfTheCaughtException() {
        rewriteRun(
          //language=java
          java(
            """
              class Test {
                  void test(Class<?> type) throws Exception {
                      try { type.getAnnotation(Override.class); } catch (ArrayStoreException e) { log("failed", e); throw new IllegalStateException(e.getMessage() + e, e); }
                  }

                  void handle(ArrayStoreException e) {
                  }

                  void log(Object... arguments) {
                  }
              }
              """,
            """
              class Test {
                  void test(Class<?> type) throws Exception {
                      try { type.getAnnotation(Override.class); } catch (ArrayStoreException | TypeNotPresentException e) { log("failed", e); throw new IllegalStateException(e.getMessage() + e, e); }
                  }

                  void handle(ArrayStoreException e) {
                  }

                  void log(Object... arguments) {
                  }
              }
              """
          )
        );
    }
}
