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
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.docker.Assertions.docker;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.properties.Assertions.properties;
import static org.openrewrite.test.SourceSpecs.text;
import static org.openrewrite.xml.Assertions.xml;
import static org.openrewrite.yaml.Assertions.yaml;

class RemoveObsoleteJvmOptionsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new RemoveObsoleteJvmOptions(17));
    }

    @DocumentExample
    @Test
    void surefireArgLineKeepsLateBindingPrefixAndOtherFlags() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <configuration>
                                                    <argLine>@{argLine} -XX:MaxPermSize=256m -Xmx1g -XX:+UseConcMarkSweepGC -XX:CMSInitiatingOccupancyFraction=70</argLine>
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
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <configuration>
                                                    <argLine>@{argLine} -Xmx1g</argLine>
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
    void argLineThatBecomesEmptyIsDropped() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <artifactId>spring-boot-maven-plugin</artifactId>
                                                <configuration>
                                                    <jvmArguments>-XX:+UseParNewGC</jvmArguments>
                                                    <jvmArguments2>-Xmx1g</jvmArguments2>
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
                                                <artifactId>spring-boot-maven-plugin</artifactId>
                                                <configuration>
                                                    <jvmArguments2>-Xmx1g</jvmArguments2>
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
    void escapedCharactersInThePomStayEscaped() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <configuration>
                                                    <argLine>-XX:MaxPermSize=256m -Durl=http://host/?a=1&amp;b=2 -Drange=1&lt;2</argLine>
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
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <configuration>
                                                    <argLine>-Durl=http://host/?a=1&amp;b=2 -Drange=1&lt;2</argLine>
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
    void execPluginArgumentElements() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <artifactId>exec-maven-plugin</artifactId>
                                                <configuration>
                                                    <arguments>
                                                        <argument>-XX:PermSize=64m</argument>
                                                        <argument>-Xmx1g</argument>
                                                    </arguments>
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
                                                <artifactId>exec-maven-plugin</artifactId>
                                                <configuration>
                                                    <arguments>
                                                        <argument>-Xmx1g</argument>
                                                    </arguments>
                                                </configuration>
                                            </plugin>
                                        </plugins>
                                    </build>
                                </project>
                                """
                )
        );
    }

    @CsvSource(delimiter = '|', textBlock = """
            -XX:+UseParNewGC -Xmx1g                          | -Xmx1g
            -XX:-UseParNewGC -Xmx1g                          | -Xmx1g
            -Xmx1g -XX:MaxPermSize=256m                      | -Xmx1g
            -XX:MaxPermSize=256m -XX:PermSize=128m -Xmx1g    | -Xmx1g
            -XX:+AggressiveOpts -XX:+UseG1GC                 | -XX:+UseG1GC
            -XX:+UseG1GC -XX:+UseBiasedLocking               | -XX:+UseG1GC -XX:+UseBiasedLocking
            -Xmx1g --illegal-access=permit -Xms1g            | -Xmx1g -Xms1g
            -XX:MaxPermSize=${perm} -Xmx1g                   | -XX:MaxPermSize=${perm} -Xmx1g
            -XX:MaxPermSize=%PERM% -Xmx1g                    | -XX:MaxPermSize=%PERM% -Xmx1g
            -XX:+UseG1GC -XX:+PrintGCDateStamps              | -XX:+UseG1GC -XX:+PrintGCDateStamps
            -Xmx1g -XX:MaxPermSizeOther=5                    | -Xmx1g -XX:MaxPermSizeOther=5
            """)
    @ParameterizedTest
    void forms(String before, String after) {
        rewriteRun(
                before.trim().equals(after.trim()) ?
                        properties("org.gradle.jvmargs=" + before.trim()) :
                        properties("org.gradle.jvmargs=" + before.trim(), "org.gradle.jvmargs=" + after.trim())
        );
    }

    @Test
    void removedAsPartOfUpgradeJavaVersion() {
        rewriteRun(
                spec -> spec.recipe(new UpgradeJavaVersion(17)),
                properties(
                        "org.gradle.jvmargs=-XX:MaxPermSize=256m -Xmx1g",
                        "org.gradle.jvmargs=-Xmx1g"
                )
        );
    }

    @Test
    void biasedLockingIsRemovedOnlyWhenObsolete() {
        rewriteRun(
                spec -> spec.recipe(new RemoveObsoleteJvmOptions(21)),
                properties(
                        "org.gradle.jvmargs=-XX:+UseBiasedLocking -XX:BiasedLockingStartupDelay=0 -Xmx1g",
                        "org.gradle.jvmargs=-Xmx1g"
                )
        );
    }

    @Test
    void propertyThatBecomesEmptyIsDropped() {
        rewriteRun(
                properties(
                        """
                                org.gradle.parallel=true
                                org.gradle.jvmargs=-XX:MaxPermSize=512m
                                """,
                        """
                                org.gradle.parallel=true
                                """
                )
        );
    }

    @Test
    void groovyDsl() {
        rewriteRun(
                buildGradle(
                        """
                                plugins { id 'application' }
                                application {
                                    applicationDefaultJvmArgs = ['-XX:MaxPermSize=256m', '-Xmx1g']
                                }
                                tasks.withType(JavaExec) {
                                    jvmArgs '-XX:+UseConcMarkSweepGC', '-Xmx2g'
                                }
                                test {
                                    jvmArgs '-XX:+UseParNewGC'
                                    jvmArgs "-XX:MaxPermSize=${project.perm}"
                                }
                                """,
                        """
                                plugins { id 'application' }
                                application {
                                    applicationDefaultJvmArgs = ['-Xmx1g']
                                }
                                tasks.withType(JavaExec) {
                                    jvmArgs '-Xmx2g'
                                }
                                test {
                                    jvmArgs "-XX:MaxPermSize=${project.perm}"
                                }
                                """
                )
        );
    }

    @Test
    void collectionCallsOnJvmArgs() {
        rewriteRun(
                buildGradle(
                        """
                                plugins { id 'java' }
                                test {
                                    jvmArgs.add('-XX:+UseConcMarkSweepGC')
                                    jvmArgs.addAll(['-XX:MaxPermSize=256m', '-Xmx1g'])
                                    setJvmArgs(Arrays.asList('-XX:+UseParNewGC', '-Xmx2g'))
                                }
                                """,
                        """
                                plugins { id 'java' }
                                test {
                                    jvmArgs.addAll(['-Xmx1g'])
                                    setJvmArgs(Arrays.asList('-Xmx2g'))
                                }
                                """
                )
        );
    }

    @Test
    void kotlinDsl() {
        rewriteRun(
                buildGradleKts(
                        """
                                plugins { application }
                                application {
                                    applicationDefaultJvmArgs = listOf("-XX:MaxPermSize=256m", "-Xmx1g")
                                }
                                tasks.test {
                                    jvmArgs("-XX:+UseConcMarkSweepGC", "-Xmx2g")
                                    jvmArgs("-XX:PermSize=64m")
                                }
                                val unrelated = "-XX:MaxPermSize=256m"
                                """,
                        """
                                plugins { application }
                                application {
                                    applicationDefaultJvmArgs = listOf("-Xmx1g")
                                }
                                tasks.test {
                                    jvmArgs("-Xmx2g")
                                }
                                val unrelated = "-XX:MaxPermSize=256m"
                                """
                )
        );
    }

    @Test
    void dockerInstructions() {
        rewriteRun(
                docker(
                        """
                                FROM eclipse-temurin:17
                                ENV JAVA_OPTS="-Xmx512m -XX:MaxPermSize=256m -XX:+UseConcMarkSweepGC"
                                ENV OTHER=1 JAVA_TOOL_OPTIONS="-XX:+UseParNewGC"
                                ENTRYPOINT ["java", "-XX:+UseConcMarkSweepGC", "-jar", "app.jar"]
                                CMD java -XX:MaxPermSize=64m -jar app.jar
                                """,
                        """
                                FROM eclipse-temurin:17
                                ENV JAVA_OPTS="-Xmx512m"
                                ENV OTHER=1 JAVA_TOOL_OPTIONS=""
                                ENTRYPOINT ["java", "-jar", "app.jar"]
                                CMD java -jar app.jar
                                """
                )
        );
    }

    @Test
    void yamlEnvAndArgs() {
        rewriteRun(
                yaml(
                        """
                                spec:
                                  containers:
                                    - name: app
                                      env:
                                        - name: JAVA_OPTS
                                          value: "-Xmx1g -XX:MaxPermSize=256m"
                                        - name: OTHER
                                          value: "-XX:MaxPermSize=256m"
                                      args: ["-XX:+UseConcMarkSweepGC", "-jar", "app.jar"]
                                services:
                                  web:
                                    environment:
                                      JAVA_TOOL_OPTIONS: '-XX:+UseParNewGC -Dfoo=bar'
                                """,
                        """
                                spec:
                                  containers:
                                    - name: app
                                      env:
                                        - name: JAVA_OPTS
                                          value: "-Xmx1g"
                                        - name: OTHER
                                          value: "-XX:MaxPermSize=256m"
                                      args: ["-jar", "app.jar"]
                                services:
                                  web:
                                    environment:
                                      JAVA_TOOL_OPTIONS: '-Dfoo=bar'
                                """
                )
        );
    }

    @Test
    void shellScriptKeepsCommentsAndEcho() {
        rewriteRun(
                text(
                        """
                                #!/bin/sh
                                # was -XX:MaxPermSize=256m
                                echo "using -XX:MaxPermSize=256m"
                                CATALINA_OPTS="$CATALINA_OPTS -XX:MaxPermSize=256m -Xmx1g"
                                exec java -XX:+UseConcMarkSweepGC -jar app.jar
                                """,
                        """
                                #!/bin/sh
                                # was -XX:MaxPermSize=256m
                                echo "using -XX:MaxPermSize=256m"
                                CATALINA_OPTS="$CATALINA_OPTS -Xmx1g"
                                exec java -jar app.jar
                                """,
                        spec -> spec.path("bin/setenv.sh")
                )
        );
    }

    @Test
    void jvmConfigLinePerOption() {
        rewriteRun(
                text(
                        """
                                -Xmx1g
                                -XX:MaxPermSize=256m
                                -XX:+UseG1GC
                                """,
                        """
                                -Xmx1g
                                -XX:+UseG1GC
                                """,
                        spec -> spec.path(".mvn/jvm.config")
                )
        );
    }

    @Test
    void precedingCommentIsKeptWhenAnEmptiedTagIsDropped() {
        rewriteRun(
                pomXml(
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>app</artifactId>
                                    <version>1</version>
                                    <build>
                                        <plugins>
                                            <plugin>
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <configuration>
                                                    <!-- keep this note -->
                                                    <argLine>-XX:MaxPermSize=256m</argLine>
                                                    <forkCount>2</forkCount>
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
                                                <artifactId>maven-surefire-plugin</artifactId>
                                                <configuration>
                                                    <!-- keep this note -->
                                                    <forkCount>2</forkCount>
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
    void windowsLineContinuationIsKept() {
        rewriteRun(
                text(
                        "java -Xmx1g ^\r\n -XX:CMSInitiatingOccupancyFraction=75^\r\n -jar app.jar\r\n",
                        "java -Xmx1g ^\r\n -jar app.jar\r\n",
                        spec -> spec.path("bin/start.bat")
                )
        );
    }

    @Test
    void shellLineLeftWithOnlyAContinuationIsDropped() {
        rewriteRun(
                text(
                        """
                                java -Xmx1g \\
                                  -XX:+UseConcMarkSweepGC \\
                                  -jar app.jar
                                """,
                        """
                                java -Xmx1g \\
                                  -jar app.jar
                                """,
                        spec -> spec.path("bin/start.sh")
                )
        );
    }

    @Test
    void quotedOptionIsRemovedWithItsQuotes() {
        rewriteRun(
                text(
                        """
                                exec java "-XX:+UseConcMarkSweepGC" '-XX:MaxPermSize=64m' -jar app.jar
                                """,
                        """
                                exec java -jar app.jar
                                """,
                        spec -> spec.path("bin/start.sh")
                )
        );
    }

    @Test
    void commaSeparatedOptionIsRemovedWithItsComma() {
        rewriteRun(
                properties(
                        """
                                jib.container.jvmFlags=-XX:MaxPermSize=256m,-Xms512m
                                other.jvmFlags=-Xms512m,-XX:MaxPermSize=256m
                                """,
                        """
                                jib.container.jvmFlags=-Xms512m
                                other.jvmFlags=-Xms512m
                                """
                )
        );
    }

    @Test
    void optionsThatExpiredBeforeJava11AreRemovedAtJava11() {
        rewriteRun(
                spec -> spec.recipe(new RemoveObsoleteJvmOptions(11)),
                properties(
                        "org.gradle.jvmargs=-XX:+UseCMSCompactAtFullCollection -XX:CMSFullGCsBeforeCompaction=1 -Xmx1g",
                        "org.gradle.jvmargs=-Xmx1g"
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void xmlThatIsNotAPomIsLeftAlone() {
            rewriteRun(
                    xml(
                            """
                                    <config>
                                        <argLine>-XX:MaxPermSize=256m</argLine>
                                    </config>
                                    """,
                            spec -> spec.path("src/main/resources/config.xml")
                    )
            );
        }


        @Test
        void ignoreUnrecognizedVMOptionsInASiblingArgumentIsRespected() {
            rewriteRun(
                    buildGradleKts(
                            """
                                    tasks.test {
                                        jvmArgs("-XX:+IgnoreUnrecognizedVMOptions", "-XX:MaxPermSize=256m")
                                    }
                                    """
                    ),
                    text(
                            """
                                    -XX:+IgnoreUnrecognizedVMOptions
                                    -XX:MaxPermSize=256m
                                    """,
                            spec -> spec.path(".mvn/jvm.config")
                    ),
                    docker(
                            """
                                    FROM eclipse-temurin:17
                                    ENTRYPOINT ["java", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:+UseConcMarkSweepGC", "-jar", "app.jar"]
                                    """
                    )
            );
        }

        @Test
        void escapedGradleStringsAreLeftAlone() {
            rewriteRun(
                    buildGradle(
                            """
                                    test {
                                        jvmArgs "-Dgreeting=\\"hi\\" -XX:MaxPermSize=256m"
                                    }
                                    """
                    )
            );
        }

        @Test
        void callsWithoutArgumentsAreKeptInKotlinDsl() {
            rewriteRun(
                    buildGradleKts(
                            """
                                    plugins { java }
                                    repositories {
                                        mavenCentral()
                                    }
                                    tasks.withType<Test>().configureEach {
                                        useJUnitPlatform()
                                    }
                                    """
                    )
            );
        }

        @Test
        void optionPassedToAQueryIsLeftAlone() {
            rewriteRun(
                    buildGradle(
                            """
                                    test {
                                        if (jvmArgs.contains('-XX:+UseConcMarkSweepGC')) {
                                            println 'cms'
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void belowObsoleteVersionIsUntouched() {
            rewriteRun(
                    spec -> spec.recipe(new RemoveObsoleteJvmOptions(11)),
                    properties("org.gradle.jvmargs=-XX:+UseConcMarkSweepGC -XX:+UseBiasedLocking -XX:+AggressiveOpts -XX:+UseG1GC")
            );
        }

        @Test
        void dockerfilePlaceholdersAreLeftAlone() {
            rewriteRun(
                    docker(
                            """
                                    FROM eclipse-temurin:17
                                    ENV JAVA_OPTS="-XX:MaxPermSize=${PERM} -Xmx512m"
                                    ENTRYPOINT java $JAVA_OPTS -jar app.jar
                                    """
                    )
            );
        }

        @Test
        void ignoreUnrecognizedVMOptionsIsRespected() {
            rewriteRun(
                    properties(
                            "org.gradle.jvmargs=-XX:+IgnoreUnrecognizedVMOptions -XX:MaxPermSize=256m -Xmx1g"
                    )
            );
        }

        @Test
        void gcLoggingNeedsAMigrationNotARemoval() {
            rewriteRun(
                    properties(
                            "org.gradle.jvmargs=-XX:+PrintGCDetails -XX:+PrintGCDateStamps -XX:+UseGCLogFileRotation -Xmx1g"
                    )
            );
        }

        @Test
        void interpolatedGroovyStringsAreLeftAlone() {
            rewriteRun(
                    buildGradle(
                            """
                                    test {
                                        jvmArgs = "-server -XX:+TieredCompilation -XX:+AggressiveOpts -javaagent:${configurations.agent.singleFile}"
                                    }
                                    """
                    )
            );
        }

        @Test
        void comparisonsAndConditionalsAreNotEdited() {
            rewriteRun(
                    text(
                            """
                                    if [ "$opt" = "-XX:+UseConcMarkSweepGC" ]; then echo cms; fi
                                    if "!p!" == "-XX:+UseCGroupMemoryLimitForHeap" set found=1
                                    grep -q -XX:MaxPermSize=64m /tmp/x
                                    """,
                            spec -> spec.path("bin/run.sh")
                    )
            );
        }

        @Test
        void multiLinePropertyValuesAreNotReflowed() {
            rewriteRun(
                    properties(
                            "JVM_OPTS=-Xms6g \\\n  -XX:+UseParNewGC \\\n  -Xmx6g"
                    )
            );
        }
    }
}
