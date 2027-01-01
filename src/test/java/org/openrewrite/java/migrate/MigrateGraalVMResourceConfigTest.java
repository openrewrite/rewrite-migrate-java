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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.json.Assertions.json;

class MigrateGraalVMResourceConfigTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateGraalVMResourceConfig());
    }

    @DocumentExample
    @Test
    void migrateSimpleResourceConfig() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": ".*\\\\.txt"},
                    {"pattern": "META-INF/.*"}
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"glob": "**/*.txt"},
                    {"glob": "META-INF/**"}
                  ]
              }
              """,
            spec -> spec.path("META-INF/native-image/resource-config.json")
          )
        );
    }

    @Test
    void migrateWithExcludes() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": ".*\\\\.properties"}
                  ],
                  "excludes": [
                    {"pattern": ".*\\\\.bak"}
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"glob": "**/*.properties"}
                  ],
                "resources": {
                  "includes": [],
                  "excludes": [
                    {"pattern": ".*\\\\.bak"}
                  ]
                }
              }
              """,
            spec -> spec.path("META-INF/native-image/com.example/myapp/resource-config.json")
          )
        );
    }

    @Test
    void migrateSingleLevelWildcard() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": "config/[^/]*\\\\.properties"}
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"glob": "config/*.properties"}
                  ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void migrateLiteralPath() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": "exact/path/to/file\\\\.txt"}
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"glob": "exact/path/to/file.txt"}
                  ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void migrateNestedPathWildcard() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": "[^/]*/[^/]*\\\\.xml"}
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"glob": "*/*.xml"}
                  ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void noChangeForNonResourceConfigFiles() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": ".*\\\\.txt"}
                  ]
                }
              }
              """,
            spec -> spec.path("some/other/config.json")
          )
        );
    }

    @Test
    void noChangeForAlreadyNewFormat() {
        rewriteRun(
          json(
            """
              {
                "globs": [
                  {"glob": "**/*.txt"}
                ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void handleEmptyIncludes() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": []
                }
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void preserveModuleField() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"module": "myModule", "pattern": ".*\\\\.txt"}
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"module": "myModule", "glob": "**/*.txt"}
                  ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void migrateMultiplePatterns() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": ".*\\\\.json"},
                    {"pattern": ".*\\\\.xml"},
                    {"pattern": "static/.*"},
                    {"pattern": "templates/[^/]*\\\\.html"}
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"glob": "**/*.json"},
                    {"glob": "**/*.xml"},
                    {"glob": "static/**"},
                    {"glob": "templates/*.html"}
                  ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void preserveOtherTopLevelFields() {
        rewriteRun(
          json(
            """
              {
                "bundles": [
                  {"name": "com.example.Messages"}
                ],
                "resources": {
                  "includes": [
                    {"pattern": ".*\\\\.properties"}
                  ]
                }
              }
              """,
            """
              {
                "bundles": [
                  {"name": "com.example.Messages"}
                ],
                "globs": [
                    {"glob": "**/*.properties"}
                  ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void keepUnconvertiblePatternsInResources() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": "a/.*"},
                    {"pattern": "b/(x|y)"}
                  ]
                }
              }
              """,
            """
              /*~~(Some patterns below could not be converted to globs. Rewrite the marked ones by hand.)~~>*/{
                "globs": [
                    {"glob": "a/**"}
                  ],
                "resources": {
                  "includes": [
                    /*~~(A glob can't express the alternatives in this pattern. Write one glob for each of them.)~~>*/{"pattern": "b/(x|y)"}
                  ]
                }
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void moveGlobsOutOfResources() {
        rewriteRun(
          json(
            """
              {
                "resources": [
                  {"glob": "**/*.txt"}
                ]
              }
              """,
            """
              {
                "globs": [
                  {"glob": "**/*.txt"}
                ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void keepListOfPatterns() {
        rewriteRun(
          json(
            """
              {
                "resources": [
                  {"pattern": "a/.*"}
                ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @ParameterizedTest
    @CsvSource(delimiter = ' ', value = {
      "\\\\Qapp/data.txt\\\\E app/data.txt",
      "\\\\Qa{b}.txt\\\\E a\\\\{b\\\\}.txt",
      "app/.*\\\\.txt app/**/*.txt",
      ".*-dev\\\\.yml **/*-dev.yml",
      "cost\\\\$\\\\+1 cost$+1",
      ".*/a **/a",
      "a/.*/b a/**/b",
      "[^/]+ *"
    })
    void convertPattern(String pattern, String glob) {
        rewriteRun(
          json(
            "{\"resources\": {\"includes\": [{\"pattern\": \"" + pattern + "\"}]}}",
            "{\"globs\": [{\"glob\": \"" + glob + "\"}]}",
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "a+", "a*", "app/.+", "(abc)", "app/a.*", ".*/.*", "a[0-9]", "a\\\\d", "a|b", "x{2}", "^a", "a?"
    })
    void markPatternWithoutGlob(String pattern) {
        rewriteRun(
          json(
            "{\"resources\": {\"includes\": [{\"pattern\": \"" + pattern + "\"}]}}",
            spec -> spec.path("resource-config.json")
              .after(actual -> assertThat(actual)
                .contains("{\"pattern\": \"" + pattern + "\"}", "by hand.")
                .doesNotContain("glob\"")
                .actual())
          )
        );
    }

    @Test
    void moduleOfPattern() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": "java.logging:\\\\Qsun/util/a.properties\\\\E"},
                    {
                      "condition": {"typeReachable": "a.B"},
                      "pattern": "lib:data/.*"
                    }
                  ]
                }
              }
              """,
            """
              {
                "globs": [
                    {"module": "java.logging", "glob": "sun/util/a.properties"},
                    {
                      "condition": {"typeReachable": "a.B"},
                      "module": "lib",
                      "glob": "data/**"
                    }
                  ]
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }

    @Test
    void onlyUnconvertiblePatterns() {
        rewriteRun(
          json(
            """
              {
                "resources": {
                  "includes": [
                    {"pattern": "b/(x|y)"}
                  ]
                }
              }
              """,
            """
              /*~~(Some patterns below could not be converted to globs. Rewrite the marked ones by hand.)~~>*/{
                "resources": {
                  "includes": [
                    /*~~(A glob can't express the alternatives in this pattern. Write one glob for each of them.)~~>*/{"pattern": "b/(x|y)"}
                  ]
                }
              }
              """,
            spec -> spec.path("resource-config.json")
          )
        );
    }
}
