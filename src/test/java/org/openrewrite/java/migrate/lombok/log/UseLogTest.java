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
                  class Nested {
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
                  class Nested {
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
    void keepLoggerThatIsCreatedAfterOtherCode() {
        rewriteRun(
          // language=java
          java(
            """
              import java.util.logging.Logger;
              class Configured {
                  static {
                      System.setProperty("java.util.logging.config.file", "logging.properties");
                  }
                  private static final Logger log = Logger.getLogger(Configured.class.getName());
              }
              """
          ),
          // language=java
          java(
            """
              import java.util.logging.Logger;
              class Singleton {
                  static final Singleton INSTANCE = new Singleton();
                  private static final Logger log = Logger.getLogger(Singleton.class.getName());
              }
              """
          )
        );
    }

    @Test
    void replaceLoggerAfterConstantsAndInstanceFields() {
        rewriteRun(
          // language=java
          java(
            """
              import java.util.logging.Logger;
              class A {
                  private static final long serialVersionUID = -1L;
                  static final String NAME = "a" + "b";
                  static int count;
                  final Object lock = new Object();
                  private static final Logger log = Logger.getLogger(A.class.getName());
              }
              """,
            """
              import lombok.extern.java.Log;

              @Log
              class A {
                  private static final long serialVersionUID = -1L;
                  static final String NAME = "a" + "b";
                  static int count;
                  final Object lock = new Object();
              }
              """
          )
        );
    }
}
