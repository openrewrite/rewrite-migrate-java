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
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;

class JavaBestPracticesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.JavaBestPractices");
    }

    @DocumentExample
    @Test
    void updateCompilerVersion() {
        rewriteRun(
                mavenProject("project",
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>17</maven.compiler.release>
                                            </properties>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <groupId>com.mycompany.app</groupId>
                                            <artifactId>my-app</artifactId>
                                            <version>1</version>
                                            <properties>
                                                <maven.compiler.release>25</maven.compiler.release>
                                            </properties>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void keepExplicitPrimitiveAndStringTypes() {
        rewriteRun(
                //language=java
                java(
                        """
                                class A {
                                    int length(int n) {
                                        int factor = 2;
                                        String unit = "px";
                                        return (n * factor + unit).length();
                                    }
                                }
                                """,
                        spec -> spec.markers(javaVersion(25))
                )
        );
    }
}
