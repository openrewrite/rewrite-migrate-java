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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.xml.Assertions.html;
import static org.openrewrite.xml.Assertions.jsp;
import static org.openrewrite.xml.Assertions.xml;

class JakartaTagsTaglibUrisTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new JakartaTagsTaglibUris());
    }

    @DocumentExample
    @Test
    void taglibDirectivesOfJspPage() {
        rewriteRun(
                //language=jsp
                jsp(
                        """
                                <%@ page contentType="text/html;charset=UTF-8" %>
                                <%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
                                <%@ taglib uri="http://java.sun.com/jsp/jstl/fmt" prefix="fmt" %>
                                <%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
                                <%@ taglib prefix="spring" uri="http://www.springframework.org/tags" %>
                                <!DOCTYPE html>
                                <html>
                                <body>
                                <c:forEach items="${owners}" var="owner">
                                    <fmt:formatDate value="${owner.birthDate}" pattern="yyyy-MM-dd"/> ${fn:length(owner.pets)}
                                </c:forEach>
                                </body>
                                </html>
                                """,
                        """
                                <%@ page contentType="text/html;charset=UTF-8" %>
                                <%@ taglib prefix="c" uri="jakarta.tags.core" %>
                                <%@ taglib uri="jakarta.tags.fmt" prefix="fmt" %>
                                <%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
                                <%@ taglib prefix="spring" uri="http://www.springframework.org/tags" %>
                                <!DOCTYPE html>
                                <html>
                                <body>
                                <c:forEach items="${owners}" var="owner">
                                    <fmt:formatDate value="${owner.birthDate}" pattern="yyyy-MM-dd"/> ${fn:length(owner.pets)}
                                </c:forEach>
                                </body>
                                </html>
                                """
                )
        );
    }

    @Test
    void fragmentWithSeveralTopLevelElements() {
        rewriteRun(
                //language=jsp
                jsp(
                        """
                                <%@ taglib prefix="sql" uri="http://java.sun.com/jsp/jstl/sql" %>
                                <%@ taglib prefix="x" uri="http://java.sun.com/jsp/jstl/xml" %>
                                <div>one</div>
                                <div>two</div>
                                """,
                        """
                                <%@ taglib prefix="sql" uri="jakarta.tags.sql" %>
                                <%@ taglib prefix="x" uri="jakarta.tags.xml" %>
                                <div>one</div>
                                <div>two</div>
                                """,
                        spec -> spec.path("src/main/webapp/WEB-INF/jsp/fragment.jspf")
                )
        );
    }

    @Test
    void tagFile() {
        rewriteRun(
                //language=jsp
                jsp(
                        """
                                <%@ tag body-content="scriptless" %>
                                <%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
                                <%@ attribute name="label" required="true" %>
                                <span><c:out value="${label}"/></span>
                                """,
                        """
                                <%@ tag body-content="scriptless" %>
                                <%@ taglib prefix="c" uri="jakarta.tags.core" %>
                                <%@ attribute name="label" required="true" %>
                                <span><c:out value="${label}"/></span>
                                """,
                        spec -> spec.path("src/main/webapp/WEB-INF/tags/label.tag")
                )
        );
    }

    @Test
    void namespacesOfJspDocument() {
        rewriteRun(
                //language=xml
                xml(
                        """
                                <jsp:root xmlns:jsp="http://java.sun.com/JSP/Page"
                                          xmlns:c="http://java.sun.com/jsp/jstl/core"
                                          xmlns:fmt="http://java.sun.com/jsp/jstl/fmt"
                                          version="2.0">
                                    <c:out value="${message}"/>
                                </jsp:root>
                                """,
                        """
                                <jsp:root xmlns:jsp="http://java.sun.com/JSP/Page"
                                          xmlns:c="jakarta.tags.core"
                                          xmlns:fmt="jakarta.tags.fmt"
                                          version="2.0">
                                    <c:out value="${message}"/>
                                </jsp:root>
                                """,
                        spec -> spec.path("src/main/webapp/WEB-INF/views/show.jspx")
                )
        );
    }

    @Test
    void jspDocumentWithJspExtension() {
        rewriteRun(
                //language=jsp
                jsp(
                        """
                                <jsp:root xmlns:jsp="http://java.sun.com/JSP/Page"
                                          xmlns:c="http://java.sun.com/jsp/jstl/core"
                                          version="2.0">
                                    <c:out value="${message}"/>
                                </jsp:root>
                                """,
                        """
                                <jsp:root xmlns:jsp="http://java.sun.com/JSP/Page"
                                          xmlns:c="jakarta.tags.core"
                                          version="2.0">
                                    <c:out value="${message}"/>
                                </jsp:root>
                                """
                )
        );
    }

    @Test
    void jstl10UrisAreLeftAlone() {
        rewriteRun(
                //language=jsp
                jsp(
                        """
                                <%@ taglib prefix="c" uri="http://java.sun.com/jstl/core" %>
                                <%@ taglib prefix="c_rt" uri="http://java.sun.com/jstl/core_rt" %>
                                <html><body><c:out value="${name}"/></body></html>
                                """
                )
        );
    }

    @Test
    void namespacesOutsideJspDocumentsAreLeftAlone() {
        rewriteRun(
                //language=html
                html(
                        """
                                <html xmlns:c="http://java.sun.com/jsp/jstl/core">
                                <body></body>
                                </html>
                                """
                ),
                //language=xml
                xml(
                        """
                                <root xmlns:c="http://java.sun.com/jsp/jstl/core"/>
                                """,
                        spec -> spec.path("config.xml")
                )
        );
    }
}
