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
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UseJavaUtilBase64Test implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UseJavaUtilBase64("test.sun.misc", false))
          .parser(JavaParser.fromJavaVersion()
            .logCompilationWarningsAndErrors(true)
            //language=java
            .dependsOn(
              """
                package test.sun.misc;

                import java.io.InputStream;
                import java.io.ByteArrayInputStream;
                import java.io.OutputStream;
                import java.io.ByteArrayOutputStream;
                import java.io.PrintStream;
                import java.io.IOException;
                import java.nio.ByteBuffer;

                @SuppressWarnings("RedundantThrows")
                class CharacterEncoder {
                    public void encode(InputStream inStream, OutputStream outStream) throws IOException {
                    }

                    public void encode(byte[] aBuffer, OutputStream aStream) throws IOException {
                    }

                    public String encode(byte[] aBuffer) {
                        return "";
                    }

                    public void encode(ByteBuffer aBuffer, OutputStream aStream) throws IOException {
                    }

                    public String encode(ByteBuffer aBuffer) {
                        return "";
                    }

                    public void encodeBuffer(InputStream inStream, OutputStream outStream) throws IOException {
                    }

                    public void encodeBuffer(byte[] aBuffer, OutputStream aStream) throws IOException {
                    }

                    public String encodeBuffer(byte[] aBuffer) {
                        return "";
                    }

                    public void encodeBuffer(ByteBuffer aBuffer, OutputStream aStream) throws IOException {
                    }

                    public String encodeBuffer(ByteBuffer aBuffer) {
                        return "";
                    }
                }
                """,
              """
                package test.sun.misc;

                import java.io.InputStream;
                import java.io.ByteArrayInputStream;
                import java.io.OutputStream;
                import java.io.ByteArrayOutputStream;
                import java.io.PrintStream;
                import java.io.IOException;
                import java.nio.ByteBuffer;

                @SuppressWarnings("RedundantThrows")
                class CharacterDecoder {
                    public void decode(InputStream inStream, OutputStream outStream) throws IOException {
                    }

                    public void decode(String inString, OutputStream outStream) throws IOException {
                    }

                    public void decodeBuffer(InputStream inStream, OutputStream outStream) throws IOException {
                    }

                    public void decodeBuffer(String inString, OutputStream outStream) throws IOException {
                    }

                    public byte[] decodeBuffer(String inString) throws IOException {
                        return new byte[0];
                    }

                    public byte[] decodeBuffer(InputStream inStream) throws IOException {
                        return new byte[0];
                    }
                }
                """,
              """
                package test.sun.misc;
                class BASE64Encoder extends CharacterEncoder {
                }
                """,
              """
                package test.sun.misc;
                class BASE64Decoder extends CharacterDecoder {
                }
                """
            )
          );
    }

    @DocumentExample
    @Test
    void encodeDecode() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Encoder;
              import test.sun.misc.BASE64Decoder;
              import java.io.IOException;

              class Test {
                  void test(byte[] bBytes) {
                      BASE64Encoder encoder = new BASE64Encoder();
                      String encoded = encoder.encode(bBytes);
                      encoded += encoder.encodeBuffer(bBytes);
                      try {
                          byte[] decoded = new BASE64Decoder().decodeBuffer(encoded);
                      } catch (IOException e) {
                          e.printStackTrace();
                      }
                  }
              }
              """,
            """
              package test.sun.misc;

              import java.util.Base64;

              class Test {
                  void test(byte[] bBytes) {
                      Base64.Encoder encoder = Base64.getEncoder();
                      String encoded = encoder.encodeToString(bBytes);
                      encoded += encoder.encodeToString(bBytes);
                      byte[] decoded = Base64.getDecoder().decode(encoded);
                  }
              }
              """
          )
        );
    }

    @Test
    void mime() {
        rewriteRun(
          spec ->
              spec.recipe(new UseJavaUtilBase64("test.sun.misc", true)),
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Encoder;
              import test.sun.misc.BASE64Decoder;
              import java.io.IOException;

              class Test {
                  void test(byte[] bBytes) {
                      BASE64Encoder encoder = new BASE64Encoder();
                      String encoded = encoder.encode(bBytes);
                      encoded += encoder.encodeBuffer(bBytes);
                      try {
                          byte[] decoded = new BASE64Decoder().decodeBuffer(encoded);
                      } catch (IOException e) {
                          e.printStackTrace();
                      }
                  }
              }
              """,
            """
              package test.sun.misc;

              import java.util.Base64;

              class Test {
                  void test(byte[] bBytes) {
                      Base64.Encoder encoder = Base64.getMimeEncoder();
                      String encoded = encoder.encodeToString(bBytes);
                      encoded += encoder.encodeToString(bBytes);
                      byte[] decoded = Base64.getMimeDecoder().decode(encoded);
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/212")
    @Test
    void otherBase64() {
        //language=java
        rewriteRun(
          java(
            """
              package test.sun.misc;

              public class App {
                  public static void main(String[] args) {
                      String encode = new BASE64Encoder().encode(new byte[16]);
                  }
              }

              class Base64 {
              }
              """,
            """
              /*~~(This file already has a different `Base64` class, so it was not migrated to `java.util.Base64`. Migrate it by hand.)~~>*/package test.sun.misc;

              public class App {
                  public static void main(String[] args) {
                      String encode = new BASE64Encoder().encode(new byte[16]);
                  }
              }

              class Base64 {
              }
              """
          )
        );
    }

    @Test
    void unsupportedLegacyOverloadsLeaveTheCompilationUnitAlone() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Decoder;
              import test.sun.misc.BASE64Encoder;
              import java.io.IOException;
              import java.io.InputStream;
              import java.io.OutputStream;
              import java.nio.ByteBuffer;

              class Test {
                  void encode(InputStream stream, OutputStream output, byte[] bytes, ByteBuffer buffer) throws IOException {
                      BASE64Encoder encoder = new BASE64Encoder();
                      encoder.encode(stream, output);
                      encoder.encode(bytes, output);
                      encoder.encode(buffer, output);
                      String encoded = encoder.encode(buffer);
                      encoder.encodeBuffer(stream, output);
                      encoder.encodeBuffer(bytes, output);
                      encoder.encodeBuffer(buffer, output);
                      encoded += encoder.encodeBuffer(buffer);
                  }

                  void decode(InputStream stream, OutputStream output, String text) throws IOException {
                      BASE64Decoder decoder = new BASE64Decoder();
                      decoder.decode(stream, output);
                      decoder.decode(text, output);
                      decoder.decodeBuffer(stream, output);
                      decoder.decodeBuffer(text, output);
                      byte[] first = decoder.decodeBuffer(stream);
                  }
              }
              """
          )
        );
    }

    @Test
    void oneUnsupportedOverloadSuppressesTheSupportedRewritesInTheSameFile() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Encoder;
              import java.io.IOException;
              import java.io.OutputStream;

              class Test {
                  void test(byte[] bBytes, OutputStream output) throws IOException {
                      BASE64Encoder encoder = new BASE64Encoder();
                      String encoded = encoder.encode(bBytes);
                      encoder.encodeBuffer(bBytes, output);
                  }
              }
              """
          )
        );
    }

    @Test
    void methodReferenceToLegacyCoderLeavesTheCompilationUnitAlone() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Encoder;
              import java.util.function.Function;

              class Test {
                  Function<byte[], String> test() {
                      BASE64Encoder encoder = new BASE64Encoder();
                      return encoder::encode;
                  }
              }
              """
          )
        );
    }

    @Test
    void receiverDeclaredAsLegacySupertypeLeavesTheCompilationUnitAlone() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Decoder;
              import test.sun.misc.BASE64Encoder;
              import test.sun.misc.CharacterDecoder;
              import test.sun.misc.CharacterEncoder;
              import java.io.IOException;

              class Test {
                  void test(byte[] bBytes, String text) throws IOException {
                      CharacterEncoder encoder = new BASE64Encoder();
                      String encoded = encoder.encode(bBytes);
                      encoded += encoder.encodeBuffer(bBytes);
                      CharacterDecoder decoder = new BASE64Decoder();
                      byte[] decoded = decoder.decodeBuffer(text);
                  }
              }
              """
          )
        );
    }

    @Test
    void subclassOfLegacyEncoderLeavesTheCompilationUnitAlone() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Encoder;

              class UrlSafeEncoder extends BASE64Encoder {
              }
              """
          )
        );
    }

    @Test
    void anonymousSubclassOfLegacyDecoderLeavesTheCompilationUnitAlone() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Decoder;

              class Test {
                  BASE64Decoder decoder = new BASE64Decoder() {
                  };
              }
              """
          )
        );
    }

    @Test
    void stillMigratesHelperMethodWithLegacyEncoderParameter() {
        rewriteRun(
          //language=java
          java(
            """
              package test.sun.misc;

              import test.sun.misc.BASE64Encoder;

              class Test {
                  String test(byte[] bBytes) {
                      return encode(new BASE64Encoder(), bBytes);
                  }

                  String encode(BASE64Encoder encoder, byte[] bBytes) {
                      return encoder.encode(bBytes);
                  }
              }
              """,
            """
              package test.sun.misc;

              import java.util.Base64;

              class Test {
                  String test(byte[] bBytes) {
                      return encode(Base64.getEncoder(), bBytes);
                  }

                  String encode(Base64.Encoder encoder, byte[] bBytes) {
                      return encoder.encodeToString(bBytes);
                  }
              }
              """
          )
        );
    }
}
