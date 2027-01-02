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
import org.openrewrite.Issue;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.version;

class MigrateCollectionsUnmodifiableSetTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateCollectionsUnmodifiableSet());
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/67")
    @Test
    void unmodifiableSet() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;

                class Test {
                    Set<Integer> s = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(1, 2, 3)));
                }
                """,
              """
                import java.util.Set;

                class Test {
                    Set<Integer> s = Set.of(1, 2, 3);
                }
                """
            ),
            9
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/67")
    @Test
    void unmodifiableSetTyped() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;
                import java.time.LocalDate;

                class Test {
                    Set<LocalDate> s = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(LocalDate.of(2010, 1, 1), LocalDate.now())));
                }
                """,
              """
                import java.util.Set;
                import java.time.LocalDate;

                class Test {
                    Set<LocalDate> s = Set.of(LocalDate.of(2010, 1, 1), LocalDate.now());
                }
                """
            ),
            9
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "Set<String> s = Collections.unmodifiableSet(new TreeSet<>(Arrays.asList(\"b\", \"a\")));",
      "Set<String> s = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(\"b\", \"a\")));",
      "Set<String> s = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(\"a\", \"a\")));",
      "Set<String> s = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(\"a\", null)));",
      "Set<String> s = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(\"a\")) {{ add(\"b\"); }});"
    })
    void doesNotChangeWhereResultDiffers(String statement) {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import java.util.*;

                class Test {
                    void test() {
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
                        var s = Collections.<Object>unmodifiableSet(new HashSet<>(Arrays.asList("a")));
                        var t = Collections.unmodifiableSet(new HashSet<Object>(Arrays.asList("a")));
                        var u = Collections.unmodifiableSet(new HashSet<>(Arrays.<Object>asList("a")));
                    }
                }
                """,
              """
                import java.util.Set;

                class Test {
                    void test() {
                        var s = Set.<Object>of("a");
                        var t = Set.<Object>of("a");
                        var u = Set.<Object>of("a");
                    }
                }
                """
            ),
            11
          )
        );
    }
}
