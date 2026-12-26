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
import org.openrewrite.DocumentExample;
import org.openrewrite.config.Environment;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.xml.Assertions.xml;

class JavaxWebXmlToJakartaWebXmlTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanRuntimeClasspath("org.openrewrite.java.migrate.jakarta").build()
                .activateRecipes("org.openrewrite.java.migrate.jakarta.JavaxWebXmlToJakartaWebXml"));
    }

    @DocumentExample
    @Test
    void migrateSun() {
        rewriteRun(
                //language=xml
                xml(
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app xmlns="http://java.sun.com/xml/ns/javaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="http://java.sun.com/xml/ns/javaee http://java.sun.com/xml/ns/javaee/web-app_2_0.xsd"
                                         version="2.0">
                                    <context-param>
                                        <param-name>javax.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-app_5_0.xsd"
                                         version="5.0">
                                    <context-param>
                                        <param-name>jakarta.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        sourceSpecs -> sourceSpecs.path("web.xml")
                )
        );
    }

    @Test
    void migrateJ2ee() {
        rewriteRun(
                //language=xml
                xml(
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app version="2.4"
                                         xmlns="http://java.sun.com/xml/ns/j2ee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="http://java.sun.com/xml/ns/j2ee
                                                             http://java.sun.com/xml/ns/j2ee/web-app_2_4.xsd">
                                </web-app>
                                """,
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app version="5.0"
                                         xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-app_5_0.xsd">
                                </web-app>
                                """,
                        sourceSpecs -> sourceSpecs.path("web.xml")
                )
        );
    }

    @Test
    void migrateWithSQLDataSource() {
        rewriteRun(
                //language=xml
                xml(
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app xmlns="http://java.sun.com/xml/ns/javaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="http://java.sun.com/xml/ns/javaee http://java.sun.com/xml/ns/javaee/web-app_2_0.xsd"
                                         version="2.0">
                                    <context-param>
                                        <param-name>javax.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                    <resource-ref>
                                       <res-ref-name>myDataSource</res-ref-name>
                                       <res-type>javax.sql.DataSource</res-type>
                                       <res-auth>CONTAINER</res-auth>
                                    </resource-ref>
                                </web-app>
                                """,
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-app_5_0.xsd"
                                         version="5.0">
                                    <context-param>
                                        <param-name>jakarta.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                    <resource-ref>
                                       <res-ref-name>myDataSource</res-ref-name>
                                       <res-type>javax.sql.DataSource</res-type>
                                       <res-auth>CONTAINER</res-auth>
                                    </resource-ref>
                                </web-app>
                                """,
                        sourceSpecs -> sourceSpecs.path("web.xml")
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
                                <web-app xmlns="http://xmlns.jcp.org/xml/ns/javaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="http://xmlns.jcp.org/xml/ns/javaee http://java.sun.com/xml/ns/javaee/web-app_3_1.xsd"
                                         version="3.1">
                                    <context-param>
                                        <param-name>javax.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-app_5_0.xsd"
                                         version="5.0">
                                    <context-param>
                                        <param-name>jakarta.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        sourceSpecs -> sourceSpecs.path("web.xml")
                )
        );
    }

    @Test
    void migrateMultilineSchemaLocation() {
        rewriteRun(
                //language=xml
                xml(
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app xmlns="http://xmlns.jcp.org/xml/ns/javaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="http://xmlns.jcp.org/xml/ns/javaee
                                             http://xmlns.jcp.org/xml/ns/javaee/web-app_4_0.xsd"
                                         version="4.0">
                                    <context-param>
                                        <param-name>javax.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        """
                                <?xml version="1.0" encoding="UTF-8"?>
                                <web-app xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-app_5_0.xsd"
                                         version="5.0">
                                    <context-param>
                                        <param-name>jakarta.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        sourceSpecs -> sourceSpecs.path("web.xml")
                )
        );
    }

    @Test
    void jakartaEE10UpdatesWebXmlToVersion6AfterJavaxReplacement() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.jakarta.JakartaEE10"),
                //language=xml
                xml(
                        """
                                <?xml version="1.0" encoding="UTF-8" standalone="no"?>
                                <web-app xmlns="http://xmlns.jcp.org/xml/ns/javaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="http://xmlns.jcp.org/xml/ns/javaee http://xmlns.jcp.org/xml/ns/javaee/web-app_4_0.xsd"
                                         version="4.0">
                                    <display-name>example-project</display-name>
                                    <context-param>
                                        <param-name>javax.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        """
                                <?xml version="1.0" encoding="UTF-8" standalone="no"?>
                                <web-app xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                         xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/web-app_6_0.xsd"
                                         version="6.0">
                                    <display-name>example-project</display-name>
                                    <context-param>
                                        <param-name>jakarta.faces.PROJECT_STAGE</param-name>
                                        <param-value>Production</param-value>
                                    </context-param>
                                </web-app>
                                """,
                        sourceSpecs -> sourceSpecs.path("src/main/webapp/WEB-INF/web.xml")
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void fileNotWebXml() {
            rewriteRun(
                    //language=xml
                    xml(
                            """
                                    <beans xmlns="http://java.sun.com/xml/ns/javaee"
                                        xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                        xsi:schemaLocation="http://java.sun.com/xml/ns/javaee http://java.sun.com/xml/ns/javaee/beans_1_0.xsd">
                                    </beans>
                                    """,
                            sourceSpecs -> sourceSpecs.path("not-web.xml")
                    )
            );
        }

        @Test
        void alreadyMigrated() {
            rewriteRun(
                    //language=xml
                    xml(
                            """
                                    <?xml version="1.0" encoding="UTF-8"?>
                                    <web-app xmlns="https://jakarta.ee/xml/ns/jakartaee"
                                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                                             xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee
                                              https://jakarta.ee/xml/ns/jakartaee/web-app_5_0.xsd"
                                             version="5.0">
                                        <display-name>Unit testing</display-name>
                                    </web-app>
                                    """,
                            sourceSpecs -> sourceSpecs.path("web.xml")
                    )
            );
        }
    }
}
