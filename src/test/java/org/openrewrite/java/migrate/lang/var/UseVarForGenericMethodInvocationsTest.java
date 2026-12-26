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
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.*;

class UseVarForGenericMethodInvocationsTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UseVarForGenericMethodInvocations())
                .allSources(s -> s.markers(javaVersion(10)));
    }

    @Nested
    class NotApplicable {
        @Test
        void forNonGenericMethod() {
            // this one is handled/covered by UseVarForObjects/Test#staticMethods
            //language=java
            rewriteRun(
                    version(
                            java("""
                                    package com.example.app;

                                    class A {
                                      static String myString(String ... values) {
                                          return String.join("",values);
                                      }
                                      void m() {
                                          String strs = myString();
                                      }
                                    }
                                    """),
                            10
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/1219")
        @Test
        void forUnqualifiedInvocationNeedingTypeWitness() {
            // `var contentTypes = <T>contentType(...)` would not parse; a type witness needs a receiver
            //language=java
            rewriteRun(
                    version(
                            java("""
                                    package com.example.app;

                                    import java.util.function.Predicate;

                                    class A {
                                      static <T> Predicate<T> contentType(String... types) {
                                          return null;
                                      }
                                      static <T> Predicate<T> binary() {
                                          final Predicate<T> contentTypes = contentType("application/octet-stream");
                                          return contentTypes;
                                      }
                                    }
                                    """),
                            10
                    )
            );
        }

        @Test
        void forDiamondArgumentWithOtherTypeArguments() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            import java.util.Collections;
                                            import java.util.IdentityHashMap;
                                            import java.util.Set;

                                            class A {
                                              void m() {
                                                  Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
                                              }
                                            }
                                            """
                            ),
                            10
                    )
            );
        }

        @Nested
        class NotSupportedByOpenRewrite {
            // this is possible because `myList()`s type is fixed to `List<String>` but it is not distinguishable from
            // a generic method with generic var args like `List.of()`
            @Test
            void withStaticMethods() {
                //language=java
                rewriteRun(
                        version(
                                java("""
                                        package com.example.app;

                                        import java.util.List;

                                        class A {
                                          static List<String> myList() {
                                              return List.of("one", "two");
                                          }
                                          void m() {
                                              List<String> strs = myList();
                                          }
                                        }
                                        """),
                                10
                        )
                );
            }

            @Test
            void withEmptyOnwNonStaticFactoryMethods() {
                // TODO: this could be `var strs = this.<String>myList();`
                //language=java
                rewriteRun(
                        version(
                                java("""
                                        package com.example.app;

                                        import java.util.List;

                                        class A {
                                          <T> List<T> myList(T ... values) {
                                              return List.of(values);
                                          }
                                          void m() {
                                              List<String> strs = myList();
                                          }
                                        }
                                        """),
                                10
                        )
                );
            }

            @Test
            void withEmptyOnwFactoryMethods() {
                // TODO: this could be `var strs = A.<String>myList();`
                //language=java
                rewriteRun(
                        version(
                                java("""
                                        package com.example.app;

                                        import java.util.List;

                                        class A {
                                          static <T> List<T> myList(T ... values) {
                                              return List.of(values);
                                          }
                                          void m() {
                                              List<String> strs = myList();
                                          }
                                        }
                                        """),
                                10
                        )
                );
            }

            @Test
            void declaredSupertypeWidensTypeArgument() {
                // Switching to var narrows List<I> to List<C>, which breaks
                // a later usage that requires the declared (super)type.
                //language=java
                rewriteRun(
                        version(
                                java(
                                        """
                                                  package com.example.app;

                                                  import java.util.List;

                                                  class A {
                                                    interface I {}
                                                    static class C implements I {}

                                                    void process(List<I> items) {}

                                                    void m() {
                                                        C c = new C();
                                                        List<I> items = List.of(c);
                                                        process(items);
                                                    }
                                                  }
                                                """),
                                10
                        )
                );
            }

            @Test
            void forEmptyJDKFactoryMethod() {
                // TODO: this could be `var strs = List.<String>of();`
                //language=java
                rewriteRun(
                        version(
                                java(
                                        """
                                                  package com.example.app;

                                                  import java.util.List;

                                                  class A {
                                                    void m() {
                                                        List<String> strs = List.of();
                                                    }
                                                  }
                                                """),
                                10
                        )
                );
            }
        }
    }

    @Nested
    class Applicable {
        @DocumentExample
        @Test
        void withJDKFactoryMethods() {
            //language=java
            rewriteRun(
                    version(
                            java("""
                                    package com.example.app;

                                    import java.util.List;

                                    class A {
                                      void m() {
                                          List<String> strs = List.of("one", "two");
                                      }
                                    }
                                    """, """
                                    package com.example.app;

                                    import java.util.List;

                                    class A {
                                      void m() {
                                          var strs = List.of("one", "two");
                                      }
                                    }
                                    """),
                            10
                    )
            );
        }

        @Test
        void withJDKFactoryMethodsAndBounds() {
            //language=java
            rewriteRun(
                    version(
                            java("""
                                    package com.example.app;

                                    import java.util.List;

                                    class A {
                                      void m() {
                                          List<? extends String> lst = List.of("Test");
                                      }
                                    }
                                    """, """
                                    package com.example.app;

                                    import java.util.List;

                                    class A {
                                      void m() {
                                          var lst = List.of("Test");
                                      }
                                    }
                                    """),
                            10
                    )
            );
        }

        @Test
        void withOwnFactoryMethods() {
            //language=java
            rewriteRun(
                    version(
                            java("""
                                    package com.example.app;

                                    import java.util.List;

                                    class A {
                                      static <T> List<T> myList(T ... values) {
                                          return List.of(values);
                                      }
                                      void m() {
                                          List<String> strs = myList("one", "two");
                                      }
                                    }
                                    """, """
                                    package com.example.app;

                                    import java.util.List;

                                    class A {
                                      static <T> List<T> myList(T ... values) {
                                          return List.of(values);
                                      }
                                      void m() {
                                          var strs = myList("one", "two");
                                      }
                                    }
                                    """),
                            10
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/862")
        @Test
        void nestedGenericsSimple() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            import java.util.ArrayList;
                                            import java.util.Collections;
                                            import java.util.List;

                                            class A {
                                              void dostuff() {
                                                  List<String> strs = Collections.synchronizedList(new ArrayList<>());
                                              }
                                            }
                                            """,
                                    """
                                            import java.util.ArrayList;
                                            import java.util.Collections;

                                            class A {
                                              void dostuff() {
                                                  var strs = Collections.synchronizedList(new ArrayList<String>());
                                              }
                                            }
                                            """
                            ),
                            10
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/868")
        @Test
        void applyVarAndAddExplicitTypeArgumentForNestedGenericFactoryMethod() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            class A<T> {
                                                void getX(final Root<T> root) {
                                                    Path<T> x = root.get("x");
                                                }
                                            }
                                            interface Root<X>{
                                                <Y> Path<Y> get(String var1);
                                            }
                                            interface Path<X> { }
                                            """,
                                    """
                                            class A<T> {
                                                void getX(final Root<T> root) {
                                                    var x = root.<T>get("x");
                                                }
                                            }
                                            interface Root<X>{
                                                <Y> Path<Y> get(String var1);
                                            }
                                            interface Path<X> { }
                                            """
                            ),
                            10
                    )
            );
        }

        @Test
        void nonParameterizedNewClassArgument() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            import java.util.Collections;
                                            import java.util.List;

                                            class A {
                                              void m() {
                                                  List<String> strs = Collections.singletonList(new String("test"));
                                              }
                                            }
                                            """,
                                    """
                                            import java.util.Collections;

                                            class A {
                                              void m() {
                                                  var strs = Collections.singletonList(new String("test"));
                                              }
                                            }
                                            """
                            ),
                            10
                    )
            );
        }

        @Test
        void fieldAccessNewClassArgument() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            import java.util.Collections;
                                            import java.util.List;

                                            class A {
                                              void m() {
                                                  List<java.lang.String> strs = Collections.singletonList(new java.lang.String("test"));
                                              }
                                            }
                                            """,
                                    """
                                            import java.util.Collections;

                                            class A {
                                              void m() {
                                                  var strs = Collections.singletonList(new java.lang.String("test"));
                                              }
                                            }
                                            """
                            ),
                            10
                    )
            );
        }

        @Test
        void parenthesizedMethodInvocationInitializer() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            import java.util.List;

                                            class A {
                                              void m() {
                                                  List<String> strs = (List.of("one", "two"));
                                              }
                                            }
                                            """,
                                    """
                                            import java.util.List;

                                            class A {
                                              void m() {
                                                  var strs = List.of("one", "two");
                                              }
                                            }
                                            """
                            ),
                            10
                    )
            );
        }

        @Test
        void wildcardTypeParameterNoExplicitTypeArgument() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            class A {
                                              void m(ClassLoader cl) throws Exception {
                                                  Class<?> recipeClass = cl.loadClass("java.lang.String");
                                              }
                                            }
                                            """,
                                    """
                                            class A {
                                              void m(ClassLoader cl) throws Exception {
                                                  var recipeClass = cl.loadClass("java.lang.String");
                                              }
                                            }
                                            """
                            ),
                            10
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/868")
        @Test
        void genericsCollectorsRegression() {
            //language=java
            rewriteRun(
                    version(
                            java(
                                    """
                                            import java.time.LocalDate;
                                            import java.util.ArrayList;
                                            import java.util.Set;
                                            import java.util.stream.Collectors;

                                            public class A {
                                                void getX() {
                                                    Set<String> strDates = new ArrayList<LocalDate>().stream()
                                                            .map(date -> date.toString()).collect(Collectors.toSet());
                                                }
                                            }
                                            """,
                                    """
                                            import java.time.LocalDate;
                                            import java.util.ArrayList;
                                            import java.util.stream.Collectors;

                                            public class A {
                                                void getX() {
                                                    var strDates = new ArrayList<LocalDate>().stream()
                                                            .map(date -> date.toString()).collect(Collectors.toSet());
                                                }
                                            }
                                            """
                            ),
                            10
                    )
            );
        }
    }
}
