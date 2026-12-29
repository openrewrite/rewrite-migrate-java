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
package org.openrewrite.java.migrate.jakarta;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.xml.Assertions.xml;

class LibertyFeaturesEE10Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new LibertyFeaturesEE10());
    }

    @DocumentExample
    @Test
    void javaEE7Features() {
        rewriteRun(
          xml(
            """
              <server description="Production">
                  <featureManager>
                      <feature>jsp-2.3</feature>
                      <feature>jpa-2.1</feature>
                      <feature>jaxb-2.2</feature>
                      <feature>jdbc-4.2</feature>
                      <feature>localConnector-1.0</feature>
                  </featureManager>
                  <httpEndpoint id="defaultHttpEndpoint" httpPort="9080"/>
              </server>
              """,
            """
              <server description="Production">
                  <featureManager>
                      <feature>pages-3.1</feature>
                      <feature>persistence-3.1</feature>
                      <feature>xmlBinding-4.0</feature>
                      <feature>jdbc-4.2</feature>
                      <feature>localConnector-1.0</feature>
                  </featureManager>
                  <httpEndpoint id="defaultHttpEndpoint" httpPort="9080"/>
              </server>
              """,
            spec -> spec.path("server/PROD/server.xml")
          )
        );
    }

    @Test
    void renamedAndUpgradedFeatures() {
        rewriteRun(
          xml(
            """
              <server>
                  <featureManager>
                      <feature>javaee-8.0</feature>
                      <feature>servlet-3.0</feature>
                      <feature>SERVLET-4.0</feature>
                      <feature> jaxrs-2.0 </feature>
                      <feature>jdbc-4.1</feature>
                      <feature>appSecurity-2.0</feature>
                      <feature>wasJmsClient-2.0</feature>
                      <feature>cdi-3.0</feature>
                      <feature>jsp-3.0</feature>
                  </featureManager>
              </server>
              """,
            """
              <server>
                  <featureManager>
                      <feature>jakartaee-10.0</feature>
                      <feature>servlet-6.0</feature>
                      <feature>servlet-6.0</feature>
                      <feature> restfulWS-3.1 </feature>
                      <feature>jdbc-4.2</feature>
                      <feature>appSecurity-5.0</feature>
                      <feature>messagingClient-3.0</feature>
                      <feature>cdi-4.0</feature>
                      <feature>pages-3.1</feature>
                  </featureManager>
              </server>
              """
          )
        );
    }

    @Test
    void featuresWithoutVersion() {
        rewriteRun(
          xml(
            """
              <server>
                  <featureManager>
                      <platform>javaee-8.0</platform>
                      <feature>jsp</feature>
                      <feature>servlet</feature>
                  </featureManager>
              </server>
              """,
            """
              <server>
                  <featureManager>
                      <platform>jakartaee-10.0</platform>
                      <feature>pages</feature>
                      <feature>servlet</feature>
                  </featureManager>
              </server>
              """
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void jakartaEE10AndLaterFeatures() {
            rewriteRun(
              xml(
                """
                  <server>
                      <featureManager>
                          <feature>jsp-3.1</feature>
                          <feature>servlet-6.1</feature>
                          <feature>jdbc-4.3</feature>
                          <feature>jakartaee-11.0</feature>
                          <platform>jakartaee-11.0</platform>
                      </featureManager>
                  </server>
                  """
              )
            );
        }

        @Test
        void otherFeatures() {
            rewriteRun(
              xml(
                """
                  <server>
                      <featureManager>
                          <feature>mpConfig-1.3</feature>
                          <feature>usr:jsp-2.3</feature>
                          <feature>${env.FEATURE}</feature>
                          <feature/>
                      </featureManager>
                      <feature>jsp-2.3</feature>
                  </server>
                  """
              )
            );
        }

        @Test
        void otherServerXml() {
            rewriteRun(
              xml(
                """
                  <Server port="8005">
                      <featureManager>
                          <feature>jsp-2.3</feature>
                      </featureManager>
                  </Server>
                  """
              )
            );
        }
    }
}
