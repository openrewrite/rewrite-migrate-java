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
package org.openrewrite.java.migrate.lang.var;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.staticanalysis.RemoveUnusedLocalVariables;
import org.openrewrite.test.RecipeSpec;

import static org.openrewrite.groovy.Assertions.groovy;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class UseVarForPrimitiveTest extends VarBaseTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UseVarForPrimitive())
                .allSources(s -> s.markers(javaVersion(10)));
    }

    @Nested
    class NotApplicable {
        @Test
        void forGroovyDef() {
            //language=groovy
            rewriteRun(
                    groovy(
                            """
                                    class A {
                                      void m() {
                                        def count = 1
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forShort() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          short mask = 0x7fff;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forByte() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          byte flags = 0;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forStringConcatenation() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          String s = "a" + "b";
                                      }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/1218")
        @Test
        void forCStyleArrayDeclarator() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          int address[] = new int[8];
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forStringMethodCall() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      String get() { return "hello"; }
                                      void m() {
                                          String s = get();
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void initializerOfDifferentPrimitiveType() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m(int i) {
                                          char c = 0;
                                          int fromChar = 'a';
                                          long widened = i;
                                          double fromFloat = 1.1f;
                                          float hex = 0x10;
                                          double octal = 010;
                                          float negativeOctal = -010;
                                          long signBitHex = 0xFFFFFFFF;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void charLoopCounterInitializedWithIntLiteral() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          for (char c = 0; c < Character.MAX_VALUE; c++) {
                                          }
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void boxedInitializer() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          int i = Integer.valueOf(1);
                                      }
                                    }
                                    """
                    )
            );
        }
    }

    @Nested
    class Applicable {

        @DocumentExample
        @Test
        void forChar() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          char ch = '\ufffd';
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var ch = '\ufffd';
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forBoolean() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          boolean b = true;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var b = true;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forDouble() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          double d = 2.0;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var d = 2.0;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forFloat() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          float f = 2.0;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var f = 2.0F;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forLong() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          long l = 2;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var l = 2L;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forDoubleWithTypNotation() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          double d = 2.0D;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var d = 2.0D;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forFloatWithTypNotation() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          float f = 2.0F;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var f = 2.0F;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forLongWithTypNotation() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          long l = 2L;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var l = 2L;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void withModifier() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    class A {
                                      void m() {
                                          final int i = 42;
                                      }
                                    }
                                    """,
                            """
                                    class A {
                                      void m() {
                                          final var i = 42;
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forString() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          String s = "hello";
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var s = "hello";
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void forStringWithFinal() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          final String s = "hello";
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          final var s = "hello";
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void keepVariableTypeOwnerSoReadsStillMatchDeclaration() {
            rewriteRun(
                    spec -> spec.recipes(new UseVarForPrimitive(), new RemoveUnusedLocalVariables(null, null, null)),
                    //language=java
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      byte[] m() {
                                          String s = "hello";
                                          return s.getBytes();
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      byte[] m() {
                                          var s = "hello";
                                          return s.getBytes();
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void longFromHexOrNegativeIntLiteral() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          long l = 0x1F;
                                          long negative = -1;
                                      }
                                    }
                                    """,
                            """
                                    package com.example.app;

                                    class A {
                                      void m() {
                                          var l = 0x1FL;
                                          var negative = -1L;
                                      }
                                    }
                                    """
                    )
            );
        }
    }
}
