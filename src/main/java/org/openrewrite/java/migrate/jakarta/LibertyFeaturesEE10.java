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

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.xml.XPathMatcher;
import org.openrewrite.xml.XmlIsoVisitor;
import org.openrewrite.xml.tree.Xml;

import static java.util.Arrays.asList;

@Value
@EqualsAndHashCode(callSuper = false)
public class LibertyFeaturesEE10 extends Recipe {

    private static final XPathMatcher FEATURE = new XPathMatcher("/server/featureManager/feature");
    private static final XPathMatcher PLATFORM = new XPathMatcher("/server/featureManager/platform");
    private static final Pattern NAME_AND_VERSION = Pattern.compile("([a-zA-Z0-9]+)(?:-(\\d+\\.\\d+))?");

    /**
     * The feature for Jakarta EE 10 by the lower case name of the feature, and of those it was named before Jakarta EE 9.
     */
    private static final Map<String, String> EE10_FEATURES = new HashMap<>();

    static {
        // From the `WLP-Platform` and `WLP-AlsoKnownAs` headers of the feature manifests of Open Liberty
        addFeature("appAuthentication-3.0", "jaspic");
        addFeature("appAuthorization-2.1", "jacc");
        addFeature("appClientSupport-2.0");
        addFeature("appSecurity-5.0");
        addFeature("batch-2.1");
        addFeature("beanValidation-3.0");
        addFeature("cdi-4.0");
        addFeature("concurrent-3.0");
        addFeature("connectors-2.1", "jca");
        addFeature("enterpriseBeans-4.0", "ejb");
        addFeature("enterpriseBeansHome-4.0", "ejbHome");
        addFeature("enterpriseBeansLite-4.0", "ejbLite");
        addFeature("enterpriseBeansPersistentTimer-4.0", "ejbPersistentTimer");
        addFeature("enterpriseBeansRemote-4.0", "ejbRemote");
        addFeature("expressionLanguage-5.0", "el");
        addFeature("faces-4.0", "jsf");
        addFeature("facesContainer-4.0", "jsfContainer");
        addFeature("jakartaee-10.0", "javaee");
        // The versions before 4.2 do not run beside the features of Jakarta EE 10
        addFeature("jdbc-4.2");
        addFeature("jsonb-3.0");
        addFeature("jsonbContainer-3.0");
        addFeature("jsonp-2.1");
        addFeature("jsonpContainer-2.1");
        addFeature("mail-2.1", "javaMail");
        addFeature("managedBeans-2.0");
        addFeature("mdb-4.0");
        addFeature("messaging-3.1", "jms");
        addFeature("messagingClient-3.0", "wasJmsClient");
        addFeature("messagingSecurity-3.0", "wasJmsSecurity");
        addFeature("messagingServer-3.0", "wasJmsServer");
        addFeature("pages-3.1", "jsp");
        addFeature("persistence-3.1", "jpa");
        addFeature("persistenceContainer-3.1", "jpaContainer");
        addFeature("restfulWS-3.1", "jaxrs");
        addFeature("restfulWSClient-3.1", "jaxrsClient");
        addFeature("servlet-6.0");
        addFeature("webProfile-10.0");
        addFeature("websocket-2.1");
        addFeature("xmlBinding-4.0", "jaxb");
        addFeature("xmlWS-4.0", "jaxws");
    }

    private static void addFeature(String feature, String... formerNames) {
        EE10_FEATURES.put(feature.substring(0, feature.indexOf('-')).toLowerCase(Locale.ROOT), feature);
        for (String formerName : formerNames) {
            EE10_FEATURES.put(formerName.toLowerCase(Locale.ROOT), feature);
        }
    }

    String displayName = "Upgrade Liberty features to Jakarta EE 10";

    String description = "An application that uses `jakarta` packages does not run on a Liberty server that enables Java EE features " +
            "such as `jsp-2.3`, `jpa-2.1` or `jaxb-2.2`. This replaces the Java EE and Jakarta EE features and platforms " +
            "in the `<featureManager>` of `server.xml`, and of the files it includes, with the ones for Jakarta EE 10, such as `pages-3.1`, " +
            "`persistence-3.1` and `xmlBinding-4.0`. MicroProfile features are left as they are.";

    Set<String> tags = new LinkedHashSet<>(asList("jakarta", "liberty"));

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new XmlIsoVisitor<ExecutionContext>() {
            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                return document.getRoot() != null && "server".equals(document.getRoot().getName()) ?
                        super.visitDocument(document, ctx) : document;
            }

            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                if (FEATURE.matches(getCursor()) || PLATFORM.matches(getCursor())) {
                    String feature = tag.getValue().map(String::trim).orElse("");
                    String ee10Feature = upgradeToEE10(feature);
                    return feature.equals(ee10Feature) ? tag : tag.withValue(ee10Feature);
                }
                return super.visitTag(tag, ctx);
            }
        };
    }

    private static String upgradeToEE10(String feature) {
        Matcher matcher = NAME_AND_VERSION.matcher(feature);
        if (!matcher.matches()) {
            return feature;
        }
        String ee10Feature = EE10_FEATURES.get(matcher.group(1).toLowerCase(Locale.ROOT));
        if (ee10Feature == null) {
            return feature;
        }
        String version = matcher.group(2);
        int ee10Version = ee10Feature.indexOf('-') + 1;
        if (version == null) {
            // Liberty derives the version of such a feature from the platform or from the versions of other features
            String ee10Name = ee10Feature.substring(0, ee10Version - 1);
            return ee10Name.equalsIgnoreCase(feature) ? feature : ee10Name;
        }
        return Double.parseDouble(version) < Double.parseDouble(ee10Feature.substring(ee10Version)) ? ee10Feature : feature;
    }
}
