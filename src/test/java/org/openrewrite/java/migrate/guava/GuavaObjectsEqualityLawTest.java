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
package org.openrewrite.java.migrate.guava;

import org.junit.jupiter.api.Test;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class GuavaObjectsEqualityLawTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new GuavaObjectsEqualToJavaUtilObjectsEquals())
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @Test
    void preparedCall() {
        rewriteRun(
          java(
            """
              import com.google.common.base.Objects;
              class A {
                  static boolean test(Object a, Object b) {
                      return Objects.equal(a, b);
                  }
              }
              """,
            """
              import java.util.Objects;
              
              class A {
                  static boolean test(Object a, Object b) {
                      return Objects.equals(a, b);
                  }
              }
              """
          )
        );
    }

    @Test
    void methodReference() {
        rewriteRun(
          java(
            """
              package example;
              import com.google.common.base.Objects;
              interface Equality {
                  boolean test(Object a, Object b);
              }
              class A {
                  static Equality predicate() {
                      return Objects::equal;
                  }
                  static boolean test() {
                      return predicate().test(null, null);
                  }
              }
              """,
            """
              package example;
              
              import java.util.Objects;
              
              interface Equality {
                  boolean test(Object a, Object b);
              }
              class A {
                  static Equality predicate() {
                      return Objects::equals;
                  }
                  static boolean test() {
                      return predicate().test(null, null);
                  }
              }
              """
          )
        );
    }
}
