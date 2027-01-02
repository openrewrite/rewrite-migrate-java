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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class IllegalArgumentExceptionToAlreadyConnectedExceptionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new IllegalArgumentExceptionToAlreadyConnectedException());
    }

    @DocumentExample
    @Test
    void catchException() {
        rewriteRun(
          //language=java
          java(
            """
              import java.nio.ByteBuffer;
              import java.net.SocketAddress;
              import java.nio.channels.DatagramChannel;

              class Test {
                  void sendDataCatch() {
                      try {
                          DatagramChannel channel = DatagramChannel.open();
                          channel.send(ByteBuffer.allocate(1024), new java.net.InetSocketAddress("localhost", 8080));
                      } catch (IllegalArgumentException e) {
                          System.out.println("Caught Exception");
                      }
                  }
              }
              """,
            """
              import java.nio.ByteBuffer;
              import java.nio.channels.AlreadyConnectedException;
              import java.net.SocketAddress;
              import java.nio.channels.DatagramChannel;

              class Test {
                  void sendDataCatch() {
                      try {
                          DatagramChannel channel = DatagramChannel.open();
                          channel.send(ByteBuffer.allocate(1024), new java.net.InetSocketAddress("localhost", 8080));
                      } catch (IllegalArgumentException | AlreadyConnectedException e) {
                          System.out.println("Caught Exception");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void rethrowException() {
        rewriteRun(
          //language=java
          java(
            """
              import java.nio.ByteBuffer;
              import java.net.SocketAddress;
              import java.nio.channels.DatagramChannel;

              class Test {
                  void sendDataRethrow() {
                      try {
                          DatagramChannel channel = DatagramChannel.open();
                          channel.send(ByteBuffer.allocate(1024), new java.net.InetSocketAddress("localhost", 8080));
                      } catch (IllegalArgumentException e) {
                          throw new IllegalArgumentException("DatagramChannel already connected to a different address");
                      }
                  }
              }
              """,
            """
              import java.nio.ByteBuffer;
              import java.nio.channels.AlreadyConnectedException;
              import java.net.SocketAddress;
              import java.nio.channels.DatagramChannel;

              class Test {
                  void sendDataRethrow() {
                      try {
                          DatagramChannel channel = DatagramChannel.open();
                          channel.send(ByteBuffer.allocate(1024), new java.net.InetSocketAddress("localhost", 8080));
                      } catch (IllegalArgumentException | AlreadyConnectedException e) {
                          throw new IllegalArgumentException("DatagramChannel already connected to a different address");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void retainOtherCaughtExceptions() {
        rewriteRun(
          //language=java
          java(
            """
              import java.io.IOException;
              import java.nio.ByteBuffer;
              import java.net.SocketAddress;
              import java.nio.channels.DatagramChannel;

              class Test {
                  void sendData() {
                      try {
                          DatagramChannel channel = DatagramChannel.open();
                          channel.send(ByteBuffer.allocate(1024), new java.net.InetSocketAddress("localhost", 8080));
                      } catch (IOException e) {
                          System.out.println("Caught Exception");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void retainIllegalArgumentExceptionWithoutChannelSend() {
        rewriteRun(
          //language=java
          java(
            """
              import java.nio.ByteBuffer;
              import java.net.SocketAddress;
              import java.nio.channels.DatagramChannel;

              public class Test {
                  public void sendData() {
                      try {
                          DatagramChannel channel = DatagramChannel.open();
                      } catch (IllegalArgumentException e) {
                          System.out.println("Caught Exception");
                      }
                  }
              }
              """
          )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
      "{ channel.send(buffer, address); } catch (IllegalArgumentException e) { handle(e); }",
      "{ channel.send(buffer, address); } catch (IllegalArgumentException e) { e = null; }",
      "{ channel.send(buffer, address); } catch (RuntimeException e) { }",
      "{ channel.send(buffer, address); } catch (IllegalArgumentException e) { } catch (AlreadyConnectedException e) { }",
      "{ } catch (IllegalArgumentException e) { channel.send(buffer, address); }",
      "{ channel.send(buffer, address); } catch (IllegalStateException e) { } catch (IllegalArgumentException e) { }"
    })
    void retainWhereBothCannotBeCaught(String code) {
        rewriteRun(
          //language=java
          java(
            """
              import java.net.SocketAddress;
              import java.nio.ByteBuffer;
              import java.nio.channels.*;

              class Test {
                  void test(DatagramChannel channel, ByteBuffer buffer, SocketAddress address) throws Exception {
                      try %s
                  }

                  void handle(IllegalArgumentException e) {
                  }

                  void log(Object... arguments) {
                  }
              }
              """.formatted(code)
          )
        );
    }

    @Test
    void useOfTheCaughtException() {
        rewriteRun(
          //language=java
          java(
            """
              import java.net.SocketAddress;
              import java.nio.ByteBuffer;
              import java.nio.channels.*;

              class Test {
                  void test(DatagramChannel channel, ByteBuffer buffer, SocketAddress address) throws Exception {
                      try { channel.send(buffer, address); } catch (IllegalArgumentException e) { log("failed", e); throw new IllegalStateException(e.getMessage() + e, e); }
                  }

                  void handle(IllegalArgumentException e) {
                  }

                  void log(Object... arguments) {
                  }
              }
              """,
            """
              import java.net.SocketAddress;
              import java.nio.ByteBuffer;
              import java.nio.channels.*;

              class Test {
                  void test(DatagramChannel channel, ByteBuffer buffer, SocketAddress address) throws Exception {
                      try { channel.send(buffer, address); } catch (IllegalArgumentException | AlreadyConnectedException e) { log("failed", e); throw new IllegalStateException(e.getMessage() + e, e); }
                  }

                  void handle(IllegalArgumentException e) {
                  }

                  void log(Object... arguments) {
                  }
              }
              """
          )
        );
    }
}
