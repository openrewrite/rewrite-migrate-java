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
package org.openrewrite.java.migrate.jakarta;

import org.junit.jupiter.api.Test;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;

class HasNoJakartaAnnotationsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new HasNoJakartaAnnotations())
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "jakarta.annotation-api-2.1.1"));
    }

    @Test
    void projectsWithAndWithoutAnnotations() {
        rewriteRun(
          mavenProject("lifecycle",
            java(
              """
                import jakarta.annotation.PostConstruct;

                class A {
                    @PostConstruct
                    void init() {
                    }
                }
                """
            )
          ),
          mavenProject("none",
            java(
              """
                class B {
                }
                """,
              """
                /*~~(This project has no Jakarta annotations.)~~>*/class B {
                }
                """
            )
          )
        );
    }

    @Test
    void annotationOfSubpackage() {
        rewriteRun(
          mavenProject("security",
            java(
              """
                import jakarta.annotation.security.RolesAllowed;

                class A {
                    @RolesAllowed("admin")
                    void delete() {
                    }
                }
                """
            )
          )
        );
    }
}
