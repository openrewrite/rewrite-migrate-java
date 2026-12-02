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
package org.openrewrite.java.migrate.jedis;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;

class UpgradeJedisTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.jedis.UpgradeJedis_8")
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "jedis-3.10", "commons-pool2-2.11"));
    }

    @DocumentExample
    @Test
    void upgradesMavenProject() {
        rewriteRun(
          mavenProject("app",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>redis.clients</groupId>
                            <artifactId>jedis</artifactId>
                            <version>3.10.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(actual -> assertThat(actual)
                .containsPattern("<artifactId>jedis</artifactId>\\s*<version>8\\.\\d+\\.\\d+</version>")
                .actual())
            ),
            srcMainJava(
              java(
                """
                  import redis.clients.jedis.Jedis;
                  import redis.clients.jedis.JedisPool;
                  import redis.clients.jedis.Tuple;

                  import java.util.Set;

                  class Leaderboard {
                      private final JedisPool pool = new JedisPool("redis-host");

                      int top() {
                          try (Jedis jedis = pool.getResource()) {
                              Set<Tuple> top = jedis.zrevrangeWithScores("board", 0, 9);
                              jedis.quit();
                              return top.size() + jedis.del("stale").intValue();
                          }
                      }
                  }
                  """,
                """
                  import redis.clients.jedis.Jedis;
                  import redis.clients.jedis.JedisPool;
                  import redis.clients.jedis.Protocol;
                  import redis.clients.jedis.resps.Tuple;

                  import java.util.List;

                  class Leaderboard {
                      private final JedisPool pool = new JedisPool("redis-host", Protocol.DEFAULT_PORT);

                      int top() {
                          try (Jedis jedis = pool.getResource()) {
                              List<Tuple> top = jedis.zrevrangeWithScores("board", 0, 9);
                              jedis.disconnect();
                              return top.size() + ((int) jedis.del("stale"));
                          }
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Test
    void upgradesManagedCommonsPool2ThatJedis8CannotUse() {
        rewriteRun(
          mavenProject("app",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencyManagement>
                        <dependencies>
                            <dependency>
                                <groupId>org.apache.commons</groupId>
                                <artifactId>commons-pool2</artifactId>
                                <version>2.9.0</version>
                            </dependency>
                        </dependencies>
                    </dependencyManagement>
                    <dependencies>
                        <dependency>
                            <groupId>redis.clients</groupId>
                            <artifactId>jedis</artifactId>
                            <version>3.10.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(actual -> assertThat(actual)
                .containsPattern("<artifactId>commons-pool2</artifactId>\\s*<version>2\\.13\\.\\d+</version>")
                .containsPattern("<artifactId>jedis</artifactId>\\s*<version>8\\.\\d+\\.\\d+</version>")
                .actual())
            )
          )
        );
    }

    @Test
    void doesNotPinCommonsPool2ThatJedisRaisesItself() {
        rewriteRun(
          mavenProject("app",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>redis.clients</groupId>
                            <artifactId>jedis</artifactId>
                            <version>3.6.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(actual -> assertThat(actual)
                .containsPattern("<artifactId>jedis</artifactId>\\s*<version>8\\.\\d+\\.\\d+</version>")
                .doesNotContain("commons-pool2")
                .actual())
            )
          )
        );
    }

    @Test
    void requiresTheJedisModuleByItsName() {
        rewriteRun(
          mavenProject("app",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>redis.clients</groupId>
                            <artifactId>jedis</artifactId>
                            <version>3.10.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(actual -> assertThat(actual)
                .containsPattern("<artifactId>jedis</artifactId>\\s*<version>8\\.\\d+\\.\\d+</version>")
                .actual())
            ),
            text(
              """
                module app {
                    requires jedis;
                    requires transitive jedisx;
                }
                """,
              """
                module app {
                    requires redis.clients.jedis;
                    requires transitive jedisx;
                }
                """,
              spec -> spec.path("src/main/java/module-info.java")
            )
          )
        );
    }

    @Test
    void leavesTheJedisOfALibraryAlone() {
        rewriteRun(
          mavenProject("search",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>search</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>com.redislabs</groupId>
                            <artifactId>jredisearch</artifactId>
                            <version>2.0.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            srcMainJava(
              java(
                """
                  import redis.clients.jedis.Jedis;

                  import java.util.Set;

                  class Index {
                      Set<String> members(Jedis jedis) {
                          return jedis.zrange("index", 0, -1);
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Test
    void leavesJedisThatAnImportedBomManagesAlone() {
        rewriteRun(
          mavenProject("app",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencyManagement>
                        <dependencies>
                            <dependency>
                                <groupId>org.springframework.boot</groupId>
                                <artifactId>spring-boot-dependencies</artifactId>
                                <version>2.7.18</version>
                                <type>pom</type>
                                <scope>import</scope>
                            </dependency>
                        </dependencies>
                    </dependencyManagement>
                    <dependencies>
                        <dependency>
                            <groupId>redis.clients</groupId>
                            <artifactId>jedis</artifactId>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            srcMainJava(
              java(
                """
                  import redis.clients.jedis.Jedis;

                  import java.util.Set;

                  class Index {
                      Set<String> members(Jedis jedis) {
                          return jedis.zrange("index", 0, -1);
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Test
    void upgradesJedisThatAnotherModuleDeclares() {
        rewriteRun(
          mavenProject("parent",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>parent</artifactId>
                    <version>1.0.0</version>
                    <packaging>pom</packaging>
                    <modules>
                        <module>core</module>
                        <module>app</module>
                    </modules>
                </project>
                """
            ),
            mavenProject("core",
              //language=xml
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                          <groupId>com.example</groupId>
                          <artifactId>parent</artifactId>
                          <version>1.0.0</version>
                      </parent>
                      <artifactId>core</artifactId>
                      <dependencies>
                          <dependency>
                              <groupId>redis.clients</groupId>
                              <artifactId>jedis</artifactId>
                              <version>3.10.0</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """,
                spec -> spec.after(actual -> assertThat(actual)
                  .containsPattern("<artifactId>jedis</artifactId>\\s*<version>8\\.\\d+\\.\\d+</version>")
                  .actual())
              )
            ),
            mavenProject("app",
              //language=xml
              pomXml(
                """
                  <project>
                      <modelVersion>4.0.0</modelVersion>
                      <parent>
                          <groupId>com.example</groupId>
                          <artifactId>parent</artifactId>
                          <version>1.0.0</version>
                      </parent>
                      <artifactId>app</artifactId>
                      <dependencies>
                          <dependency>
                              <groupId>com.example</groupId>
                              <artifactId>core</artifactId>
                              <version>1.0.0</version>
                          </dependency>
                      </dependencies>
                  </project>
                  """
              ),
              srcMainJava(
                java(
                  """
                    import redis.clients.jedis.Jedis;

                    import java.util.Set;

                    class Index {
                        int count(Jedis jedis) {
                            Set<String> members = jedis.zrange("index", 0, -1);
                            return members.size();
                        }
                    }
                    """,
                  """
                    import redis.clients.jedis.Jedis;

                    import java.util.List;

                    class Index {
                        int count(Jedis jedis) {
                            List<String> members = jedis.zrange("index", 0, -1);
                            return members.size();
                        }
                    }
                    """
                )
              )
            )
          )
        );
    }

    @Test
    void leavesSpringDataRedisAlone() {
        rewriteRun(
          mavenProject("app",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.springframework.data</groupId>
                            <artifactId>spring-data-redis</artifactId>
                            <version>2.7.18</version>
                        </dependency>
                        <dependency>
                            <groupId>redis.clients</groupId>
                            <artifactId>jedis</artifactId>
                            <version>3.10.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """
            ),
            srcMainJava(
              java(
                """
                  import redis.clients.jedis.Jedis;

                  class Cache {
                      long evict(Jedis jedis) {
                          return jedis.del("stale").longValue();
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Test
    void appliesOnlyLaterStepsToJedis4() {
        rewriteRun(
          mavenProject("app",
            //language=xml
            pomXml(
              """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>redis.clients</groupId>
                            <artifactId>jedis</artifactId>
                            <version>4.4.8</version>
                        </dependency>
                    </dependencies>
                </project>
                """,
              spec -> spec.after(actual -> assertThat(actual)
                .containsPattern("<artifactId>jedis</artifactId>\\s*<version>8\\.\\d+\\.\\d+</version>")
                .actual())
            ),
            srcMainJava(
              java(
                """
                  import redis.clients.jedis.Jedis;

                  class Cache {
                      long evict(Jedis jedis) {
                          return jedis.del("stale").longValue();
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Test
    void upgradesGradleProject() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          mavenProject("app",
            buildGradle(
              """
                plugins {
                    id 'java'
                }

                repositories {
                    mavenCentral()
                }

                dependencies {
                    implementation 'redis.clients:jedis:3.10.0'
                }
                """,
              spec -> spec.after(actual -> assertThat(actual)
                .containsPattern("redis\\.clients:jedis:8\\.\\d+\\.\\d+")
                .actual())
            ),
            srcMainJava(
              java(
                """
                  import redis.clients.jedis.BinaryJedis;

                  class Cache {
                      void evict(BinaryJedis jedis) {
                          jedis.del("stale".getBytes());
                      }
                  }
                  """,
                """
                  import redis.clients.jedis.Jedis;

                  class Cache {
                      void evict(Jedis jedis) {
                          jedis.del("stale".getBytes());
                      }
                  }
                  """
              )
            )
          )
        );
    }
}
