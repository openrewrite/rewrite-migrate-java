/*
 * Copyright 2026 the original author or authors.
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
package org.openrewrite.java.migrate.lombok.log;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UseLogTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UseLog(null))
          .parser(JavaParser.fromJavaVersion()
            .logCompilationWarningsAndErrors(true));
    }

    @DocumentExample
    @Test
    void replaceLog() {
        rewriteRun(
          // language=java
          java(
            """
              import java.util.logging.Logger;
              class A {
                  private static final Logger log = Logger.getLogger(A.class.getName());
              }
              """,
            """
              import lombok.extern.java.Log;

              @Log
              class A {
              }
              """
          )
        );
    }

    @Test
    void annotatesOnlyTheClassWithTheLogger() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.logging.Logger;

              class Outer {
                  static class Nested {
                      private static final Logger log = Logger.getLogger(Nested.class.getName());
                  }
              }

              interface Api {
                  class Nested {
                      private static final Logger log = Logger.getLogger(Nested.class.getName());
                  }
              }
              """,
            """
              import lombok.extern.java.Log;

              class Outer {
                  @Log
                  static class Nested {
                  }
              }

              interface Api {
                  @Log
                  class Nested {
                  }
              }
              """
          )
        );
    }

    @Test
    void keepLoggerOfClassThatLombokDoesNotAnnotate() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.logging.Logger;

              enum A {
                  CONSTANT {
                      private static final Logger log = Logger.getLogger(A.class.getName());
                  };

                  Object anonymous = new StringBuilder().append(new Object() {
                      private static final Logger log = Logger.getLogger(A.class.getName());
                  });

                  void local() {
                      class Local {
                          private static final Logger log = Logger.getLogger(Local.class.getName());
                      }
                  }

                  static class Outer {
                      class Inner {
                          private static final Logger log = Logger.getLogger(Inner.class.getName());
                      }
                  }
              }
              """
          )
        );
    }
}
