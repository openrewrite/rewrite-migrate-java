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
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class NoGuavaSetsFilterTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new NoGuavaSetsFilter())
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void writesSupplierThatOverloadedMethodAccepts() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.Sets;

              import java.util.Set;

              class Test {
                  void test(Set<String> set) {
                      Set<String> filtered = Sets.filter(set, s -> s.isEmpty());
                      System.out.println(Sets.filter(set, s -> s.isEmpty()));
                      System.out.println((Sets.filter(set, s -> s.isEmpty())));
                  }
              }
              """,
            """
              import java.util.LinkedHashSet;
              import java.util.Set;
              import java.util.stream.Collectors;

              class Test {
                  void test(Set<String> set) {
                      Set<String> filtered = set.stream().filter(s -> s.isEmpty()).collect(Collectors.toCollection(LinkedHashSet::new));
                      System.out.println(set.stream().filter(s -> s.isEmpty()).collect(Collectors.toCollection(() -> new LinkedHashSet<>())));
                      System.out.println((set.stream().filter(s -> s.isEmpty()).collect(Collectors.toCollection(() -> new LinkedHashSet<>()))));
                  }
              }
              """
          )
        );
    }
}
