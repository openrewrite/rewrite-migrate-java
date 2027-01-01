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
package org.openrewrite.java.migrate.jakarta;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.xml.Assertions.xml;

class JavaxFacesConfigXmlToJakartaFacesConfigXmlTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.jakarta.JavaxFacesConfigXmlToJakartaFacesConfigXml");
    }

    @DocumentExample
    @Test
    void migrateSun() {
        rewriteRun(
          //language=xml
          xml(
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <faces-config xmlns="http://java.sun.com/xml/ns/javaee"
                            xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                            xsi:schemaLocation="http://java.sun.com/xml/ns/javaee http://xmlns.jcp.org/xml/ns/javaee/web-facesconfig_1.0.xsd"
                            version="1.0">
                  <render-kit>
                      <renderer>
                          <component-family>javax.faces.Output</component-family>
                          <renderer-type>javax.faces.Head</renderer-type>
                          <renderer-class>org.apache.myfaces.renderkit.html.HtmlHeadRenderer</renderer-class>
                      </renderer>
                  </render-kit>
              </faces-config>
              """,
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <faces-config xmlns="https://jakarta.ee/xml/ns/jakartaee"
                            xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                            xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-facesconfig_3_0.xsd"
                            version="3.0">
                  <render-kit>
                      <renderer>
                          <component-family>jakarta.faces.Output</component-family>
                          <renderer-type>jakarta.faces.Head</renderer-type>
                          <renderer-class>org.apache.myfaces.renderkit.html.HtmlHeadRenderer</renderer-class>
                      </renderer>
                  </render-kit>
              </faces-config>
              """,
            sourceSpecs -> sourceSpecs.path("faces-config.xml")
          )
        );
    }

    @Test
    void migrateJCP() {
        rewriteRun(
          //language=xml
          xml(
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <faces-config xmlns="http://xmlns.jcp.org/xml/ns/javaee"
                            xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                            xsi:schemaLocation="http://xmlns.jcp.org/xml/ns/javaee http://xmlns.jcp.org/xml/ns/javaee/web-facesconfig_2_2.xsd"
                            version="2.2">
                  <render-kit>
                      <renderer>
                          <component-family>javax.faces.Output</component-family>
                          <renderer-type>javax.faces.Head</renderer-type>
                          <renderer-class>org.apache.myfaces.renderkit.html.HtmlHeadRenderer</renderer-class>
                      </renderer>
                  </render-kit>
              </faces-config>
              """,
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <faces-config xmlns="https://jakarta.ee/xml/ns/jakartaee"
                            xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                            xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-facesconfig_3_0.xsd"
                            version="3.0">
                  <render-kit>
                      <renderer>
                          <component-family>jakarta.faces.Output</component-family>
                          <renderer-type>jakarta.faces.Head</renderer-type>
                          <renderer-class>org.apache.myfaces.renderkit.html.HtmlHeadRenderer</renderer-class>
                      </renderer>
                  </render-kit>
              </faces-config>
              """,
            sourceSpecs -> sourceSpecs.path("src/main/resources/META-INF/mylib.faces-config.xml")
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void facesConfigAlreadyOnJakartaFaces() {
            rewriteRun(
              //language=xml
              xml(
                """
                  <?xml version="1.0" encoding="UTF-8"?>
                  <faces-config xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-facesconfig_4_1.xsd"
                                version="4.1">
                  </faces-config>
                  """,
                sourceSpecs -> sourceSpecs.path("faces-config.xml")
              )
            );
        }

        @Test
        void fileNotFacesConfigXml() {
            rewriteRun(
              //language=xml
              xml(
                """
                  <project>
                      <dependencies>
                          <dependency>
                              <groupId>javax.servlet</groupId>
                              <artifactId>javax.servlet-api</artifactId>
                          </dependency>
                      </dependencies>
                  </project>
                  """,
                sourceSpecs -> sourceSpecs.path("pom.xml")
              )
            );
        }
    }

    @CsvSource({
      "javax.faces.webapp.FacesServlet, jakarta.faces.webapp.FacesServlet",
      "javax.security.auth.message.config.AuthConfigProvider, jakarta.security.auth.message.config.AuthConfigProvider",
      "javax.transaction.UserTransaction, jakarta.transaction.UserTransaction",
      "javax.xml.ws.Service, jakarta.xml.ws.Service",
      "javax.sql.DataSource, javax.sql.DataSource",
      "javax.naming.ldap.LdapContext, javax.naming.ldap.LdapContext",
      "javax.net.ssl.trustStore, javax.net.ssl.trustStore",
      "javax.security.auth.Subject, javax.security.auth.Subject",
      "javax.transaction.xa.XAResource, javax.transaction.xa.XAResource",
      "javax.xml.parsers.DocumentBuilderFactory, javax.xml.parsers.DocumentBuilderFactory",
      "com.acme.javax.Handler, com.acme.javax.Handler"
    })
    @ParameterizedTest
    void onlyNamesThatMovedToJakarta(String before, String after) {
        rewriteRun(
          //language=xml
          xml(
            """
              <faces-config xmlns="http://xmlns.jcp.org/xml/ns/javaee" version="2.3">
                  <property-class>%s</property-class>
              </faces-config>
              """.formatted(before),
            """
              <faces-config xmlns="https://jakarta.ee/xml/ns/jakartaee" version="3.0">
                  <property-class>%s</property-class>
              </faces-config>
              """.formatted(after),
            spec -> spec.path("faces-config.xml")
          )
        );
    }
}
