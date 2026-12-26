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
import org.junit.jupiter.api.condition.EnabledForJreRange;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.junit.jupiter.api.condition.JRE.JAVA_21;
import static org.openrewrite.java.Assertions.java;

// Thread.countStackFrames() was removed from newer JDKs, which leaves the method invocation without a type to match
@EnabledForJreRange(max = JAVA_21)
class DeprecatedCountStackFramesMethodTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.DeprecatedCountStackFramesMethod");
    }

    @DocumentExample
    @Test
    void deprecatedCountStackFrameRemoveMethod() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.lang.Thread;

                                public class Test {
                                    public static void main(String args[]) {
                                        Thread t1,t2 = new Thread();
                                        t1.countStackFrames();
                                    }
                                }
                                """,
                        """
                                import java.lang.Thread;

                                public class Test {
                                    public static void main(String args[]) {
                                        Thread t1,t2 = new Thread();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void deprecatedCountStackFrameNoRemoval() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.lang.Thread;

                                public class Test {
                                    public static void main(String args[]) {
                                        Thread t1,t2 = new Thread();
                                       int i = t1.countStackFrames();
                                    }
                                }
                                """
                )
        );
    }
}
