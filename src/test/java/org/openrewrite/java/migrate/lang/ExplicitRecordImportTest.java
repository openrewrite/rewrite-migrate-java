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
package org.openrewrite.java.migrate.lang;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ExplicitRecordImportTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ExplicitRecordImport())
                // The recipe imports a same-package Record on purpose, so it is not read as java.lang.Record
                .recipeQualityValidation(RecipeQualityValidation.builder().removeUnusedImports(false).build())
                //language=java
                .parser(JavaParser.fromJavaVersion().dependsOn("""
                        package com.acme.music;
                        public class Record {
                            public String name;
                        }
                        """,
                        """
                                package com.acme.music;
                                import java.util.List;
                                public class RecordList {
                                    public List<Record> records;
                                }
                                """
                )
                );
    }

    @DocumentExample
    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/540")
    @Test
    void addImportFromSamePackage() {
        rewriteRun(
                //language=java
                java(
                        """
                                package com.acme.music;

                                class Test {
                                    Record record;
                                }
                                """,
                        """
                                package com.acme.music;

                                import com.acme.music.Record;

                                class Test {
                                    Record record;
                                }
                                """
                )
        );
    }

    @Test
    void genericUseOfRecordClass() {
        rewriteRun(
                //language=java
                java(
                        """
                                package com.acme.music;

                                import java.util.List;

                                class Test {
                                    List<Record> records;
                                }
                                """,
                        """
                                package com.acme.music;

                                import com.acme.music.Record;

                                import java.util.List;

                                class Test {
                                    List<Record> records;
                                }
                                """
                )
        );
    }


    @Test
    void documentChangeWhenFullyQualified() {
        rewriteRun(
                //language=java
                java(
                        """
                                package com.acme.music;

                                class Test {
                                    com.acme.music.Record record;
                                }
                                """,
                        // Perhaps undesired, but also unlikely, so not worth changing
                        """
                                package com.acme.music;

                                import com.acme.music.Record;

                                class Test {
                                    Record record;
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void noChangeIfUsingVar() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    package com.acme.music;

                                    import com.acme.music.RecordList;

                                    class Test {
                                        void test() {
                                            for (var record : new RecordList().records) {
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }


        @Test
        void noChangeIfAlreadyImported() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    package com.acme.music;

                                    import com.acme.music.Record;

                                    class Test {
                                        Record record;
                                    }
                                    """
                    )
            );
        }

        @Test
        void noImportAddedForJavaLangRecord() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    package foo.bar;

                                    class Test {
                                        Record record;
                                    }
                                    """
                    )
            );
        }
    }
}
