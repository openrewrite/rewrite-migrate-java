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

import java.util.Arrays;
import java.util.Map;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.*;
import org.openrewrite.xml.ChangeTagAttribute;
import org.openrewrite.xml.XPathMatcher;
import org.openrewrite.xml.XmlVisitor;
import org.openrewrite.xml.tree.Xml;

import static java.util.stream.Collectors.toMap;

@EqualsAndHashCode(callSuper = false)
@Value
public class BeansXmlNamespace extends Recipe {

    private static final XPathMatcher BEANS_MATCHER = new XPathMatcher("/beans");
    private static final String NS_SUN = "http://java.sun.com/xml/ns/javaee";
    private static final String NS_JCP = "http://xmlns.jcp.org/xml/ns/javaee";
    private static final String SUN_XSD = NS_SUN + "/beans_1_0.xsd";
    private static final String JCP_XSD_1_1 = NS_JCP + "/beans_1_1.xsd";
    private static final String JCP_XSD_2_0 = NS_JCP + "/beans_2_0.xsd";

    String displayName = "Change `beans.xml` `schemaLocation` to match XML namespace";

    String description = "Set the `schemaLocation` that corresponds to the `xmlns` set in `beans.xml` files.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new FindSourceFiles("**/beans.xml"), new XmlVisitor<ExecutionContext>() {
            @Override
            public Xml visitTag(Xml.Tag tag, ExecutionContext ctx) {
                Xml.Tag t = (Xml.Tag) super.visitTag(tag, ctx);
                if (BEANS_MATCHER.matches(getCursor())) {
                    Map<String, String> attributes = t.getAttributes().stream().collect(toMap(Xml.Attribute::getKeyAsString, Xml.Attribute::getValueAsString));
                    String xmlns = attributes.get("xmlns");
                    String schemaLocation = attributes.get("xsi:schemaLocation");
                    if (schemaLocation != null) {
                        String updated = schemaLocation;
                        if (NS_SUN.equalsIgnoreCase(xmlns)) {
                            updated = updateSchemaLocation(schemaLocation, NS_SUN, SUN_XSD);
                        } else if (NS_JCP.equalsIgnoreCase(xmlns)) {
                            // CDI 1.1 and 2.0 share this namespace
                            updated = "2.0".equals(attributes.get("version")) ?
                                    updateSchemaLocation(schemaLocation, NS_JCP, JCP_XSD_2_0, JCP_XSD_1_1) :
                                    updateSchemaLocation(schemaLocation, NS_JCP, JCP_XSD_1_1, JCP_XSD_2_0);
                        }
                        if (!updated.equals(schemaLocation)) {
                            doAfterVisit(new ChangeTagAttribute("beans", "xsi:schemaLocation", updated, null, null).getVisitor());
                        }
                    }
                }
                return t;
            }
        });
    }

    private static String updateSchemaLocation(String schemaLocation, String namespace, String xsd, String... otherValidXsds) {
        // Pairs of a namespace and the location of its schema
        String[] locations = schemaLocation.trim().split("\\s+");
        for (int i = 0; i + 1 < locations.length; i += 2) {
            if (namespace.equalsIgnoreCase(locations[i])) {
                String current = locations[i + 1];
                if (xsd.equalsIgnoreCase(current) || Arrays.stream(otherValidXsds).anyMatch(current::equalsIgnoreCase)) {
                    return schemaLocation;
                }
                locations[i + 1] = xsd;
                return String.join(" ", locations);
            }
        }
        return namespace + " " + xsd;
    }
}
