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
package org.openrewrite.java.migrate.guava;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class NoMapsAndSetsWithExpectedSizeTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new NoMapsAndSetsWithExpectedSize());
    }

    @DocumentExample
    @Test
    void noMapSetWithExpectedSize() {
        rewriteRun(
          //language=java
          java(
            """
              import com.google.common.collect.Maps;
              import com.google.common.collect.Sets;
              import java.util.Map;
              import java.util.Set;

              class A {
                  void method() {
                      Map<String, String> a = Maps.newHashMapWithExpectedSize(1);
                      Map<String, String> b = Maps.newLinkedHashMapWithExpectedSize(1);
                      Set<String> c = Sets.newHashSetWithExpectedSize(1);
                      Set<String> d = Sets.newLinkedHashSetWithExpectedSize(1);
                  }
              }
              """,
            """
              import java.util.*;

              class A {
                  void method() {
                      Map<String, String> a = HashMap.newHashMap(1);
                      Map<String, String> b = LinkedHashMap.newLinkedHashMap(1);
                      Set<String> c = HashSet.newHashSet(1);
                      Set<String> d = LinkedHashSet.newLinkedHashSet(1);
                  }
              }
              """,
            spec -> spec.markers(javaVersion(21))
          )
        );
    }

    @Test
    void keepsTypeArguments() {
        rewriteRun(
          //language=java
          java(
            """
              import com.google.common.collect.Maps;
              import com.google.common.collect.Sets;

              class A {
                  void method() {
                      var a = Maps.<String, Integer>newHashMapWithExpectedSize(1);
                      var b = Maps.<String, Integer>newLinkedHashMapWithExpectedSize(1);
                      var c = Sets.<String>newHashSetWithExpectedSize(1);
                      var d = Sets.<String>newLinkedHashSetWithExpectedSize(1);
                  }
              }
              """,
            """
              import java.util.HashMap;
              import java.util.HashSet;
              import java.util.LinkedHashMap;
              import java.util.LinkedHashSet;

              class A {
                  void method() {
                      var a = HashMap.<String, Integer>newHashMap(1);
                      var b = LinkedHashMap.<String, Integer>newLinkedHashMap(1);
                      var c = HashSet.<String>newHashSet(1);
                      var d = LinkedHashSet.<String>newLinkedHashSet(1);
                  }
              }
              """,
            spec -> spec.markers(javaVersion(21))
          )
        );
    }
}
