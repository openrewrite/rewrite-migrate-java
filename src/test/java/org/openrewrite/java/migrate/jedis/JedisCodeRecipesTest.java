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

import static org.openrewrite.java.Assertions.java;

class JedisCodeRecipesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
          .classpathFromResources(new InMemoryExecutionContext(), "jedis-3.10", "commons-pool2-2.11"));
    }

    @DocumentExample
    @Test
    void movedTypes() {
        rewriteRun(
          spec -> spec.recipeFromResources("org.openrewrite.java.migrate.jedis.JedisMovedTypes_4"),
          java(
            """
              import redis.clients.jedis.BinaryJedis;
              import redis.clients.jedis.HostAndPort;
              import redis.clients.jedis.ScanParams;
              import redis.clients.jedis.ScanResult;

              class A {
                  void scan(BinaryJedis jedis) {
                      ScanParams params = new ScanParams().match("user:*").count(100);
                      ScanResult<byte[]> result = jedis.scan(ScanParams.SCAN_POINTER_START.getBytes(), params);
                      HostAndPort hp = HostAndPort.parseString("localhost:6379");
                  }
              }
              """,
            """
              import redis.clients.jedis.HostAndPort;
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.params.ScanParams;
              import redis.clients.jedis.resps.ScanResult;

              class A {
                  void scan(Jedis jedis) {
                      ScanParams params = new ScanParams().match("user:*").count(100);
                      ScanResult<byte[]> result = jedis.scan(ScanParams.SCAN_POINTER_START.getBytes(), params);
                      HostAndPort hp = HostAndPort.from("localhost:6379");
                  }
              }
              """
          )
        );
    }

    @Test
    void connectionHostAndPort() {
        rewriteRun(
          spec -> spec.recipe(new JedisConnectionHostAndPort()),
          java(
            """
              import redis.clients.jedis.Client;
              import redis.clients.jedis.Jedis;

              class A {
                  String describe(Jedis jedis) {
                      Client client = jedis.getClient();
                      return jedis.getClient().getHost() + ":" + client.getPort();
                  }
              }
              """,
            """
              import redis.clients.jedis.Client;
              import redis.clients.jedis.Jedis;

              class A {
                  String describe(Jedis jedis) {
                      Client client = jedis.getClient();
                      return jedis.getClient().getHostAndPort().getHost() + ":" + client.getHostAndPort().getPort();
                  }
              }
              """
          )
        );
    }

    @Test
    void clusterNodesAsConnectionPools() {
        rewriteRun(
          spec -> spec.recipe(new JedisClusterNodesAsConnectionPools()),
          java(
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPool;

              import java.util.Iterator;
              import java.util.Map;

              class A {
                  long dbSize(JedisCluster cluster) {
                      long size = 0;
                      Map<String, JedisPool> nodes = cluster.getClusterNodes();
                      Iterator<Map.Entry<String, JedisPool>> it = nodes.entrySet().iterator();
                      while (it.hasNext()) {
                          Map.Entry<String, JedisPool> entry = it.next();
                          JedisPool pool = entry.getValue();
                          Jedis jedis = pool.getResource();
                          try {
                              size += jedis.dbSize();
                          } finally {
                              jedis.close();
                          }
                      }
                      return size;
                  }

                  void load(JedisCluster cluster, String script) {
                      for (Map.Entry<String, JedisPool> en : cluster.getClusterNodes().entrySet()) {
                          try (Jedis jedis = en.getValue().getResource()) {
                              jedis.scriptLoad(script);
                          }
                      }
                      for (JedisPool pool : cluster.getClusterNodes().values()) {
                          pool.getResource().ping();
                      }
                  }
              }
              """,
            """
              import redis.clients.jedis.ConnectionPool;
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisCluster;

              import java.util.Iterator;
              import java.util.Map;

              class A {
                  long dbSize(JedisCluster cluster) {
                      long size = 0;
                      Map<String, ConnectionPool> nodes = cluster.getClusterNodes();
                      Iterator<Map.Entry<String, ConnectionPool>> it = nodes.entrySet().iterator();
                      while (it.hasNext()) {
                          Map.Entry<String, ConnectionPool> entry = it.next();
                          ConnectionPool pool = entry.getValue();
                          Jedis jedis = new Jedis(pool.getResource());
                          try {
                              size += jedis.dbSize();
                          } finally {
                              jedis.close();
                          }
                      }
                      return size;
                  }

                  void load(JedisCluster cluster, String script) {
                      for (Map.Entry<String, ConnectionPool> en : cluster.getClusterNodes().entrySet()) {
                          try (Jedis jedis = new Jedis(en.getValue().getResource())) {
                              jedis.scriptLoad(script);
                          }
                      }
                      for (ConnectionPool pool : cluster.getClusterNodes().values()) {
                          new Jedis(pool.getResource()).ping();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void clusterNodesPassedToPrivateMethod() {
        rewriteRun(
          spec -> spec.recipe(new JedisClusterNodesAsConnectionPools()),
          java(
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPool;

              import java.util.Map;

              class A {
                  long dbSize(JedisCluster cluster) {
                      long size = 0;
                      for (Map.Entry<String, JedisPool> node : cluster.getClusterNodes().entrySet()) {
                          size += dbSize(node.getValue());
                      }
                      return size;
                  }

                  private long dbSize(JedisPool jedisPool) {
                      Jedis jedis = jedisPool.getResource();
                      try {
                          return jedis.dbSize();
                      } finally {
                          jedis.close();
                      }
                  }

                  private long sharedWithOtherPools(JedisPool jedisPool) {
                      return jedisPool.getNumActive();
                  }

                  long active(JedisCluster cluster, JedisPool standalone) {
                      return sharedWithOtherPools(cluster.getClusterNodes().get("a")) + sharedWithOtherPools(standalone);
                  }
              }
              """,
            """
              import redis.clients.jedis.ConnectionPool;
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPool;

              import java.util.Map;

              class A {
                  long dbSize(JedisCluster cluster) {
                      long size = 0;
                      for (Map.Entry<String, ConnectionPool> node : cluster.getClusterNodes().entrySet()) {
                          size += dbSize(node.getValue());
                      }
                      return size;
                  }

                  private long dbSize(ConnectionPool jedisPool) {
                      Jedis jedis = new Jedis(jedisPool.getResource());
                      try {
                          return jedis.dbSize();
                      } finally {
                          jedis.close();
                      }
                  }

                  private long sharedWithOtherPools(JedisPool jedisPool) {
                      return jedisPool.getNumActive();
                  }

                  long active(JedisCluster cluster, JedisPool standalone) {
                      return sharedWithOtherPools(cluster.getClusterNodes().get("a")) + sharedWithOtherPools(standalone);
                  }
              }
              """
          )
        );
    }

    @Test
    void clusterNodesWithRecursiveTypeVariables() {
        rewriteRun(
          spec -> spec.recipe(new JedisClusterNodesAsConnectionPools()),
          java(
            """
              import redis.clients.jedis.JedisCluster;

              import java.util.List;

              class A {
                  <T extends Comparable<T>> T first(JedisCluster cluster, List<T> items) {
                      T best = items.get(0);
                      return cluster.getClusterNodes().isEmpty() ? null : best;
                  }
              }
              """
          )
        );
    }

    @Test
    void clusterPoolConfig() {
        rewriteRun(
          spec -> spec.recipe(new JedisClusterPoolConfig()),
          java(
            """
              import redis.clients.jedis.HostAndPort;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPoolConfig;

              import java.util.Set;

              class A {
                  JedisCluster inline(Set<HostAndPort> nodes, String password) {
                      return new JedisCluster(nodes, 2000, 2000, 5, password, new JedisPoolConfig());
                  }

                  JedisCluster local(Set<HostAndPort> nodes) {
                      JedisPoolConfig config = new JedisPoolConfig();
                      config.setMaxTotal(16);
                      return new JedisCluster(nodes, 2000, config);
                  }

                  JedisCluster parameter(Set<HostAndPort> nodes, JedisPoolConfig poolConfig) {
                      return new JedisCluster(nodes, poolConfig);
                  }
              }
              """,
            """
              import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
              import redis.clients.jedis.ConnectionPoolConfig;
              import redis.clients.jedis.HostAndPort;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPoolConfig;

              import java.util.Set;

              class A {
                  JedisCluster inline(Set<HostAndPort> nodes, String password) {
                      return new JedisCluster(nodes, 2000, 2000, 5, password, new ConnectionPoolConfig());
                  }

                  JedisCluster local(Set<HostAndPort> nodes) {
                      ConnectionPoolConfig config = new ConnectionPoolConfig();
                      config.setMaxTotal(16);
                      return new JedisCluster(nodes, 2000, config);
                  }

                  JedisCluster parameter(Set<HostAndPort> nodes, JedisPoolConfig poolConfig) {
                      return new JedisCluster(nodes, (GenericObjectPoolConfig) poolConfig);
                  }
              }
              """
          )
        );
    }

    @Test
    void standalonePoolConfigUnchanged() {
        rewriteRun(
          spec -> spec.recipe(new JedisClusterPoolConfig()),
          java(
            """
              import redis.clients.jedis.HostAndPort;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPool;
              import redis.clients.jedis.JedisPoolConfig;

              import java.util.Set;

              class A {
                  JedisPool standalone(Set<HostAndPort> nodes) {
                      JedisPoolConfig config = new JedisPoolConfig();
                      new JedisCluster(nodes);
                      return new JedisPool(config, "localhost", 6379);
                  }
              }
              """
          )
        );
    }

    @Test
    void wildcardPoolConfigCastToRawType() {
        rewriteRun(
          spec -> spec.recipe(new JedisClusterPoolConfig())
            // Jedis 3.5 and earlier took the raw GenericObjectPoolConfig in these constructors
            .parser(JavaParser.fromJavaVersion()
              .classpathFromResources(new InMemoryExecutionContext(), "commons-pool2-2.11")
              .dependsOn(
                """
                  package redis.clients.jedis;
                  public class HostAndPort {
                  }
                  """,
                """
                  package redis.clients.jedis;
                  import java.util.Set;
                  import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
                  public class JedisCluster {
                      public JedisCluster(Set<HostAndPort> nodes, int connectionTimeout, int soTimeout, int maxAttempts,
                                          String password, GenericObjectPoolConfig poolConfig) {
                      }
                  }
                  """,
                """
                  package redis.clients.jedis;
                  import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
                  public class JedisPool {
                      public JedisPool(GenericObjectPoolConfig poolConfig, String host, int port, int timeout, String password) {
                      }
                  }
                  """
              )),
          java(
            """
              import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
              import redis.clients.jedis.HostAndPort;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPool;

              import java.util.Set;

              class A {
                  GenericObjectPoolConfig<?> poolConfig;

                  JedisCluster cluster(Set<HostAndPort> nodes) {
                      return new JedisCluster(nodes, 2000, 2000, 5, "secret", poolConfig);
                  }

                  JedisPool pool() {
                      return new JedisPool(poolConfig, "localhost", 6379, 2000, "secret");
                  }
              }
              """,
            """
              import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
              import redis.clients.jedis.HostAndPort;
              import redis.clients.jedis.JedisCluster;
              import redis.clients.jedis.JedisPool;

              import java.util.Set;

              class A {
                  GenericObjectPoolConfig<?> poolConfig;

                  JedisCluster cluster(Set<HostAndPort> nodes) {
                      return new JedisCluster(nodes, 2000, 2000, 5, "secret", (GenericObjectPoolConfig) poolConfig);
                  }

                  JedisPool pool() {
                      return new JedisPool((GenericObjectPoolConfig) poolConfig, "localhost", 6379, 2000, "secret");
                  }
              }
              """
          )
        );
    }

    @Test
    void hostConstructorsWithDefaultPort() {
        rewriteRun(
          spec -> spec.recipe(new JedisHostConstructorsWithDefaultPort()),
          java(
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisPool;
              import redis.clients.jedis.JedisPoolConfig;

              class A {
                  String redisHost;
                  String redisUri;

                  void connect(JedisPoolConfig config, String host) {
                      Jedis local = new Jedis("192.168.1.10");
                      Jedis uri = new Jedis("redis://localhost:6379/0");
                      Jedis named = new Jedis(redisHost);
                      Jedis unnamed = new Jedis(redisUri);
                      JedisPool pool = new JedisPool(config, host);
                      JedisPool fromUri = new JedisPool(redisUri);
                  }
              }
              """,
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisPool;
              import redis.clients.jedis.JedisPoolConfig;
              import redis.clients.jedis.Protocol;

              class A {
                  String redisHost;
                  String redisUri;

                  void connect(JedisPoolConfig config, String host) {
                      Jedis local = new Jedis("192.168.1.10", Protocol.DEFAULT_PORT);
                      Jedis uri = new Jedis("redis://localhost:6379/0");
                      Jedis named = new Jedis(redisHost, Protocol.DEFAULT_PORT);
                      Jedis unnamed = new Jedis(redisUri);
                      JedisPool pool = new JedisPool(config, host, Protocol.DEFAULT_PORT);
                      JedisPool fromUri = new JedisPool(redisUri);
                  }
              }
              """
          )
        );
    }

    @Test
    void sortedSetRangesAsList() {
        rewriteRun(
          spec -> spec.recipe(new JedisSortedSetRangesAsList()),
          java(
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.Tuple;

              import java.util.ArrayList;
              import java.util.List;
              import java.util.Set;

              class A {
                  Set<String> latest;

                  List<String> read(Jedis jedis) {
                      Set<String> members = jedis.zrange("board", 0, -1);
                      List<String> copy = new ArrayList<>();
                      for (String member : members) {
                          copy.add(member);
                      }
                      if (members.isEmpty()) {
                          return copy;
                      }
                      Set<Tuple> scored = jedis.zrangeWithScores("board", 0, 9);
                      keep(scored);
                      latest = jedis.zrevrange("board", 0, 9);
                      return new ArrayList<>(jedis.zrangeByScore("board", 0, 100));
                  }

                  Set<String> top(Jedis jedis) {
                      return jedis.zrevrange("board", 0, 2);
                  }

                  void keep(Set<Tuple> tuples) {
                  }
              }
              """,
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.Tuple;

              import java.util.ArrayList;
              import java.util.LinkedHashSet;
              import java.util.List;
              import java.util.Set;

              class A {
                  Set<String> latest;

                  List<String> read(Jedis jedis) {
                      List<String> members = jedis.zrange("board", 0, -1);
                      List<String> copy = new ArrayList<>();
                      for (String member : members) {
                          copy.add(member);
                      }
                      if (members.isEmpty()) {
                          return copy;
                      }
                      Set<Tuple> scored = new LinkedHashSet<>(jedis.zrangeWithScores("board", 0, 9));
                      keep(scored);
                      latest = new LinkedHashSet<>(jedis.zrevrange("board", 0, 9));
                      return new ArrayList<>(jedis.zrangeByScore("board", 0, 100));
                  }

                  Set<String> top(Jedis jedis) {
                      return new LinkedHashSet<>(jedis.zrevrange("board", 0, 2));
                  }

                  void keep(Set<Tuple> tuples) {
                  }
              }
              """
          )
        );
    }

    @Test
    void unboxedReplies() {
        rewriteRun(
          spec -> spec.recipe(new JedisUnboxedReplies()),
          java(
            """
              import redis.clients.jedis.Jedis;

              class A {
                  int read(Jedis jedis) {
                      Long removed = jedis.del("a");
                      long ttl = jedis.ttl("a").longValue();
                      boolean exists = jedis.exists("a").booleanValue();
                      String count = jedis.incr("hits").toString();
                      if (jedis.setnx("lock", "1") == null || jedis.hset("h", "f", "v").equals(1L)) {
                          return 0;
                      }
                      return jedis.llen("queue").intValue();
                  }
              }
              """,
            """
              import redis.clients.jedis.Jedis;

              class A {
                  int read(Jedis jedis) {
                      Long removed = jedis.del("a");
                      long ttl = jedis.ttl("a");
                      boolean exists = jedis.exists("a");
                      String count = String.valueOf(jedis.incr("hits"));
                      if (Long.valueOf(jedis.setnx("lock", "1")) == null || Long.valueOf(jedis.hset("h", "f", "v")).equals(1L)) {
                          return 0;
                      }
                      return (int) jedis.llen("queue");
                  }
              }
              """
          )
        );
    }

    @Test
    void configGetAsList() {
        rewriteRun(
          spec -> spec.recipe(new JedisConfigGetAsList()),
          java(
            """
              import redis.clients.jedis.Jedis;

              import java.util.List;

              class A {
                  String maxMemory(Jedis jedis, String entry) {
                      List<String> values = jedis.configGet(entry);
                      return values.get(1);
                  }
              }
              """,
            """
              import redis.clients.jedis.Jedis;

              import java.util.List;
              import java.util.stream.Collectors;
              import java.util.stream.Stream;

              class A {
                  String maxMemory(Jedis jedis, String entry) {
                      List<String> values = jedis.configGet(entry).entrySet().stream().flatMap(entry1 -> Stream.of(entry1.getKey(), entry1.getValue())).collect(Collectors.toList());
                      return values.get(1);
                  }
              }
              """
          )
        );
    }

    @Test
    void setbitWithBoolean() {
        rewriteRun(
          spec -> spec.recipe(new JedisSetbitWithBoolean()),
          java(
            """
              import redis.clients.jedis.Jedis;

              class A {
                  void mark(Jedis jedis, String bit, byte[] key, byte[] value) {
                      jedis.setbit("seen", 7, "1");
                      jedis.setbit("seen", 8, "0");
                      jedis.setbit("seen", 9, bit);
                      jedis.setbit(key, 10, value);
                      jedis.setbit("seen", 11, true);
                  }
              }
              """,
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.util.SafeEncoder;

              class A {
                  void mark(Jedis jedis, String bit, byte[] key, byte[] value) {
                      jedis.setbit("seen", 7, true);
                      jedis.setbit("seen", 8, false);
                      jedis.setbit("seen", 9, "1".equals(bit));
                      jedis.setbit(key, 10, "1".equals(SafeEncoder.encode(value)));
                      jedis.setbit("seen", 11, true);
                  }
              }
              """
          )
        );
    }

    @Test
    void poolAbstractToPool() {
        rewriteRun(
          spec -> spec.recipe(new JedisPoolAbstractToPool()),
          java(
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisPool;
              import redis.clients.jedis.JedisPoolAbstract;
              import redis.clients.jedis.JedisSentinelPool;

              import java.util.Set;

              class A {
                  private static JedisPoolAbstract jedisPool;

                  static JedisPoolAbstract create(boolean sentinel, Set<String> sentinels) {
                      jedisPool = sentinel ? new JedisSentinelPool("master", sentinels) : new JedisPool("localhost", 6379);
                      return jedisPool;
                  }

                  static Jedis resource() {
                      return jedisPool.getResource();
                  }
              }
              """,
            """
              import redis.clients.jedis.Jedis;
              import redis.clients.jedis.JedisPool;
              import redis.clients.jedis.JedisSentinelPool;
              import redis.clients.jedis.util.Pool;

              import java.util.Set;

              class A {
                  private static Pool<Jedis> jedisPool;

                  static Pool<Jedis> create(boolean sentinel, Set<String> sentinels) {
                      jedisPool = sentinel ? new JedisSentinelPool("master", sentinels) : new JedisPool("localhost", 6379);
                      return jedisPool;
                  }

                  static Jedis resource() {
                      return jedisPool.getResource();
                  }
              }
              """
          )
        );
    }

    @Test
    void quitToDisconnect() {
        rewriteRun(
          spec -> spec.recipe(new JedisQuitToDisconnect()),
          java(
            """
              import redis.clients.jedis.Jedis;

              class A {
                  void close(Jedis jedis) {
                      jedis.quit();
                  }

                  String reply(Jedis jedis) {
                      return jedis.quit();
                  }
              }
              """,
            """
              import redis.clients.jedis.Jedis;

              class A {
                  void close(Jedis jedis) {
                      jedis.disconnect();
                  }

                  String reply(Jedis jedis) {
                      return jedis.quit();
                  }
              }
              """
          )
        );
    }

    private static final String[] MOCKITO = {
      """
        package org.mockito;
        public class ArgumentMatchers {
            public static <T> T any(Class<T> type) { return null; }
            public static int anyInt() { return 0; }
            public static long anyLong() { return 0; }
            public static String anyString() { return ""; }
            public static int eq(int value) { return 0; }
            public static long eq(long value) { return 0; }
            public static <T> T eq(T value) { return null; }
        }
        """,
      """
        package org.mockito;
        public class Mockito extends ArgumentMatchers {
            public static <T> T verify(T mock) { return mock; }
            public static <T> org.mockito.stubbing.OngoingStubbing<T> when(T methodCall) { return null; }
        }
        """,
      """
        package org.mockito.stubbing;
        public interface OngoingStubbing<T> {
            OngoingStubbing<T> thenReturn(T value);
        }
        """
    };

    @Test
    void longSecondsMatchers() {
        rewriteRun(
          spec -> spec.recipe(new JedisLongSecondsMatchers())
            .parser(JavaParser.fromJavaVersion()
              .classpathFromResources(new InMemoryExecutionContext(), "jedis-3.10", "commons-pool2-2.11")
              .dependsOn(MOCKITO)),
          java(
            """
              import redis.clients.jedis.JedisCluster;

              import static org.mockito.ArgumentMatchers.any;
              import static org.mockito.ArgumentMatchers.anyInt;
              import static org.mockito.ArgumentMatchers.anyString;
              import static org.mockito.ArgumentMatchers.eq;
              import static org.mockito.Mockito.verify;

              class A {
                  void verifyExpiry(JedisCluster cluster, int ttl) {
                      verify(cluster).expire(any(byte[].class), anyInt());
                      verify(cluster).setex(eq("key"), eq(60), anyString());
                      verify(cluster).setex(eq("key"), eq(ttl * 2), anyString());
                      verify(cluster).restore(eq("key"), eq(ttl), any(byte[].class));
                      verify(cluster).expire(any(byte[].class), any(int.class));
                      verify(cluster).expire(anyString(), any(Integer.class));
                      verify(cluster).expire("key", 60);
                  }
              }
              """,
            """
              import redis.clients.jedis.JedisCluster;

              import static org.mockito.ArgumentMatchers.any;
              import static org.mockito.ArgumentMatchers.anyLong;
              import static org.mockito.ArgumentMatchers.anyString;
              import static org.mockito.ArgumentMatchers.eq;
              import static org.mockito.Mockito.verify;

              class A {
                  void verifyExpiry(JedisCluster cluster, int ttl) {
                      verify(cluster).expire(any(byte[].class), anyLong());
                      verify(cluster).setex(eq("key"), eq(60L), anyString());
                      verify(cluster).setex(eq("key"), eq((long) (ttl * 2)), anyString());
                      verify(cluster).restore(eq("key"), eq((long) ttl), any(byte[].class));
                      verify(cluster).expire(any(byte[].class), any(long.class));
                      verify(cluster).expire(anyString(), any(Long.class));
                      verify(cluster).expire("key", 60);
                  }
              }
              """
          )
        );
    }

    @Test
    void longSecondsMatchersWithStarImportAndOtherIntMatchers() {
        rewriteRun(
          spec -> spec.recipe(new JedisLongSecondsMatchers())
            .parser(JavaParser.fromJavaVersion()
              .classpathFromResources(new InMemoryExecutionContext(), "jedis-3.10", "commons-pool2-2.11")
              .dependsOn(MOCKITO)),
          java(
            """
              import org.mockito.Mockito;
              import redis.clients.jedis.Jedis;

              import java.util.List;

              import static org.mockito.ArgumentMatchers.anyInt;
              import static org.mockito.Mockito.*;

              class A {
                  void stub(Jedis jedis, List<String> list) {
                      when(jedis.setex(anyString(), anyInt(), anyString())).thenReturn("OK");
                      when(jedis.expire(anyString(), Mockito.anyInt())).thenReturn(1L);
                      when(list.get(anyInt())).thenReturn("a");
                  }
              }
              """,
            """
              import org.mockito.Mockito;
              import redis.clients.jedis.Jedis;

              import java.util.List;

              import static org.mockito.ArgumentMatchers.anyInt;
              import static org.mockito.ArgumentMatchers.anyLong;
              import static org.mockito.Mockito.*;

              class A {
                  void stub(Jedis jedis, List<String> list) {
                      when(jedis.setex(anyString(), anyLong(), anyString())).thenReturn("OK");
                      when(jedis.expire(anyString(), Mockito.anyLong())).thenReturn(1L);
                      when(list.get(anyInt())).thenReturn("a");
                  }
              }
              """
          )
        );
    }
}
