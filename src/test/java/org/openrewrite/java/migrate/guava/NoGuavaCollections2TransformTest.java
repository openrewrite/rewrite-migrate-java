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
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class NoGuavaCollections2TransformTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipeFromResources("org.openrewrite.java.migrate.guava.NoGuavaCollections2Transform")
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void replaceCollections2Transform() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Collection;

                                import com.google.common.base.Function;
                                import com.google.common.collect.Collections2;

                                class Test {
                                    Iterable<Integer> test(Collection<String> collection, Function<String, Integer> toSize) {
                                        return Collections2.transform(collection, toSize);
                                    }
                                }
                                """,
                        """
                                import java.util.Collection;
                                import java.util.stream.Collectors;

                                import com.google.common.base.Function;

                                class Test {
                                    Iterable<Integer> test(Collection<String> collection, Function<String, Integer> toSize) {
                                        return collection.stream().map(toSize).collect(Collectors.toList());
                                    }
                                }
                                """
                )
        );
    }
}
