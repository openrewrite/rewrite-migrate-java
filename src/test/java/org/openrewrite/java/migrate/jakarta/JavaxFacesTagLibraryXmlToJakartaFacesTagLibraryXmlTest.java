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

class JavaxFacesTagLibraryXmlToJakartaFacesTagLibraryXmlTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.migrate.jakarta.JavaxFacesTagLibraryXmlToJakartaFacesTagLibraryXml");
    }

    @DocumentExample
    @Test
    void migrateSun() {
        rewriteRun(
          //language=xml
          xml(
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <facelet-taglib version="1.0"
                              xmlns="http://java.sun.com/xml/ns/javaee"
                              xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                              xsi:schemaLocation="http://java.sun.com/xml/ns/javaee http://xmlns.jcp.org/xml/ns/javaee/web-facelettaglibrary_1.0.xsd">
                  <function>
                      <function-name>getFileContent</function-name>
                      <function-class>javax.util.ShowcaseUtil</function-class>
                      <function-signature>java.lang.String getFileContent(java.lang.String)</function-signature>
                  </function>
              </facelet-taglib>
              """,
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <facelet-taglib version="3.0"
                              xmlns="https://jakarta.ee/xml/ns/jakartaee"
                              xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                              xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-facelettaglibrary_3_0.xsd">
                  <function>
                      <function-name>getFileContent</function-name>
                      <function-class>jakarta.util.ShowcaseUtil</function-class>
                      <function-signature>java.lang.String getFileContent(java.lang.String)</function-signature>
                  </function>
              </facelet-taglib>
              """,
            sourceSpecs -> sourceSpecs.path("faces-taglib.xml")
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
              <facelet-taglib version="2.2"
                              xmlns="http://xmlns.jcp.org/xml/ns/javaee"
                              xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                              xsi:schemaLocation="http://xmlns.jcp.org/xml/ns/javaee http://xmlns.jcp.org/xml/ns/javaee/web-facelettaglibrary_2_2.xsd">
                  <function>
                      <function-name>getFileContent</function-name>
                      <function-class>javax.util.ShowcaseUtil</function-class>
                      <function-signature>java.lang.String getFileContent(java.lang.String)</function-signature>
                  </function>
              </facelet-taglib>
              """,
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <facelet-taglib version="3.0"
                              xmlns="https://jakarta.ee/xml/ns/jakartaee"
                              xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                              xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-facelettaglibrary_3_0.xsd">
                  <function>
                      <function-name>getFileContent</function-name>
                      <function-class>jakarta.util.ShowcaseUtil</function-class>
                      <function-signature>java.lang.String getFileContent(java.lang.String)</function-signature>
                  </function>
              </facelet-taglib>
              """,
            sourceSpecs -> sourceSpecs.path("src/main/webapp/WEB-INF/components.xml")
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void tagLibraryAlreadyOnJakartaFaces() {
            rewriteRun(
              //language=xml
              xml(
                """
                  <?xml version="1.0" encoding="UTF-8"?>
                  <facelet-taglib version="4.1"
                                  xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                  xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                  xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-facelettaglibrary_4_1.xsd">
                  </facelet-taglib>
                  """,
                sourceSpecs -> sourceSpecs.path("faces-taglib.xml")
              )
            );
        }

        @Test
        void fileNotTagLibraryXml() {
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
              <facelet-taglib xmlns="http://xmlns.jcp.org/xml/ns/javaee" version="2.2">
                  <function-class>%s</function-class>
              </facelet-taglib>
              """.formatted(before),
            """
              <facelet-taglib xmlns="https://jakarta.ee/xml/ns/jakartaee" version="3.0">
                  <function-class>%s</function-class>
              </facelet-taglib>
              """.formatted(after),
            spec -> spec.path("t.taglib.xml")
          )
        );
    }
}
