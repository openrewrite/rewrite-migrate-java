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
package org.openrewrite.java.migrate.guava;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

@Issue("https://github.com/openrewrite/rewrite-migrate-java/issues/434")
class PreferJavaUtilObjectsEqualsTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipeFromResources("org.openrewrite.java.migrate.guava.PreferJavaUtilObjectsEquals")
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "guava"))
                .beforeRecipe(GuavaEqualitySourceSet::attach)
                .cycles(2)
                .expectedCyclesThatMakeChanges(1);
    }

    @DocumentExample
    @Test
    void qualifyCallsInsidePublicEqualsOverride() {
        rewriteRun(
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class Value {
                                    Object left;
                                    Object right;

                                    @Override
                                    public boolean equals(Object other) {
                                        if (!(other instanceof Value)) {
                                            return false;
                                        }
                                        Value that = (Value) other;
                                        return equal(left, that.left) && equal(right, that.right);
                                    }
                                }
                                """,
                        """
                                class Value {
                                    Object left;
                                    Object right;

                                    @Override
                                    public boolean equals(Object other) {
                                        if (!(other instanceof Value)) {
                                            return false;
                                        }
                                        Value that = (Value) other;
                                        return java.util.Objects.equals(left, that.left) && java.util.Objects.equals(right, that.right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainExpressionQualifiedStaticCalls() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import com.google.common.base.Objects;

                                class QualifierEffects {
                                    static int evaluations;

                                    static Objects qualifier(boolean fail) {
                                        evaluations++;
                                        if (fail) {
                                            throw new IllegalStateException();
                                        }
                                        return null;
                                    }

                                    boolean compare(boolean fail, Object left, Object right) {
                                        return qualifier(fail).equal(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainCompilationUnitWithValueQualifiedCall() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import com.google.common.base.Objects;

                                import static com.google.common.base.Objects.equal;

                                class MixedQualifiers {
                                    Objects value;

                                    boolean compare(Object left, Object right) {
                                        return value.equal(left, right) || Objects.equal(left, right) || equal(left, right);
                                    }

                                    boolean compareNamedValue(Object left, Object right) {
                                        Objects Objects = null;
                                        return Objects.equal(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainQualifiedCallsWhenJavaPrefixIsShadowed() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import com.google.common.base.Objects;

                                class QualifiedPrefix {
                                    static Object java;

                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainQualifiedReferencesWhenJavaPrefixIsShadowed() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import com.google.common.base.Objects;

                                class ReferencePrefix {
                                    static class java {
                                    }

                                    interface Equality {
                                        boolean test(Object left, Object right);
                                    }

                                    Equality equality() {
                                        return Objects::equal;
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateQualifiedCallsBesideAnUnrelatedWildcard() {
        rewriteRun(
                // Originally unqualified calls keep their existing conservative wildcard guard.
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().matchByTypeNotName(false).build()),
                java(
                        """
                                import com.google.common.base.Objects;
                                import java.io.*;

                                class WildcardTarget {
                                    File file;

                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }
                                }
                                """,
                        """
                                import java.io.*;
                                import java.util.Objects;

                                class WildcardTarget {
                                    File file;

                                    boolean compare(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateQualifiedCallsWhenJavaPrefixIsNotNeeded() {
        rewriteRun(
                // An originally unqualified call still uses the existing Java-prefix guard.
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().matchByTypeNotName(false).build()),
                java(
                        """
                                import com.google.common.base.Objects;

                                class SimpleTarget {
                                    static Object java;

                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }
                                }
                                """,
                        """
                                import java.util.Objects;

                                class SimpleTarget {
                                    static Object java;

                                    boolean compare(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateQualifiedReferencesWhenJavaPrefixIsNotNeeded() {
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Objects;

                                class SimpleReferenceTarget {
                                    static class java {
                                    }

                                    interface Equality {
                                        boolean test(Object left, Object right);
                                    }

                                    Equality equality() {
                                        return Objects::equal;
                                    }
                                }
                                """,
                        """
                                import java.util.Objects;

                                class SimpleReferenceTarget {
                                    static class java {
                                    }

                                    interface Equality {
                                        boolean test(Object left, Object right);
                                    }

                                    Equality equality() {
                                        return Objects::equals;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateSafeCallsBesideShadowedCalls() {
        rewriteRun(
                // Preserve the existing guard for originally unqualified calls in the respelling check.
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().matchByTypeNotName(false).build()),
                java(
                        """
                                import com.google.common.base.Objects;

                                class MixedTargets {
                                    boolean shadowed(Object java, Object right) {
                                        return Objects.equal(java, right);
                                    }

                                    boolean safe(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Objects;

                                class MixedTargets {
                                    boolean shadowed(Object java, Object right) {
                                        return Objects.equal(java, right);
                                    }

                                    boolean safe(Object left, Object right) {
                                        return java.util.Objects.equals(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateSafeReferencesBesideShadowedReferences() {
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Objects;

                                class MixedReferenceTargets {
                                    interface Equality {
                                        boolean test(Object left, Object right);
                                    }

                                    static class Shadowed {
                                        static class java {
                                        }

                                        Equality equality() {
                                            return Objects::equal;
                                        }
                                    }

                                    Equality safe() {
                                        return Objects::equal;
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Objects;

                                class MixedReferenceTargets {
                                    interface Equality {
                                        boolean test(Object left, Object right);
                                    }

                                    static class Shadowed {
                                        static class java {
                                        }

                                        Equality equality() {
                                            return Objects::equal;
                                        }
                                    }

                                    Equality safe() {
                                        return java.util.Objects::equals;
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainFullQualifiersWithoutSourceSetTypeInformation() {
        rewriteRun(
                spec -> spec
                        .beforeRecipe(sources -> sources.replaceAll(source -> source.withMarkers(
                                source.getMarkers().removeByType(JavaSourceSet.class))))
                        .expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import com.google.common.base.Objects;

                                class MissingTypes {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainFullQualifiersWithDependencyOnlyTypeInformation() {
        rewriteRun(
                spec -> spec
                        .beforeRecipe(sources -> sources.replaceAll(source -> source.withMarkers(
                                source.getMarkers().computeByType(new JavaSourceSet(
                                                org.openrewrite.Tree.randomId(), "main", List.of(), Map.of()),
                                        (old, marker) -> marker))))
                        .expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import com.google.common.base.Objects;

                                class DependencyTypes {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateSimpleSelectorsWithoutSourceSetTypeInformation() {
        rewriteRun(
                spec -> spec.beforeRecipe(sources -> sources.replaceAll(source -> source.withMarkers(
                        source.getMarkers().removeByType(JavaSourceSet.class)))),
                java(
                        """
                                import com.google.common.base.Objects;

                                class MissingTypes {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }
                                }
                                """,
                        """
                                import java.util.Objects;

                                class MissingTypes {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateUnqualifiedCallsWhenOtherUsesEnableASimpleSelector() {
        rewriteRun(
                java(
                        """
                                package example;

                                class java {
                                }
                                """
                ),
                java(
                        """
                                package example;

                                import com.google.common.base.Objects;

                                import static com.google.common.base.Objects.equal;

                                class MixedPackagePrefix {
                                    boolean unsafe(Object left, Object right) {
                                        return equal(left, right);
                                    }

                                    boolean safe(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }
                                }
                                """,
                        """
                                package example;

                                import java.util.Objects;

                                class MixedPackagePrefix {
                                    boolean unsafe(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }

                                    boolean safe(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainUnqualifiedCallsWhenSourcePackageShadowsJavaPrefix() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                package example;

                                class java {
                                }
                                """
                ),
                java(
                        """
                                package example;

                                import static com.google.common.base.Objects.equal;

                                class UnqualifiedPackagePrefix {
                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainQualifiedCallsWhenDefaultPackageShadowsJavaPrefix() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                class java {
                                }
                                """
                ),
                java(
                        """
                                import com.google.common.base.Objects;

                                class DefaultPackagePrefix {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainQualifiedCallsWhenSourcePackageShadowsJavaPrefix() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                package example;

                                class java {
                                }
                                """
                ),
                java(
                        """
                                package example;

                                import com.google.common.base.Objects;

                                class PackagePrefix {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainQualifiedCallsWhenWildcardShadowsJavaPrefix() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                package names;

                                public class java {
                                }
                                """
                ),
                java(
                        """
                                import com.google.common.base.Objects;
                                import names.*;

                                class WildcardPrefix {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateQualifiedCallsBesideAnInaccessibleWildcardType() {
        rewriteRun(
                // Originally unqualified calls keep the existing wildcard guard.
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().matchByTypeNotName(false).build()),
                java(
                        """
                                package names;

                                class java {
                                }
                                """
                ),
                java(
                        """
                                import com.google.common.base.Objects;
                                import names.*;

                                class InaccessiblePrefix {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Objects;
                                import names.*;

                                class InaccessiblePrefix {
                                    boolean compare(Object left, Object right) {
                                        return java.util.Objects.equals(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateQualifiedCallsBesideAnUnrelatedPackageType() {
        rewriteRun(
                java(
                        """
                                package elsewhere;

                                public class java {
                                }
                                """
                ),
                java(
                        """
                                import com.google.common.base.Objects;

                                class UnrelatedPrefix {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Objects;

                                class UnrelatedPrefix {
                                    boolean compare(Object left, Object right) {
                                        return java.util.Objects.equals(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doNotRebindToLocalStaticEquals() {
        rewriteRun(
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class Comparison {
                                    final StringBuilder trace = new StringBuilder();

                                    static boolean equals(Object left, Object right) {
                                        return !java.util.Objects.equals(left, right);
                                    }

                                    Object argument(String label) {
                                        trace.append(label);
                                        return "same";
                                    }

                                    boolean compare() {
                                        return equal(argument("L"), argument("R"));
                                    }
                                }
                                """,
                        """
                                class Comparison {
                                    final StringBuilder trace = new StringBuilder();

                                    static boolean equals(Object left, Object right) {
                                        return !java.util.Objects.equals(left, right);
                                    }

                                    Object argument(String label) {
                                        trace.append(label);
                                        return "same";
                                    }

                                    boolean compare() {
                                        return java.util.Objects.equals(argument("L"), argument("R"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateQualifiedCallWithoutCollision() {
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Objects;

                                class Comparison {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }
                                }
                                """,
                        """
                                import java.util.Objects;

                                class Comparison {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainGuavaHashCodeAndMigrateMethodReference() {
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Objects;

                                import java.util.function.BiPredicate;

                                import static com.google.common.base.Objects.equal;

                                class Comparison {
                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }

                                    BiPredicate<Object, Object> comparator() {
                                        return Objects::equal;
                                    }
                                }
                                """,
                        """
                                import com.google.common.base.Objects;

                                import java.util.function.BiPredicate;

                                class Comparison {
                                    boolean compare(Object left, Object right) {
                                        return java.util.Objects.equals(left, right);
                                    }

                                    int hash(Object left, Object right) {
                                        return Objects.hashCode(left, right);
                                    }

                                    BiPredicate<Object, Object> comparator() {
                                        return java.util.Objects::equals;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainImportedApplicationObjects() {
        rewriteRun(
                java(
                        """
                                package application;

                                public class Objects {
                                    public static boolean equals(Object left, Object right) {
                                        return !java.util.Objects.equals(left, right);
                                    }
                                }
                                """
                ),
                java(
                        """
                                package example;

                                import application.Objects;

                                import static com.google.common.base.Objects.equal;

                                class Comparison {
                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }

                                    boolean applicationComparison(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """,
                        """
                                package example;

                                import application.Objects;

                                class Comparison {
                                    boolean compare(Object left, Object right) {
                                        return java.util.Objects.equals(left, right);
                                    }

                                    boolean applicationComparison(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void qualifyWhenEnclosingTypeIsNamedObjects() {
        rewriteRun(
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class Objects {
                                    static boolean equals(Object left, Object right) {
                                        return false;
                                    }

                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }
                                }
                                """,
                        """
                                class Objects {
                                    static boolean equals(Object left, Object right) {
                                        return false;
                                    }

                                    boolean compare(Object left, Object right) {
                                        return java.util.Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void leaveUnrelatedLocalEqualAndEqualsUntouched() {
        rewriteRun(
                java(
                        """
                                import com.google.common.base.Objects;

                                class Comparison {
                                    static boolean equal(Object left, Object right) {
                                        return false;
                                    }

                                    static boolean equals(Object left, Object right) {
                                        return true;
                                    }

                                    boolean applicationComparison(Object left, Object right) {
                                        return equal(left, right) || equals(left, right);
                                    }

                                    boolean guavaComparison(Object left, Object right) {
                                        return Objects.equal(left, right);
                                    }
                                }
                                """,
                        """
                                import java.util.Objects;

                                class Comparison {
                                    static boolean equal(Object left, Object right) {
                                        return false;
                                    }

                                    static boolean equals(Object left, Object right) {
                                        return true;
                                    }

                                    boolean applicationComparison(Object left, Object right) {
                                        return equal(left, right) || equals(left, right);
                                    }

                                    boolean guavaComparison(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void qualifyWhenAParameterIsNamedObjectsAndKeepJavaUtilOnlySource() {
        rewriteRun(
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class Comparison {
                                    static class LocalObjects {
                                        static boolean equals(Object left, Object right) {
                                            return false;
                                        }
                                    }

                                    boolean compare(Object left, Object right, LocalObjects Objects) {
                                        return equal(left, right);
                                    }
                                }
                                """,
                        """
                                class Comparison {
                                    static class LocalObjects {
                                        static boolean equals(Object left, Object right) {
                                            return false;
                                        }
                                    }

                                    boolean compare(Object left, Object right, LocalObjects Objects) {
                                        return java.util.Objects.equals(left, right);
                                    }
                                }
                                """
                ),
                java(
                        """
                                import java.util.Objects;

                                class JavaUtilOnlyComparison {
                                    boolean compare(Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void qualifyWhenANestedTypeIsNamedObjects() {
        rewriteRun(
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class Comparison {
                                    static class Objects {
                                        static boolean equals(Object left, Object right) {
                                            return false;
                                        }
                                    }

                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }
                                }
                                """,
                        """
                                class Comparison {
                                    static class Objects {
                                        static boolean equals(Object left, Object right) {
                                            return false;
                                        }
                                    }

                                    boolean compare(Object left, Object right) {
                                        return java.util.Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void leaveGuavaWhenJavaPackageNameIsShadowed() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class PrefixCase {
                                    static Object java;

                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainCuWhenJavaParameterShadowsExistingJdkUse() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import java.util.Objects;

                                import static com.google.common.base.Objects.equal;

                                class ParameterPrefix {
                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }

                                    boolean existingJavaComparison(Object java, Object left, Object right) {
                                        return Objects.equals(left, right);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainCuWhenJavaPrefixIsAType() {
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class NestedTypePrefix {
                                    static class java {
                                    }

                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }
                                }
                                """
                ),
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class LocalTypePrefix {
                                    boolean compare(Object left, Object right) {
                                        class java {
                                        }
                                        return equal(left, right);
                                    }
                                }
                                """
                ),
                java(
                        """
                                import static com.google.common.base.Objects.equal;

                                class GenericTypePrefix<java> {
                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }
                                }
                                """
                ),
                java(
                        """
                                package application;

                                public class java {
                                }
                                """
                ),
                java(
                        """
                                package example;

                                import application.java;

                                import static com.google.common.base.Objects.equal;

                                class ImportedTypePrefix {
                                    boolean compare(Object left, Object right) {
                                        return equal(left, right);
                                    }
                                }
                                """
                )
        );
    }
}
