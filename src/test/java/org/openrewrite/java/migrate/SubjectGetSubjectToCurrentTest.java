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
package org.openrewrite.java.migrate;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class SubjectGetSubjectToCurrentTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new SubjectGetSubjectToCurrent())
          .allSources(s -> s.markers(javaVersion(21)));
    }

    @DocumentExample
    @Test
    void currentContext() {
        rewriteRun(
          //language=java
          java(
            """
              import java.security.AccessController;

              import javax.security.auth.Subject;

              class Test {
                  Subject find() {
                      return Subject.getSubject(AccessController.getContext());
                  }
              }
              """,
            """
              import javax.security.auth.Subject;

              class Test {
                  Subject find() {
                      return Subject.current();
                  }
              }
              """
          )
        );
    }

    @Test
    void localVariable() {
        rewriteRun(
          //language=java
          java(
            """
              import java.security.AccessControlContext;
              import java.security.AccessController;

              import javax.security.auth.Subject;

              class Test {
                  boolean isReadOnly() {
                      AccessControlContext context = AccessController.getContext();
                      if (context == null) {
                          return false;
                      }
                      Subject subject = Subject.getSubject(context);
                      return subject != null && subject.isReadOnly();
                  }

                  Subject find() {
                      AccessControlContext context = AccessController.getContext();
                      return Subject.getSubject(context);
                  }
              }
              """,
            """
              import java.security.AccessControlContext;
              import java.security.AccessController;

              import javax.security.auth.Subject;

              class Test {
                  boolean isReadOnly() {
                      AccessControlContext context = AccessController.getContext();
                      if (context == null) {
                          return false;
                      }
                      Subject subject = Subject.current();
                      return subject != null && subject.isReadOnly();
                  }

                  Subject find() {
                      return Subject.current();
                  }
              }
              """
          )
        );
    }

    @Test
    void staticImport() {
        rewriteRun(
          //language=java
          java(
            """
              import static java.security.AccessController.getContext;
              import static javax.security.auth.Subject.getSubject;

              class Test {
                  Object find() {
                      return getSubject(getContext());
                  }
              }
              """,
            """
              import javax.security.auth.Subject;

              class Test {
                  Object find() {
                      return Subject.current();
                  }
              }
              """
          )
        );
    }

    @Test
    void keepOtherContexts() {
        rewriteRun(
          //language=java
          java(
            """
              import java.security.AccessControlContext;
              import java.security.AccessController;
              import java.util.function.Supplier;

              import javax.security.auth.Subject;

              class Test {
                  private final AccessControlContext creation = AccessController.getContext();

                  Subject ofCreation() {
                      return Subject.getSubject(creation);
                  }

                  Subject ofParameter(AccessControlContext context) {
                      return Subject.getSubject(context);
                  }

                  Supplier<Subject> ofCaller() {
                      AccessControlContext context = AccessController.getContext();
                      return () -> Subject.getSubject(context);
                  }

                  Subject ofReassigned(AccessControlContext other) {
                      AccessControlContext context = AccessController.getContext();
                      if (other != null) {
                          context = other;
                      }
                      return Subject.getSubject(context);
                  }
              }
              """
          )
        );
    }

    @Test
    void keepBeforeJava18() {
        rewriteRun(
          spec -> spec.allSources(s -> s.markers(javaVersion(17))),
          //language=java
          java(
            """
              import java.security.AccessController;

              import javax.security.auth.Subject;

              class Test {
                  Subject find() {
                      return Subject.getSubject(AccessController.getContext());
                  }
              }
              """
          )
        );
    }

    @Test
    void partOfUpgrade() {
        rewriteRun(
          spec -> spec.recipeFromResources("org.openrewrite.java.migrate.RemovedSubjectMethods"),
          //language=java
          java(
            """
              import java.security.AccessController;

              import javax.security.auth.Subject;

              class Test {
                  Subject find() {
                      return Subject.getSubject(AccessController.getContext());
                  }
              }
              """,
            """
              import javax.security.auth.Subject;

              class Test {
                  Subject find() {
                      return Subject.current();
                  }
              }
              """
          )
        );
    }
}
