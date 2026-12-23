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

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.SourceFile;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.xml.XmlIsoVisitor;
import org.openrewrite.xml.trait.Namespaced;
import org.openrewrite.xml.tree.Xml;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static java.util.Arrays.asList;

@Value
@EqualsAndHashCode(callSuper = false)
public class JakartaTagsTaglibUris extends Recipe {

    private static final Map<String, String> JAKARTA_TAGS_URIS = new HashMap<>();

    static {
        for (String library : asList("core", "fmt", "functions", "sql", "xml")) {
            JAKARTA_TAGS_URIS.put("http://java.sun.com/jsp/jstl/" + library, "jakarta.tags." + library);
        }
    }

    String displayName = "Migrate JSTL taglib URIs to `jakarta.tags.*`";

    String description = "Jakarta Standard Tag Library 3.0 names its tag libraries `jakarta.tags.core`, `jakarta.tags.fmt`, " +
            "`jakarta.tags.functions`, `jakarta.tags.sql` and `jakarta.tags.xml`. This replaces the JSTL 1.1 and 1.2 " +
            "`http://java.sun.com/jsp/jstl/*` URIs with them, in the `taglib` directives of JSP pages, fragments and tag files, " +
            "and in the namespace declarations of JSP documents. The JSTL 1.0 `http://java.sun.com/jstl/*` URIs, whose " +
            "tags evaluate expressions differently, are left as they are.";

    Set<String> tags = new LinkedHashSet<>(asList("jakarta", "jsp", "jstl"));

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new XmlIsoVisitor<ExecutionContext>() {
            @Override
            public boolean isAcceptable(SourceFile sourceFile, ExecutionContext ctx) {
                return sourceFile instanceof Xml.Document && (isJspPage(sourceFile) || isJspDocument(sourceFile));
            }

            @Override
            public Xml.JspDirective visitJspDirective(Xml.JspDirective jspDirective, ExecutionContext ctx) {
                Xml.JspDirective directive = super.visitJspDirective(jspDirective, ctx);
                if (!"taglib".equals(directive.getType())) {
                    return directive;
                }
                return directive.withAttributes(ListUtils.map(directive.getAttributes(),
                        a -> "uri".equals(a.getKeyAsString()) ? replaceUri(a) : a));
            }

            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                Xml.Tag t = super.visitTag(tag, ctx);
                if (!isJspDocument(getCursor().firstEnclosingOrThrow(SourceFile.class))) {
                    return t;
                }
                return t.withAttributes(ListUtils.map(t.getAttributes(),
                        a -> Namespaced.isNamespaceDefinitionAttribute(a.getKeyAsString()) ? replaceUri(a) : a));
            }

            private Xml.Attribute replaceUri(Xml.Attribute attribute) {
                @Nullable String jakartaUri = JAKARTA_TAGS_URIS.get(attribute.getValueAsString());
                return jakartaUri == null ? attribute : attribute.withValue(attribute.getValue().withValue(jakartaUri));
            }
        };
    }

    private static boolean isJspPage(SourceFile sourceFile) {
        String path = sourceFile.getSourcePath().toString();
        return path.endsWith(".jsp") || path.endsWith(".jspf") || path.endsWith(".tag");
    }

    private static boolean isJspDocument(SourceFile sourceFile) {
        String path = sourceFile.getSourcePath().toString();
        return path.endsWith(".jspx") || path.endsWith(".tagx");
    }
}
