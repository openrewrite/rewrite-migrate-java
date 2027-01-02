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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class NoGuavaSetsNewHashSetTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new NoGuavaSetsNewHashSet())
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void replaceWithNewHashSet() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.*;

              import java.util.Set;

              class Test {
                  Set<Integer> cardinalsWorldSeries = Sets.newHashSet();
              }
              """,
            """
              import java.util.HashSet;
              import java.util.Set;

              class Test {
                  Set<Integer> cardinalsWorldSeries = new HashSet<>();
              }
              """
          )
        );
    }

    @Test
    void replaceWithNewHashSetCollection() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.*;

              import java.util.Collections;
              import java.util.List;
              import java.util.Set;

              class Test {
                  List<Integer> l = Collections.emptyList();
                  Set<Integer> cardinalsWorldSeries = Sets.newHashSet(l);
              }
              """,
            """
              import java.util.Collections;
              import java.util.HashSet;
              import java.util.List;
              import java.util.Set;

              class Test {
                  List<Integer> l = Collections.emptyList();
                  Set<Integer> cardinalsWorldSeries = new HashSet<>(l);
              }
              """
          )
        );
    }

    @Test
    void replaceWithNewHashSetVarargs() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.*;

              import java.util.Set;

              class Test {
                  Set<Integer> cardinalsWorldSeries = Sets.newHashSet(2006, 2011);
              }
              """,
            """
              import java.util.Arrays;
              import java.util.HashSet;
              import java.util.Set;

              class Test {
                  Set<Integer> cardinalsWorldSeries = new HashSet<>(Arrays.asList(2006, 2011));
              }
              """
          )
        );
    }

    @Test
    void setsNewHashSetWithCollectionStillWorks() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.Sets;

              import java.util.List;
              import java.util.Set;

              class Test {
                  public static void test(List<String> myList) {
                      Set<String> result = Sets.newHashSet(myList);
                  }
              }
              """,
            """
              import java.util.HashSet;
              import java.util.List;
              import java.util.Set;

              class Test {
                  public static void test(List<String> myList) {
                      Set<String> result = new HashSet<>(myList);
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsTypeArguments() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.Sets;

              import java.util.List;
              import java.util.Map;

              class Test {
                  <T> void test(List<String> myList, T t) {
                      var empty = Sets.<Map.Entry<String, Integer>>newHashSet();
                      Sets.<Object>newHashSet("a").add(1);
                      Sets.<Object>newHashSet(myList).add(1);
                      var generic = Sets.<T>newHashSet(t, null);
                      var nested = Sets.<List<String>>newHashSet(myList);
                  }
              }
              """,
            """
              import java.util.Arrays;
              import java.util.HashSet;
              import java.util.List;
              import java.util.Map;

              class Test {
                  <T> void test(List<String> myList, T t) {
                      var empty = new HashSet<Map.Entry<String, Integer>>();
                      new HashSet<Object>(Arrays.asList("a")).add(1);
                      new HashSet<Object>(myList).add(1);
                      var generic = new HashSet<T>(Arrays.asList(t, null));
                      var nested = new HashSet<List<String>>(Arrays.asList(myList));
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsImportOfTypeArgument() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.*;

              class Test {
                  ArrayListMultimap<String, String> map = ArrayListMultimap.create();
                  int size = Sets.<Multimap<String, String>>newHashSet().size();
              }
              """,
            """
              import com.google.common.collect.ArrayListMultimap;
              import com.google.common.collect.Multimap;

              import java.util.HashSet;

              class Test {
                  ArrayListMultimap<String, String> map = ArrayListMultimap.create();
                  int size = new HashSet<Multimap<String, String>>().size();
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void setsNewHashSetWithIterablesFilter() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.util.ArrayList;
                  import java.util.List;

                  import com.google.common.collect.Iterables;
                  import com.google.common.collect.Sets;

                  class Test {
                      void test() {
                          final List<ClassCastException> result = new ArrayList<ClassCastException>();
                          List<Exception> myExceptions = new ArrayList<Exception>();
                          result.addAll(Sets.newHashSet(Iterables.filter(myExceptions, ClassCastException.class)));
                      }
                  }
                  """
              )
            );
        }

        @Test
        void setsNewHashSetWithIteratorsFilter() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.util.Collection;
                  import java.util.Iterator;

                  import com.google.common.collect.Iterators;
                  import com.google.common.collect.Sets;

                  class Test {
                      public Collection<String> collectExistingRepresentations(Iterator<Object> iterator) {
                          return Sets.newHashSet(Iterators.filter(iterator, String.class));
                      }
                  }
                  """
              )
            );
        }

        @Test
        void setsNewHashSetWithCustomIterable() {
            //language=java
            rewriteRun(
              java(
                """
                  import com.google.common.collect.Sets;

                  class Test {
                      void test(Iterable<String> myIterable) {
                          var result = Sets.newHashSet(myIterable);
                      }
                  }
                  """
              )
            );
        }
    }
}
