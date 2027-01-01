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
package org.openrewrite.java.migrate.jakarta;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UpdateAnnotationAttributeJavaxToJakartaTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpdateAnnotationAttributeJavaxToJakarta("@jakarta.validation.constraints..*"))
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "jakarta.validation-api-3.0.2"));
    }

    @DocumentExample
    @Test
    void keepEscapes() {
        rewriteRun(
          //language=java
          java(
            """
              import jakarta.validation.constraints.NotNull;
              import jakarta.validation.constraints.Pattern;

              class Form {
                  @NotNull(message = "{javax.validation.constraints.NotNull.message}")
                  @Pattern(regexp = "javax.\\\\w+", message = "no \\"javax.x\\" here\\n")
                  String type;
              }
              """,
            """
              import jakarta.validation.constraints.NotNull;
              import jakarta.validation.constraints.Pattern;

              class Form {
                  @NotNull(message = "{jakarta.validation.constraints.NotNull.message}")
                  @Pattern(regexp = "jakarta.\\\\w+", message = "no \\"jakarta.x\\" here\\n")
                  String type;
              }
              """
          )
        );
    }

    @Test
    void keepOtherValues() {
        rewriteRun(
          //language=java
          java(
            """
              import jakarta.validation.constraints.Size;

              class Form {
                  @Size(max = 3, message = "say \\"javax\\"")
                  String type;
              }
              """
          )
        );
    }
}
