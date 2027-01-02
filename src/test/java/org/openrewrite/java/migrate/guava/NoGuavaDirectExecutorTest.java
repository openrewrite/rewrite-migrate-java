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
package org.openrewrite.java.migrate.guava;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class NoGuavaDirectExecutorTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new NoGuavaDirectExecutor())
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void noDirectExecutor() {
        //language=java
        rewriteRun(
          java(
            """
              import java.util.concurrent.Executor;
              import com.google.common.util.concurrent.MoreExecutors;

              class Test {
                  Executor executor = MoreExecutors.directExecutor();
              }
              """,
            """
              import java.util.concurrent.Executor;

              class Test {
                  Executor executor = Runnable::run;
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "run(%s);",
      "Executor e; e = first ? %s : null;",
      "Executor[] e = {%s};",
      "new ArrayList<Executor>().add(%s);",
      "Executor e = Objects.requireNonNull(%s);",
      "Optional<Executor> e = Optional.of(%s);",
      "Supplier<Executor> e = () -> %s;",
      "Supplier<? extends Executor> e = () -> { return %s; };",
      "CompletableFuture.runAsync(() -> {}, %s);"
    })
    void targetIsExecutor(String statement) {
        rewriteRun(
          //language=java
          java(
            """
              import com.google.common.util.concurrent.MoreExecutors;

              %s
              """.formatted(testClass(statement.formatted("MoreExecutors.directExecutor()"))),
            testClass(statement.formatted("Runnable::run"))
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "MoreExecutors.directExecutor().execute(() -> {});",
      "(first ? MoreExecutors.directExecutor() : null).execute(() -> {});",
      "var e = MoreExecutors.directExecutor();",
      "Object e = MoreExecutors.directExecutor();",
      "Object[] e = {MoreExecutors.directExecutor()};",
      "Object e = (Object) MoreExecutors.directExecutor();",
      "boolean e = MoreExecutors.directExecutor() == null;",
      "Objects.hash(MoreExecutors.directExecutor());",
      "new ArrayList<Object>().add(MoreExecutors.directExecutor());",
      "Objects.requireNonNull(MoreExecutors.directExecutor()).execute(() -> {});",
      "Object e = Optional.of(MoreExecutors.directExecutor());",
      "Supplier<Object> e = () -> MoreExecutors.directExecutor();",
      "Executor e = switch (1) { case 1 -> MoreExecutors.directExecutor(); default -> null; };",
      "Executor e = switch (1) { default -> { yield MoreExecutors.directExecutor(); } };"
    })
    void noChangeWhereMethodReferenceDoesNotCompile(String statement) {
        rewriteRun(
          //language=java
          java(
            """
              import com.google.common.util.concurrent.MoreExecutors;

              %s
              """.formatted(testClass(statement))
          )
        );
    }

    private static String testClass(String statement) {
        return """
          import java.util.*;
          import java.util.concurrent.*;
          import java.util.function.Supplier;

          class Test {
              void run(Executor executor) {
              }

              void test(boolean first) {
                  %s
              }
          }""".formatted(statement);
    }
}
