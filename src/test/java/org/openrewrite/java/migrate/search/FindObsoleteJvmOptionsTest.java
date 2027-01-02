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
package org.openrewrite.java.migrate.search;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.migrate.table.ObsoleteJvmOptionsReport;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.openrewrite.docker.Assertions.docker;
import static org.openrewrite.properties.Assertions.properties;
import static org.openrewrite.test.SourceSpecs.text;

class FindObsoleteJvmOptionsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new FindObsoleteJvmOptions(17));
    }

    @DocumentExample
    @Test
    void reportsStatusReplacementAndEditability() {
        rewriteRun(
          spec -> spec.dataTable(ObsoleteJvmOptionsReport.Row.class, rows -> {
              assertThat(rows).extracting(ObsoleteJvmOptionsReport.Row::getFlag, ObsoleteJvmOptionsReport.Row::getStatus, ObsoleteJvmOptionsReport.Row::getEditable)
                .containsExactlyInAnyOrder(
                  tuple("-XX:MaxPermSize=256m", "fatal", "yes"),
                  tuple("-XX:+UseConcMarkSweepGC", "fatal", "yes"),
                  tuple("-XX:+PrintGCDateStamps", "fatal", "no: needs a migration, not a removal"),
                  tuple("-XX:PermSize=${perm}", "fatal", "no: dynamic value"));
              assertThat(rows).filteredOn(r -> r.getFlag().startsWith("-XX:MaxPermSize")).singleElement()
                .extracting(ObsoleteJvmOptionsReport.Row::getReplacement).isEqualTo("-XX:MaxMetaspaceSize");
          }),
          properties(
            "org.gradle.jvmargs=-XX:MaxPermSize=256m -XX:+UseConcMarkSweepGC -XX:+PrintGCDateStamps -XX:PermSize=${perm} -XX:+UseBiasedLocking",
            "~~>org.gradle.jvmargs=-XX:MaxPermSize=256m -XX:+UseConcMarkSweepGC -XX:+PrintGCDateStamps -XX:PermSize=${perm} -XX:+UseBiasedLocking"
          )
        );
    }

    @Test
    void marksDockerEnv() {
        rewriteRun(
          docker(
            """
              FROM eclipse-temurin:17
              ENV JAVA_OPTS="-XX:MaxPermSize=256m"
              """,
            """
              FROM eclipse-temurin:17
              ENV JAVA_OPTS=~~>"-XX:MaxPermSize=256m"
              """
          )
        );
    }

    @Test
    void nothingToReportBelowTheObsoleteVersion() {
        rewriteRun(
          spec -> spec.recipe(new FindObsoleteJvmOptions(11)),
          properties("org.gradle.jvmargs=-XX:+UseBiasedLocking -XX:+UseConcMarkSweepGC")
        );
    }

    @ParameterizedTest
    @CsvSource({
      "8, --illegal-access=permit",
      "8, -XX:+ZGenerational",
      "17, -XX:+ZGenerational",
      "11, -XX:ZMarkStackSpaceLimit=8g"
    })
    void optionThatALaterVersionIntroduces(int version, String option) {
        rewriteRun(
          spec -> spec.recipe(new FindObsoleteJvmOptions(version)),
          properties("org.gradle.jvmargs=-Xmx1g " + option)
        );
    }

    @ParameterizedTest
    @CsvSource({
      "17, --illegal-access=permit",
      "25, -XX:+ZGenerational"
    })
    void optionThatIsObsoleteAfterItWasIntroduced(int version, String option) {
        rewriteRun(
          spec -> spec.recipe(new FindObsoleteJvmOptions(version)),
          properties("org.gradle.jvmargs=-Xmx1g " + option, "~~>org.gradle.jvmargs=-Xmx1g " + option)
        );
    }

    @Test
    void scriptIsNotMarkedInUpgradeToJava17() {
        // This runs the upgrades to Java 8 and 11 first
        rewriteRun(
          spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradeToJava17"),
          text(
            "#!/bin/sh\nexec java --illegal-access=permit -Xmx1g -jar app.jar\n",
            "#!/bin/sh\nexec java -Xmx1g -jar app.jar\n",
            spec -> spec.path("run.sh")
          )
        );
    }
}
