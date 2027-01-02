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

class NoGuavaCollectionFactoryTypeArgumentsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new NoGuavaCollectionFactoryTypeArguments())
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void keepsImportOfTypeArgument() {
        //language=java
        rewriteRun(
          java(
            """
              import com.google.common.collect.*;

              class Test {
                  ArrayListMultimap<String, String> map = ArrayListMultimap.create();
                  int lists = Lists.<Multimap<String, String>>newArrayList().size();
                  int maps = Maps.<String, Table<String, Integer, Long>>newHashMap().size();
              }
              """,
            """
              import com.google.common.collect.ArrayListMultimap;
              import com.google.common.collect.Multimap;
              import com.google.common.collect.Table;

              import java.util.ArrayList;
              import java.util.HashMap;

              class Test {
                  ArrayListMultimap<String, String> map = ArrayListMultimap.create();
                  int lists = new ArrayList<Multimap<String, String>>().size();
                  int maps = new HashMap<String, Table<String, Integer, Long>>().size();
              }
              """
          )
        );
    }
}
