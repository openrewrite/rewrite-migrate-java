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
package org.openrewrite.java.migrate.sql;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateDriverManagerSetLogStreamTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateDriverManagerSetLogStream());
    }

    @DocumentExample
    @Test
    void migrateDefineClass() {
        //language=java
        rewriteRun(
          java(
            """
              package org.openrewrite;

              import java.sql.DriverManager;

              class Test {
                  public void method() {
                      DriverManager.setLogStream(System.out);
                  }
              }
              """,
            """
              package org.openrewrite;

              import java.sql.DriverManager;

              class Test {
                  public void method() {
                      DriverManager.setLogWriter(new java.io.PrintWriter(System.out));
                  }
              }
              """
          )
        );
    }

    @Test
    void turnLoggingOff() {
        //language=java
        rewriteRun(
          java(
            """
              import java.sql.DriverManager;

              class Test {
                  void method() {
                      DriverManager.setLogStream(null);
                      DriverManager.setLogStream((java.io.PrintStream) null);
                  }
              }
              """,
            """
              import java.sql.DriverManager;

              class Test {
                  void method() {
                      DriverManager.setLogWriter(null);
                      DriverManager.setLogWriter(null);
                  }
              }
              """
          )
        );
    }
}
