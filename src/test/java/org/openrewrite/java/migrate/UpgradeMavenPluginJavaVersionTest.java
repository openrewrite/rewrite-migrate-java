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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.maven.Assertions.pomXml;

class UpgradeMavenPluginJavaVersionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeMavenPluginJavaVersion(25));
    }

    @DocumentExample
    @Test
    void enforcerAndToolchains() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <executions>
                                                    <execution>
                                                        <id>enforce-java</id>
                                                        <goals>
                                                            <goal>enforce</goal>
                                                        </goals>
                                                        <configuration>
                                                            <rules>
                                                                <requireJavaVersion>
                                                                    <version>[17,)</version>
                                                                    <message>This project requires Java 17+. Use .\\\\mvn17.cmd on Windows.</message>
                                                                </requireJavaVersion>
                                                            </rules>
                                                        </configuration>
                                                    </execution>
                                                </executions>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-toolchains-plugin</artifactId>
                                                <version>3.2.0</version>
                                                <configuration>
                                                    <toolchains>
                                                        <jdk>
                                                            <version>17</version>
                                                        </jdk>
                                                    </toolchains>
                                                </configuration>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-compiler-plugin</artifactId>
                                                <version>3.14.0</version>
                                                <configuration>
                                                    <release>25</release>
                                                    <jdkToolchain>
                                                        <version>17</version>
                                                    </jdkToolchain>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <executions>
                                                    <execution>
                                                        <id>enforce-java</id>
                                                        <goals>
                                                            <goal>enforce</goal>
                                                        </goals>
                                                        <configuration>
                                                            <rules>
                                                                <requireJavaVersion>
                                                                    <version>[25,)</version>
                                                                    <message>This project requires Java 25+. Use .\\\\mvn17.cmd on Windows.</message>
                                                                </requireJavaVersion>
                                                            </rules>
                                                        </configuration>
                                                    </execution>
                                                </executions>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-toolchains-plugin</artifactId>
                                                <version>3.2.0</version>
                                                <configuration>
                                                    <toolchains>
                                                        <jdk>
                                                            <version>25</version>
                                                        </jdk>
                                                    </toolchains>
                                                </configuration>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-compiler-plugin</artifactId>
                                                <version>3.14.0</version>
                                                <configuration>
                                                    <release>25</release>
                                                    <jdkToolchain>
                                                        <version>25</version>
                                                    </jdkToolchain>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @Test
    void jdkToolchainOfAnyPluginAndItsExecutions() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <pluginManagement>
                                            <plugins>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-surefire-plugin</artifactId>
                                                    <version>3.5.2</version>
                                                    <configuration>
                                                        <jdkToolchain>
                                                            <version>[11,12)</version>
                                                            <vendor>temurin</vendor>
                                                        </jdkToolchain>
                                                    </configuration>
                                                </plugin>
                                            </plugins>
                                        </pluginManagement>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-javadoc-plugin</artifactId>
                                                <version>3.11.2</version>
                                                <executions>
                                                    <execution>
                                                        <id>attach-javadocs</id>
                                                        <goals>
                                                            <goal>jar</goal>
                                                        </goals>
                                                        <configuration>
                                                            <jdkToolchain>
                                                                <version>1.8</version>
                                                            </jdkToolchain>
                                                        </configuration>
                                                    </execution>
                                                </executions>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <pluginManagement>
                                            <plugins>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-surefire-plugin</artifactId>
                                                    <version>3.5.2</version>
                                                    <configuration>
                                                        <jdkToolchain>
                                                            <version>[25,26)</version>
                                                            <vendor>temurin</vendor>
                                                        </jdkToolchain>
                                                    </configuration>
                                                </plugin>
                                            </plugins>
                                        </pluginManagement>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-javadoc-plugin</artifactId>
                                                <version>3.11.2</version>
                                                <executions>
                                                    <execution>
                                                        <id>attach-javadocs</id>
                                                        <goals>
                                                            <goal>jar</goal>
                                                        </goals>
                                                        <configuration>
                                                            <jdkToolchain>
                                                                <version>25</version>
                                                            </jdkToolchain>
                                                        </configuration>
                                                    </execution>
                                                </executions>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @Test
    void propertyTheRequirementRefersTo() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <properties>
                                        <enforcer.java>11</enforcer.java>
                                        <toolchain.jdk>17</toolchain.jdk>
                                        <unrelated>17</unrelated>
                                        <surefire.jdk>11</surefire.jdk>
                                    </properties>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <version>[${enforcer.java}.0,)</version>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <version>3.5.2</version>
                                                <configuration>
                                                    <jdkToolchain>
                                                        <version>[${surefire.jdk},12)</version>
                                                    </jdkToolchain>
                                                </configuration>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-toolchains-plugin</artifactId>
                                                <version>3.2.0</version>
                                                <configuration>
                                                    <toolchains>
                                                        <jdk>
                                                            <version>${toolchain.jdk}</version>
                                                        </jdk>
                                                    </toolchains>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <properties>
                                        <enforcer.java>25</enforcer.java>
                                        <toolchain.jdk>25</toolchain.jdk>
                                        <unrelated>17</unrelated>
                                        <surefire.jdk>11</surefire.jdk>
                                    </properties>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <version>[${enforcer.java}.0,)</version>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <version>3.5.2</version>
                                                <configuration>
                                                    <jdkToolchain>
                                                        <version>[${surefire.jdk},12)</version>
                                                    </jdkToolchain>
                                                </configuration>
                                            </plugin>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-toolchains-plugin</artifactId>
                                                <version>3.2.0</version>
                                                <configuration>
                                                    <toolchains>
                                                        <jdk>
                                                            <version>${toolchain.jdk}</version>
                                                        </jdk>
                                                    </toolchains>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @Test
    void enforcerMessageNamingJavaOneDotEight() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <message>Build with JDK 1.8 or later; 8 cores recommended.</message>
                                                            <version>1.8</version>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <message>Build with JDK 25 or later; 8 cores recommended.</message>
                                                            <version>25</version>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @Test
    void enforcerMessageOfAPropertyRequirement() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <properties>
                                        <jdk>17</jdk>
                                    </properties>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <version>[${jdk},)</version>
                                                            <message>This project requires Java 17+.</message>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <properties>
                                        <jdk>25</jdk>
                                    </properties>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <version>[${jdk},)</version>
                                                            <message>This project requires Java 25+.</message>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @Test
    void enforcerMessageOfAProfilePropertyRequirement() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <profiles>
                                        <profile>
                                            <id>strict</id>
                                            <properties>
                                                <jdk>17</jdk>
                                            </properties>
                                            <build>
                                                <plugins>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-enforcer-plugin</artifactId>
                                                        <version>3.5.0</version>
                                                        <configuration>
                                                            <rules>
                                                                <requireJavaVersion>
                                                                    <version>[${jdk},)</version>
                                                                    <message>This project requires Java 17+.</message>
                                                                </requireJavaVersion>
                                                            </rules>
                                                        </configuration>
                                                    </plugin>
                                                </plugins>
                                            </build>
                                        </profile>
                                    </profiles>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <profiles>
                                        <profile>
                                            <id>strict</id>
                                            <properties>
                                                <jdk>25</jdk>
                                            </properties>
                                            <build>
                                                <plugins>
                                                    <plugin>
                                                        <groupId>org.apache.maven.plugins</groupId>
                                                        <artifactId>maven-enforcer-plugin</artifactId>
                                                        <version>3.5.0</version>
                                                        <configuration>
                                                            <rules>
                                                                <requireJavaVersion>
                                                                    <version>[${jdk},)</version>
                                                                    <message>This project requires Java 25+.</message>
                                                                </requireJavaVersion>
                                                            </rules>
                                                        </configuration>
                                                    </plugin>
                                                </plugins>
                                            </build>
                                        </profile>
                                    </profiles>
                                </project>
                                """
                )
        );
    }

    @CsvSource(delimiter = '|', textBlock = """
            JHipster supports JDK 8 to 12. | [1.8,13) | [25,26) | JHipster supports JDK 8 to 12.
            Benchmark is currently written to support Java 7 and 8. | [1.7,9) | [25,26) | Benchmark is currently written to support Java 7 and 8.
            Release on JDK 17, 18 or 19 | [17,20) | [25,26) | Release on JDK 17, 18 or 19
            Build src/main/java21 with JDK 21 or newer | [21,) | [25,) | Build src/main/java21 with JDK 25 or newer
            You need JDK8 or lower | [1.8,1.9) | [25,26) | You need JDK8 or lower
            Java 8 (Update 151) or above is required | [1.8,) | [25,) | Java 8 (Update 151) or above is required
            """)
    @ParameterizedTest
    void enforcerMessageNamingSeveralVersionsOrAPath(String message, String before, String after, String expectedMessage) {
        //language=xml
        var pom = """
                    <project>
                        <groupId>org.example</groupId>
                        <artifactId>demo</artifactId>
                        <version>1.0.0</version>
                        <build>
                            <plugins>
                                <plugin>
                                    <groupId>org.apache.maven.plugins</groupId>
                                    <artifactId>maven-enforcer-plugin</artifactId>
                                    <version>3.5.0</version>
                                    <configuration>
                                        <rules>
                                            <requireJavaVersion>
                                                <version>%s</version>
                                                <message>%s</message>
                                            </requireJavaVersion>
                                        </rules>
                                    </configuration>
                                </plugin>
                            </plugins>
                        </build>
                    </project>
                """;
        rewriteRun(
                pomXml(pom.formatted(before, message), pom.formatted(after, expectedMessage))
        );
    }

    @Test
    void selectJdkToolchainVersion() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-toolchains-plugin</artifactId>
                                                <version>3.2.0</version>
                                                <executions>
                                                    <execution>
                                                        <goals>
                                                            <goal>select-jdk-toolchain</goal>
                                                        </goals>
                                                    </execution>
                                                </executions>
                                                <configuration>
                                                    <version>17</version>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        //language=xml
                        """
                                <project>
                                    <groupId>org.example</groupId>
                                    <artifactId>demo</artifactId>
                                    <version>1.0.0</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-toolchains-plugin</artifactId>
                                                <version>3.2.0</version>
                                                <executions>
                                                    <execution>
                                                        <goals>
                                                            <goal>select-jdk-toolchain</goal>
                                                        </goals>
                                                    </execution>
                                                </executions>
                                                <configuration>
                                                    <version>25</version>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void alreadyNewerOrNotOurs() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <groupId>org.example</groupId>
                                        <artifactId>demo</artifactId>
                                        <version>1.0.0</version>
                                        <build>
                                            <plugins>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-enforcer-plugin</artifactId>
                                                    <version>3.5.0</version>
                                                    <configuration>
                                                        <rules>
                                                            <requireJavaVersion>
                                                                <version>[26,)</version>
                                                                <message>This project requires Java 26+.</message>
                                                            </requireJavaVersion>
                                                            <requireMavenVersion>
                                                                <version>3.9</version>
                                                            </requireMavenVersion>
                                                        </rules>
                                                    </configuration>
                                                </plugin>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-toolchains-plugin</artifactId>
                                                    <version>3.2.0</version>
                                                    <configuration>
                                                        <toolchains>
                                                            <jdk>
                                                                <version>25</version>
                                                            </jdk>
                                                            <protobuf>
                                                                <version>3</version>
                                                            </protobuf>
                                                        </toolchains>
                                                    </configuration>
                                                </plugin>
                                                <plugin>
                                                    <groupId>org.example</groupId>
                                                    <artifactId>other-maven-plugin</artifactId>
                                                    <version>17</version>
                                                    <configuration>
                                                        <jdk>
                                                            <version>17</version>
                                                        </jdk>
                                                    </configuration>
                                                </plugin>
                                            </plugins>
                                        </build>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void toolchainOfAMultiReleaseLayer() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <groupId>org.example</groupId>
                                        <artifactId>demo</artifactId>
                                        <version>1.0.0</version>
                                        <build>
                                            <plugins>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-compiler-plugin</artifactId>
                                                    <version>3.14.0</version>
                                                    <executions>
                                                        <execution>
                                                            <id>java9</id>
                                                            <goals>
                                                                <goal>compile</goal>
                                                            </goals>
                                                            <configuration>
                                                                <release>9</release>
                                                                <jdkToolchain>
                                                                    <version>9</version>
                                                                </jdkToolchain>
                                                                <multiReleaseOutput>true</multiReleaseOutput>
                                                            </configuration>
                                                        </execution>
                                                    </executions>
                                                </plugin>
                                            </plugins>
                                        </build>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void propertyOfAMultiReleaseLayerToolchain() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <groupId>org.example</groupId>
                                        <artifactId>demo</artifactId>
                                        <version>1.0.0</version>
                                        <properties>
                                            <jdk9>9</jdk9>
                                        </properties>
                                        <build>
                                            <plugins>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-compiler-plugin</artifactId>
                                                    <version>3.14.0</version>
                                                    <executions>
                                                        <execution>
                                                            <id>java9</id>
                                                            <configuration>
                                                                <release>9</release>
                                                                <jdkToolchain>
                                                                    <version>${jdk9}</version>
                                                                </jdkToolchain>
                                                            </configuration>
                                                        </execution>
                                                    </executions>
                                                </plugin>
                                            </plugins>
                                        </build>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void propertySharedWithAMultiReleaseLayerToolchain() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <groupId>org.example</groupId>
                                        <artifactId>demo</artifactId>
                                        <version>1.0.0</version>
                                        <properties>
                                            <jdk.base>17</jdk.base>
                                        </properties>
                                        <build>
                                            <plugins>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-enforcer-plugin</artifactId>
                                                    <version>3.5.0</version>
                                                    <configuration>
                                                        <rules>
                                                            <requireJavaVersion>
                                                                <version>[${jdk.base},)</version>
                                                            </requireJavaVersion>
                                                        </rules>
                                                    </configuration>
                                                </plugin>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-compiler-plugin</artifactId>
                                                    <version>3.14.0</version>
                                                    <executions>
                                                        <execution>
                                                            <id>base</id>
                                                            <configuration>
                                                                <release>17</release>
                                                                <jdkToolchain>
                                                                    <version>${jdk.base}</version>
                                                                </jdkToolchain>
                                                            </configuration>
                                                        </execution>
                                                    </executions>
                                                </plugin>
                                            </plugins>
                                        </build>
                                    </project>
                                    """
                    )
            );
        }

        @Test
        void requirementThatCapsTheJavaVersion() {
            rewriteRun(
                    pomXml(
                            //language=xml
                            """
                                    <project>
                                        <groupId>org.example</groupId>
                                        <artifactId>demo</artifactId>
                                        <version>1.0.0</version>
                                        <build>
                                            <plugins>
                                                <plugin>
                                                    <groupId>org.apache.maven.plugins</groupId>
                                                    <artifactId>maven-enforcer-plugin</artifactId>
                                                    <version>3.5.0</version>
                                                    <configuration>
                                                        <rules>
                                                            <requireJavaVersion>
                                                                <version>(,17]</version>
                                                                <message>Java 17 is the newest release this project builds on.</message>
                                                            </requireJavaVersion>
                                                        </rules>
                                                    </configuration>
                                                </plugin>
                                            </plugins>
                                        </build>
                                    </project>
                                    """
                    )
            );
        }
    }

    @Nested
    class Requirement {
        @CsvSource(delimiter = '|', textBlock = """
                17          | 25
                1.8         | 25
                17.0.2      | 25
                [17,)       | [25,)
                [1.8,)      | [25,)
                [17.0.2,)   | [25,)
                (11, )      | [25, )
                (17,)       | [25,)
                [1.5.0,]    | [25,]
                [1.8,13)    | [25,26)
                [1.8,1.9)   | [25,26)
                [1.8.0,1.9.0) | [25,26)
                [1.8,9.0)   | [25,26)
                [1.8.0-101,] | [25,]
                1.8.0_292   | 25
                [17,18)     | [25,26)
                [11,22)     | [25,26)
                [17,30)     | [25,30)
                [17, 25]    | [25, 25]
                [17]        | [25]
                """)
        @ParameterizedTest
        void upgraded(String before, String after) {
            assertThat(UpgradeMavenPluginJavaVersion.upgrade(before, 25)).isEqualTo(after);
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "25",
                "26",
                "25.0.1",
                "[25,)",
                "[26,27)",
                "(,17]",
                "[11,17]",
                "[17,17.0.9)",
                "[11,12),[17,18)",
                "[21,22),[25,26)",
                "[17,${java.max})",
                "${java.version}",
                "[${java.version},)",
                "latest",
                ""
        })
        void leftAlone(String requirement) {
            assertThat(UpgradeMavenPluginJavaVersion.upgrade(requirement, 25)).isNull();
        }
    }

    @Test
    void escapedCharactersInTheRuleMessageStayEscaped() {
        rewriteRun(
                spec -> spec.recipe(new UpgradeMavenPluginJavaVersion(21)),
                pomXml(
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <version>17</version>
                                                            <message>Java 17 &amp; Maven 3.9 required</message>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """,
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <groupId>org.apache.maven.plugins</groupId>
                                                <artifactId>maven-enforcer-plugin</artifactId>
                                                <version>3.5.0</version>
                                                <configuration>
                                                    <rules>
                                                        <requireJavaVersion>
                                                            <version>21</version>
                                                            <message>Java 21 &amp; Maven 3.9 required</message>
                                                        </requireJavaVersion>
                                                    </rules>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }
}
