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
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.search.FindMethods;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class StreamFindFirstTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new StreamFindFirst())
                .parser(JavaParser.fromJavaVersion().logCompilationWarningsAndErrors(true))
                .allSources(src -> src.markers(javaVersion(21)));
    }

    @DocumentExample
    @Test
    void sequencedCollection() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.*;

                                class Foo {
                                    void bar(SequencedCollection<String> collection) {
                                        String first = collection.stream().findFirst().orElseThrow();
                                    }
                                }
                                """,
                        """
                                import java.util.*;

                                class Foo {
                                    void bar(SequencedCollection<String> collection) {
                                        String first = collection.getFirst();
                                    }
                                }
                                """,
                        spec -> spec.afterRecipe(cu -> assertThat(FindMethods.find(cu, "java.util.SequencedCollection getFirst()"))
                                .singleElement()
                                .satisfies(getFirst -> assertThat(TypeUtils.isString(((J.MethodInvocation) getFirst).getType())).isTrue()))
                )
        );
    }

    @Test
    void regularCollection() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.*;

                                class Foo {
                                    void bar(Collection<String> collection) {
                                        String first = collection.stream().findFirst().orElseThrow();
                                    }
                                }
                                """
                )
        );
    }
}
