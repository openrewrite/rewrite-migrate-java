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
package org.openrewrite.java.migrate.guava;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.*;

class NoGuavaJava21Test implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipeFromResources("org.openrewrite.java.migrate.guava.NoGuava")
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"));
    }

    @DocumentExample
    @Test
    void preferMathClampForDouble() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import com.google.common.primitives.Doubles;

                class Test {
                    public double testMethod() {
                        return Doubles.constrainToRange(20D, 10D, 100D);
                    }
                }
                """,
              """
                class Test {
                    public double testMethod() {
                        return Math.clamp(20D, 10D, 100D);
                    }
                }
                """
            ),
            21)
        );
    }

    @Test
    void preferMathClampForLongs() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import com.google.common.primitives.Longs;

                class Test {
                    public long testMethod() {
                        return Longs.constrainToRange(20L, 10L, 100L);
                    }
                }
                """,
              """
                class Test {
                    public long testMethod() {
                        return Math.clamp(20L, 10L, 100L);
                    }
                }
                """
            ),
            21)
        );
    }

    @Test
    void clampKeepsTheResultType() {
        rewriteRun(
          version(
            //language=java
            java(
              """
                import com.google.common.primitives.Doubles;
                import com.google.common.primitives.Floats;
                import com.google.common.primitives.Longs;

                class Test {
                    long nanos(long seconds) {
                        return Longs.constrainToRange(seconds, 0, 3600) * 1_000_000_000;
                    }

                    Object boxed(long x, int a, short b) {
                        return Longs.constrainToRange(x, a + 1, b);
                    }

                    long hexadecimal(long x, Integer max) {
                        return Longs.constrainToRange(x, 0xFFFFFFFF, max);
                    }

                    long oneLongBound(long x, int min) {
                        return Longs.constrainToRange(x, min, 100L);
                    }

                    double half(int percent) {
                        return Doubles.constrainToRange(percent, 0, 100) / 8;
                    }

                    Object boxedFloat(long x) {
                        return Floats.constrainToRange(x, 0, 100);
                    }

                    Object unchanged(double x, Float y) {
                        return Doubles.constrainToRange(x, 0, 1) + Floats.constrainToRange(y, 0, 1);
                    }
                }
                """,
              """
                class Test {
                    long nanos(long seconds) {
                        return Math.clamp(seconds, (long) 0, 3600) * 1_000_000_000;
                    }

                    Object boxed(long x, int a, short b) {
                        return Math.clamp(x, (long) (a + 1), b);
                    }

                    long hexadecimal(long x, Integer max) {
                        return Math.clamp(x, (long) 0xFFFFFFFF, max);
                    }

                    long oneLongBound(long x, int min) {
                        return Math.clamp(x, min, 100L);
                    }

                    double half(int percent) {
                        return Math.clamp((double) percent, 0, 100) / 8;
                    }

                    Object boxedFloat(long x) {
                        return Math.clamp((float) x, 0, 100);
                    }

                    Object unchanged(double x, Float y) {
                        return Math.clamp(x, 0, 1) + Math.clamp(y, 0, 1);
                    }
                }
                """
            ),
            21)
        );
    }

    @Test
    void preferMathClampForFloats() {
        //language=java
        rewriteRun(
          version(
            java(
              """
                import com.google.common.primitives.Floats;

                class Test {
                    public float testMethod() {
                        return Floats.constrainToRange(20F, 10F, 100F);
                    }
                }
                """,
              """
                class Test {
                    public float testMethod() {
                        return Math.clamp(20F, 10F, 100F);
                    }
                }
                """
            ),
            21)
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/520")
    @Test
    void noGuavaImmutableOfException() {
        rewriteRun(
          //language=java
          java(
            """
              import com.google.common.collect.ImmutableSet;
              import com.google.common.collect.ImmutableMap;

              class A {
                  public Object getMap() {
                      return ImmutableMap.of("key", ImmutableSet.of("value1", "value2"));
                  }
              }
              """,
            """
              import com.google.common.collect.ImmutableSet;

              import java.util.Map;

              class A {
                  public Object getMap() {
                      return Map.of("key", ImmutableSet.of("value1", "value2"));
                  }
              }
              """,
            spec -> spec.markers(javaVersion(21))
          )
        );
    }
}
