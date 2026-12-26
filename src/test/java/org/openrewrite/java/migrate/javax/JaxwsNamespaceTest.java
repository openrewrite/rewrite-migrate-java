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
package org.openrewrite.java.migrate.javax;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Parser;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.config.Environment;
import org.openrewrite.gradle.GradleParser;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.java.JavaParser;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.MavenParser;
import org.openrewrite.maven.tree.*;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.xml.tree.Xml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class JaxwsNamespaceTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanRuntimeClasspath("org.openrewrite.java.migrate.javax")
                .build().activateRecipes("org.openrewrite.java.migrate.javax.AddJaxwsDependencies"));
    }

    @CsvSource({"implementation,3.0.1", "implementation,4.0.2", "compileOnly,4.0.2", "runtimeOnly,4.0.2", "testImplementation,4.0.2"})
    @ParameterizedTest
    void retainJavaxCoordinateBesideTransitiveJakarta(String scope, String version) {
        ResolvedDependency modern = dependency("jakarta.xml.ws", "jakarta.xml.ws-api", version).withDepth(1);
        ResolvedDependency cxf = dependency("org.apache.cxf", "cxf-rt-frontend-jaxws", "4.1.2")
                .withDependencies(List.of(modern));
        var configuration = GradleDependencyConfiguration.builder().name("compileClasspath")
                .isTransitive(true).isCanBeResolved(true)
                .extendsFrom(List.of()).requested(List.of()).directResolved(List.of(cxf)).build();
        rewriteRun(buildGradle("""
                plugins { id 'java' }
                repositories { mavenCentral() }
                dependencies {
                    %s 'javax.xml.ws:jaxws-api:2.3.1'
                }
                """.formatted(scope), spec -> spec.markers(GradleProject.builder().name("app").path(":app")
                .nameToConfiguration(Map.of("compileClasspath", configuration)).build())));
    }

    @Test
    void readsUpdatedModelOfUntouchedChild() {
        var ctx = new InMemoryExecutionContext();
        List<Xml.Document> poms = MavenParser.builder().build().parseInputs(List.of(
                Parser.Input.fromString(Path.of("pom.xml"), """
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>example</groupId>
                          <artifactId>parent</artifactId>
                          <version>1</version>
                          <packaging>pom</packaging>
                          <modules><module>child</module></modules>
                        </project>
                        """),
                Parser.Input.fromString(Path.of("child/pom.xml"), """
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <parent>
                            <groupId>example</groupId>
                            <artifactId>parent</artifactId>
                            <version>1</version>
                          </parent>
                          <artifactId>child</artifactId>
                        </project>
                        """)), null, ctx).map(Xml.Document.class::cast).toList();
        Xml.Document parent = poms.getFirst();
        Xml.Document child = poms.get(1);
        MavenResolutionResult originalParent = parent.getMarkers().findFirst(MavenResolutionResult.class).orElseThrow();
        MavenResolutionResult originalChild = child.getMarkers().findFirst(MavenResolutionResult.class).orElseThrow();
        MavenResolutionResult updatedChild = originalChild.withDependencies(Map.of(Scope.Compile, List.of(
                dependency("jakarta.xml.ws", "jakarta.xml.ws-api", "4.0.2"),
                dependency("javax.xml.ws", "jaxws-api", "2.3.1"))));
        MavenExecutionContextView.view(ctx).updateResolutionResult(originalParent,
                originalParent.withModules(List.of(updatedChild)));

        Tree selected = new JaxwsNamespace(true).getVisitor().visit(child, ctx);
        Tree legacyAlreadyAvailable = new JaxwsNamespace(true, "ws").getVisitor().visit(child, ctx);

        assertThat(selected.getMarkers().findFirst(SearchResult.class)).isPresent();
        assertThat(legacyAlreadyAvailable).isSameAs(child);
        assertThat(child.getMarkers().findFirst(MavenResolutionResult.class)).containsSame(originalChild);
        assertThat(originalChild.getDependencies().values()).allMatch(List::isEmpty);
    }

    @Test
    void retainBothMavenNamespaces() {
        rewriteRun(pomXml(
                """
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>example</groupId>
                          <artifactId>app</artifactId>
                          <version>1</version>
                          <dependencies>
                            <dependency>
                              <groupId>jakarta.xml.ws</groupId>
                              <artifactId>jakarta.xml.ws-api</artifactId>
                              <version>4.0.2</version>
                            </dependency>
                            <dependency>
                              <groupId>javax.xml.ws</groupId>
                              <artifactId>jaxws-api</artifactId>
                              <version>2.3.1</version>
                              <scope>provided</scope>
                            </dependency>
                          </dependencies>
                        </project>
                        """));
    }


    @CsvSource({
            "jakarta.xml.ws,jakarta.xml.ws-api,2.3.3,false",
            "jakarta.xml.ws,jakarta.xml.ws-api,3.0.1,true",
            "jakarta.xml.ws,jakarta.xml.ws-api,4.0.2,true",
            "jakarta.jws,jakarta.jws-api,2.1.0,false",
            "jakarta.jws,jakarta.jws-api,3.0.0,true",
            "jakarta.xml.ws,unrelated,4.0.2,false",
            "unrelated,jakarta.xml.ws-api,4.0.2,false"
    })
    @ParameterizedTest
    void distinguishNamespaces(String group, String artifact, String version, boolean modern) {
        var configuration = GradleDependencyConfiguration.builder().name("compileClasspath")
                .isTransitive(true).isCanBeResolved(true)
                .extendsFrom(List.of()).requested(List.of()).directResolved(List.of(dependency(group, artifact, version))).build();
        GradleProject model = GradleProject.builder().name("app").path(":app")
                .nameToConfiguration(Map.of("compileClasspath", configuration)).build();
        SourceFile source = GradleParser.builder().build().parse("plugins { id 'java' }").findFirst().orElseThrow();
        source = source.withMarkers(source.getMarkers().add(model));
        Tree selected = new JaxwsNamespace(modern).getVisitor().visit(source, new InMemoryExecutionContext());
        Tree rejected = new JaxwsNamespace(!modern).getVisitor().visit(source, new InMemoryExecutionContext());
        assertThat(selected.getMarkers().findFirst(SearchResult.class)).isPresent();
        assertThat(rejected).isSameAs(source);
    }

    @Test
    void retainJavaxCoordinateWithManagedModernApi() {
        rewriteRun(pomXml(
                """
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>example</groupId>
                          <artifactId>app</artifactId>
                          <version>1</version>
                          <dependencyManagement>
                            <dependencies>
                              <dependency>
                                <groupId>jakarta.xml.ws</groupId>
                                <artifactId>jakarta.xml.ws-api</artifactId>
                                <version>4.0.2</version>
                              </dependency>
                            </dependencies>
                          </dependencyManagement>
                          <dependencies>
                            <dependency>
                              <groupId>javax.xml.ws</groupId>
                              <artifactId>jaxws-api</artifactId>
                              <version>2.3.1</version>
                              <scope>provided</scope>
                            </dependency>
                          </dependencies>
                        </project>
                        """));
    }

    @CsvSource({
            "javax.xml.ws,jaxws-api,2.3.1,javax.xml.ws.http.HTTPException",
            "javax.jws,javax.jws-api,1.1,javax.jws.WebService"
    })
    @ParameterizedTest
    void supplyJavaxApiWithoutReplacingModernApi(String group, String artifact, String version, String type) {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(
                        "package javax.xml.ws.http; public class HTTPException extends RuntimeException {}",
                        "package javax.jws; public @interface WebService {}")),
                mavenProject("app", srcMainJava(java("""
                        class Example {
                            %s error;
                        }
                        """.formatted(type))), pomXml("""
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>example</groupId>
                          <artifactId>app</artifactId>
                          <version>1</version>
                          <dependencies>
                            <dependency>
                              <groupId>jakarta.xml.ws</groupId>
                              <artifactId>jakarta.xml.ws-api</artifactId>
                              <version>4.0.2</version>
                            </dependency>
                          </dependencies>
                        </project>
                        """, """
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>example</groupId>
                          <artifactId>app</artifactId>
                          <version>1</version>
                          <dependencies>
                            <dependency>
                              <groupId>jakarta.xml.ws</groupId>
                              <artifactId>jakarta.xml.ws-api</artifactId>
                              <version>4.0.2</version>
                            </dependency>
                            <dependency>
                              <groupId>%s</groupId>
                              <artifactId>%s</artifactId>
                              <version>%s</version>
                            </dependency>
                          </dependencies>
                        </project>
                        """.formatted(group, artifact, version))));
    }


    @CsvSource({
            "jakarta.xml.ws,jakarta.xml.ws-api,4.0.2,jakarta.jws,jakarta.jws-api,2.1.0,javax.jws.WebService",
            "jakarta.jws,jakarta.jws-api,3.0.0,jakarta.xml.ws,jakarta.xml.ws-api,2.3.3,javax.xml.ws.http.HTTPException"
    })
    @ParameterizedTest
    void doNotDuplicateAnEquivalentLegacyApi(String modernGroup, String modernArtifact, String modernVersion,
                                             String legacyGroup, String legacyArtifact, String legacyVersion, String type) {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(
                        "package javax.xml.ws.http; public class HTTPException extends RuntimeException {}",
                        "package javax.jws; public @interface WebService {}")),
                mavenProject("app", srcMainJava(java("""
                        class Example {
                            %s legacy;
                        }
                        """.formatted(type))), pomXml("""
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>example</groupId>
                          <artifactId>app</artifactId>
                          <version>1</version>
                          <dependencies>
                            <dependency>
                              <groupId>%s</groupId>
                              <artifactId>%s</artifactId>
                              <version>%s</version>
                            </dependency>
                            <dependency>
                              <groupId>%s</groupId>
                              <artifactId>%s</artifactId>
                              <version>%s</version>
                            </dependency>
                          </dependencies>
                        </project>
                        """.formatted(modernGroup, modernArtifact, modernVersion, legacyGroup, legacyArtifact, legacyVersion))));
    }

    private static ResolvedDependency dependency(String group, String artifact, String version) {
        return ResolvedDependency.builder().gav(new ResolvedGroupArtifactVersion(null, group, artifact, version, null))
                .requested(Dependency.builder().gav(new GroupArtifactVersion(group, artifact, version)).build()).type("jar").build();
    }
}
