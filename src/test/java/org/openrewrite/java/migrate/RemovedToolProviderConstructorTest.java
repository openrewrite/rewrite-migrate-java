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
package org.openrewrite.java.migrate;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RemovedToolProviderConstructorTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResource("/META-INF/rewrite/java-version-17.yml", "org.openrewrite.java.migrate.RemovedToolProviderConstructor");
    }

    @DocumentExample
    @Test
    void moveToStaticTest() {
        rewriteRun(
                //language=java
                java(
                        """
                                import javax.tools.ToolProvider;
                                import javax.tools.JavaCompiler;
                                import javax.tools.DocumentationTool;
                                import java.lang.ClassLoader;

                                class RemovedToolProviderConstructorApp {
                                     void test() throws Exception {
                                         ToolProvider tp = null;
                                         JavaCompiler compiler = tp.getSystemJavaCompiler();
                                         DocumentationTool dT = tp.getSystemDocumentationTool();
                                         ClassLoader cl = tp.getSystemToolClassLoader();
                                         System.out.println(ToolProvider.getSystemJavaCompiler());
                                         tp.getSystemJavaCompiler().getSourceVersions();
                                     }
                                }
                                """,
                        """
                                import javax.tools.ToolProvider;
                                import javax.tools.JavaCompiler;
                                import javax.tools.DocumentationTool;
                                import java.lang.ClassLoader;

                                class RemovedToolProviderConstructorApp {
                                     void test() throws Exception {
                                         ToolProvider tp = null;
                                         JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
                                         DocumentationTool dT = ToolProvider.getSystemDocumentationTool();
                                         ClassLoader cl = ToolProvider.getSystemToolClassLoader();
                                         System.out.println(ToolProvider.getSystemJavaCompiler());
                                         ToolProvider.getSystemJavaCompiler().getSourceVersions();
                                     }
                                }
                                """
                )
        );
    }
}
