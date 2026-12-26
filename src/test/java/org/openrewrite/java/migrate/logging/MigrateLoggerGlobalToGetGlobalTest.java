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
package org.openrewrite.java.migrate.logging;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

@SuppressWarnings("deprecation")
class MigrateLoggerGlobalToGetGlobalTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.logging.MigrateLoggerGlobalToGetGlobal");
    }

    @DocumentExample
    @Test
    void globalToGetGlobal() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.example;

                                import java.util.logging.Logger;

                                public class Test {
                                    public static void method() {
                                        Logger logger = Logger.global;
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.example;

                                import java.util.logging.Logger;

                                public class Test {
                                    public static void method() {
                                        Logger logger = Logger.getGlobal();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void fullyQualifiedGlobalToGetGlobal() {
        //language=java
        rewriteRun(
                java(
                        """
                                class Test {
                                    java.util.logging.Logger logger = java.util.logging.Logger.global;
                                }
                                """,
                        """
                                import java.util.logging.Logger;

                                class Test {
                                    Logger logger = Logger.getGlobal();
                                }
                                """
                )
        );
    }

    @Test
    void staticallyImportedGlobalToGetGlobal() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.logging.Logger;

                                import static java.util.logging.Logger.global;

                                class Test {
                                    Logger logger = global;
                                }
                                """,
                        """
                                import java.util.logging.Logger;

                                class Test {
                                    Logger logger = Logger.getGlobal();
                                }
                                """
                )
        );
    }
}
