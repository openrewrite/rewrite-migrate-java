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
package org.openrewrite.java.migrate.lombok;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.Recipe;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.migrate.lombok.log.UseLog;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import java.util.List;
import java.util.Map;

import static org.openrewrite.Tree.randomId;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.test.SourceSpecs.text;

class LombokAnnotationRecipeTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UseLombokGetter())
          .parser(JavaParser.fromJavaVersion().classpath("lombok"));
    }

    private static SourceSpecs config(String path, String content) {
        return text(content, spec -> spec.path(path));
    }

    private static SourceSpecs replaced() {
        return java(
          """
            class A {
                int foo = 9;
                int getFoo() { return foo; }
            }
            """,
          """
            import lombok.AccessLevel;
            import lombok.Getter;

            class A {
                @Getter(AccessLevel.PACKAGE)
                int foo = 9;
            }
            """,
          spec -> spec.path("app/src/main/java/A.java")
        );
    }

    private static SourceSpecs kept() {
        return java(
          """
            class A {
                int foo = 9;
                int getFoo() { return foo; }
            }
            """,
          spec -> spec.path("app/src/main/java/A.java")
        );
    }

    @DocumentExample
    @Test
    void replaceWhereConfigDoesNotApply() {
        rewriteRun(
          config("web/lombok.config", "lombok.accessors.fluent = true"),
          replaced(),
          java(
            """
              class B {
                  int foo = 9;
                  int getFoo() { return foo; }
              }
              """,
            spec -> spec.path("web/src/main/java/B.java")
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "lombok.accessors.fluent = true",
      "LOMBOK.Accessors.Fluent=TRUE",
      "lombok.accessors.prefix += f",
      "lombok.accessors.capitalization = beanspec",
      "lombok.accessors.makeFinal = true",
      "lombok.getter.noIsPrefix = true",
      "lombok.getter.flagUsage = error"
    })
    void keepGetterThatLombokGeneratesDifferently(String setting) {
        rewriteRun(
          config("lombok.config", setting),
          kept()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "lombok.accessors.fluent = false",
      "lombok.accessors.fluent = yes",
      "lombok.accessors.chain = true",
      "lombok.getter.flagUsage = warning",
      "lombok.setter.flagUsage = error",
      "lombok.accessors.fluent = true\nlombok.accessors.fluent = false",
      "lombok.accessors.fluent = true\nclear lombok.accessors.fluent"
    })
    void replaceGetterThatLombokGenerates(String setting) {
        rewriteRun(
          config("lombok.config", setting),
          replaced()
        );
    }

    @Test
    void nearestConfigHasTheLastWord() {
        rewriteRun(
          config("lombok.config", "lombok.accessors.fluent = true"),
          config("app/lombok.config", "lombok.accessors.fluent = false"),
          replaced()
        );
    }

    @Test
    void stopBubbling() {
        rewriteRun(
          config("lombok.config", "lombok.accessors.fluent = true"),
          config("app/lombok.config", "config.stopBubbling = true"),
          replaced()
        );
    }

    @Test
    void parentConfigApplies() {
        rewriteRun(
          config("lombok.config", "lombok.accessors.fluent = true"),
          config("app/lombok.config", "config.stopBubbling = false"),
          kept()
        );
    }

    @Test
    void parentConfigAppliesWhereValueIsInvalid() {
        rewriteRun(
          config("lombok.config", "lombok.accessors.capitalization = beanspec"),
          config("app/lombok.config", "lombok.accessors.capitalization = Basic"),
          kept()
        );
    }

    @Test
    void importedConfigApplies() {
        rewriteRun(
          config("shared/names.config", "lombok.accessors.fluent = true"),
          config("app/lombok.config", "# names\nimport ../shared/names.config\nconfig.stopBubbling = true"),
          kept()
        );
    }

    @Test
    void lastImportHasTheLastWord() {
        rewriteRun(
          config("a.config", "lombok.accessors.fluent = true"),
          config("b.config", "lombok.accessors.fluent = false"),
          config("lombok.config", "import a.config\nimport b.config"),
          replaced()
        );
    }

    @Test
    void settingHasTheLastWordOverImport() {
        rewriteRun(
          config("a.config", "lombok.accessors.fluent = false"),
          config("lombok.config", "import a.config\nlombok.accessors.fluent = true"),
          kept()
        );
    }

    @Test
    void importBelowSettingIsSkipped() {
        rewriteRun(
          config("lombok.config", "lombok.accessors.fluent = true"),
          config("app/a.config", "lombok.accessors.fluent = false"),
          config("app/lombok.config", "lombok.val.flagUsage = warning\nimport a.config"),
          kept()
        );
    }

    @Test
    void keepWhereImportedConfigIsNotAmongTheSources() {
        rewriteRun(
          config("lombok.config", "import ../names.config"),
          kept()
        );
    }

    @Test
    void importsThatFormCycle() {
        rewriteRun(
          config("a.config", "import lombok.config"),
          config("lombok.config", "import a.config"),
          replaced()
        );
    }

    @Test
    void keepGetterWithAnnotationThatLombokCopiesFromTheField() {
        rewriteRun(
          config("lombok.config", "lombok.copyableAnnotations += javax.annotation.processing.Generated"),
          java(
            """
              import javax.annotation.processing.Generated;

              class A {
                  @Generated("field")
                  int foo = 9;
                  @Generated("getter")
                  int getFoo() { return foo; }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "lombok.copyableAnnotations += javax.annotation.processing.Generated",
      "lombok.copyableAnnotations += java.lang.Override\nlombok.copyableAnnotations -= java.lang.Override"
    })
    void replaceGetterWhereLombokCopiesNoAnnotationOfTheFile(String setting) {
        rewriteRun(
          config("lombok.config", setting),
          replaced()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"lombok.accessors.chain = true", "lombok.accessors.fluent = true", "lombok.setter.flagUsage = error"})
    void keepSetterThatLombokGeneratesDifferently(String setting) {
        rewriteRun(
          spec -> spec.recipe(new UseLombokSetter()),
          config("lombok.config", setting),
          java(
            """
              class A {
                  int foo = 9;
                  void setFoo(int foo) { this.foo = foo; }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "lombok.log.fieldName = LOG",
      "lombok.log.fieldIsStatic = false",
      "lombok.log.flagUsage = error",
      "lombok.log.javaUtilLogging.flagUsage = error"
    })
    void keepLoggerThatLombokGeneratesDifferently(String setting) {
        rewriteRun(
          spec -> spec.recipe(new UseLog(null)),
          config("lombok.config", setting),
          java(
            """
              import java.util.logging.Logger;

              class A {
                  private static final Logger log = Logger.getLogger(A.class.getName());
              }
              """
          )
        );
    }

    @Test
    void keepConstructorsWhoseAnnotationsAreForbidden() {
        rewriteRun(
          spec -> spec.recipes(new Recipe[]{new UseNoArgsConstructor(), new UseAllArgsConstructor(), new UseRequiredArgsConstructor()}),
          config("lombok.config", "lombok.anyConstructor.flagUsage = error"),
          java(
            """
              class A {
                  final int a;
                  A(int a) { this.a = a; }
              }
              """
          ),
          java(
            """
              class B {
                  B() {}
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"Getter", "AccessLevel"})
    void keepWhereClassInheritsTypeThatHidesTheAnnotation(String memberType) {
        rewriteRun(
          java(
            """
              package a;
              public class Base {
                  public @interface %s {}
              }
              """.formatted(memberType)
          ),
          java("package a; public class Middle extends Base {}"),
          java(
            """
              import a.Middle;

              class A extends Middle {
                  int foo = 9;
                  int getFoo() { return foo; }
              }
              """
          ),
          java(
            """
              import a.Middle;

              class B {
                  Object o = new Middle() {
                      int foo = 9;
                      int getFoo() { return foo; }
                  };
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "class A { enum AccessLevel {} %s }",
      "class A { private enum AccessLevel {} static class B { %s } }",
      "class A { void m() { class AccessLevel {} class B { %s } } }",
      "class A<Getter> { %s }",
      "class A { %s } class Getter {}"
    })
    void keepWhereFileDeclaresTypeThatHidesTheAnnotation(String source) {
        rewriteRun(
          java(source.formatted("int foo = 9; int getFoo() { return foo; }"))
        );
    }

    @Test
    void keepWhereClassInheritsTypeFromDependency() {
        JavaSourceSet sourceSet = new JavaSourceSet(randomId(), "main",
          List.of(JavaType.ShallowClass.build("a.Base"), JavaType.ShallowClass.build("a.Base$Log")), Map.of());
        rewriteRun(
          spec -> spec
            .recipe(new UseLog(null))
            .parser(JavaParser.fromJavaVersion().dependsOn(
              """
                package a;
                public class Base {
                    public static class Log {}
                }
                """
            )),
          java(
            """
              import a.Base;
              import java.util.logging.Logger;

              class Outer extends Base {
                  static class A {
                      private static final Logger log = Logger.getLogger(A.class.getName());
                  }
              }
              """,
            spec -> spec.markers(sourceSet)
          )
        );
    }

    @Test
    void replaceWhereMemberTypeIsNotInherited() {
        rewriteRun(
          java(
            """
              package a;
              public class Base {
                  private @interface Getter {}
                  public static class AccessLevels {}
              }
              """
          ),
          java(
            """
              package a;
              class A extends Base {
                  int foo = 9;
                  public int getFoo() { return foo; }
              }
              """,
            """
              package a;

              import lombok.Getter;

              class A extends Base {
                  @Getter
                  int foo = 9;
              }
              """
          )
        );
    }
}
