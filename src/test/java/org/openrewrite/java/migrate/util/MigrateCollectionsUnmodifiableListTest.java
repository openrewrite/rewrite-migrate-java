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
package org.openrewrite.java.migrate.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.java.search.FindMethods;
import org.openrewrite.java.tree.J;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.version;

class MigrateCollectionsUnmodifiableListTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateCollectionsUnmodifiableList());
    }

    @DocumentExample
    @Test
    void unmodifiableEmptyList() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;

                class Test {
                    List<Integer> l = Collections.unmodifiableList(Arrays.asList());
                }
                """,
              """
                import java.util.List;

                class Test {
                    List<Integer> l = List.of();
                }
                """
            ),
            9
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/67")
    @Test
    void unmodifiableList() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;

                class Test {
                    List<Integer> l = Collections.unmodifiableList(Arrays.asList(1, 2, 3));
                }
                """,
              """
                import java.util.List;

                class Test {
                    List<Integer> l = List.of(1, 2, 3);
                }
                """,
              spec -> spec.afterRecipe(cu -> assertThat(FindMethods.find(cu, "java.util.List of(..)"))
                .singleElement()
                .satisfies(listOf -> assertThat(((J.MethodInvocation) listOf).getMethodType().getParameterTypes()).hasSize(3)))
            ),
            9
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/67")
    @Test
    void unmodifiableListTyped() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;
                import java.time.LocalDate;

                class Test {
                    List<LocalDate> s = Collections.unmodifiableList(Arrays.asList(LocalDate.of(2010,1,1),LocalDate.now()));
                }
                """,
              """
                import java.util.List;
                import java.time.LocalDate;

                class Test {
                    List<LocalDate> s = List.of(LocalDate.of(2010,1,1),LocalDate.now());
                }
                """
            ),
            9
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/805")
    @Test
    void preserveComments() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;

                class Test {
                    List<String> bar = Collections.unmodifiableList(Arrays.asList(
                        "1", // this is one
                        "2" // this is two
                    ));
                }
                """,
              """
                import java.util.List;

                class Test {
                    List<String> bar = List.of(
                        "1", // this is one
                        "2" // this is two
                    );
                }
                """
            ),
            9
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "List<String> l = Collections.unmodifiableList(Arrays.asList(\"a\", null));",
      "List<String> l = Collections.unmodifiableList(Arrays.asList(array));"
    })
    void doesNotChangeWhereResultDiffers(String statement) {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;

                class Test {
                    void test(String[] array) {
                        %s
                    }
                }
                """.formatted(statement)
            ),
            11
          )
        );
    }

    @Test
    void keepsTypeArguments() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;

                class Test {
                    void test() {
                        var l = Collections.<Object>unmodifiableList(Arrays.asList("a"));
                        var k = Collections.unmodifiableList(Arrays.<Object>asList("a"));
                    }
                }
                """,
              """
                import java.util.List;

                class Test {
                    void test() {
                        var l = List.<Object>of("a");
                        var k = List.<Object>of("a");
                    }
                }
                """
            ),
            11
          )
        );
    }
}
