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
package org.openrewrite.java.migrate;

import java.util.Iterator;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.groovy.GroovyIsoVisitor;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.kotlin.KotlinIsoVisitor;
import org.openrewrite.kotlin.tree.K;
import org.openrewrite.maven.MavenIsoVisitor;
import org.openrewrite.xml.ChangeTagValueVisitor;
import org.openrewrite.xml.tree.Xml;

import static java.util.Collections.singletonList;

@EqualsAndHashCode(callSuper = false)
@Value
public class UpgradeKotlinJvmTargetVersion extends Recipe {

    // Gradle build scripts usually lack type attribution, so match by name + arity (matchUnknownTypes=true at call sites).
    private static final MethodMatcher KOTLIN_OPTIONS = new MethodMatcher("* kotlinOptions(..)");
    private static final MethodMatcher COMPILER_OPTIONS = new MethodMatcher("* compilerOptions(..)");
    private static final MethodMatcher JVM_TARGET_SET = new MethodMatcher("* set(..)");

    @Option(displayName = "Java version",
            description = "The Java version to align Kotlin's `jvmTarget` with.",
            example = "21")
    Integer version;

    String displayName = "Upgrade Kotlin `jvmTarget` to match the Java version";

    String description = "Align the Kotlin `jvmTarget` with the project's Java version so the Kotlin compiler emits " +
            "bytecode at the same level as `javac`. Covers `kotlin-maven-plugin` `<jvmTarget>` configuration and the " +
            "Gradle `kotlinOptions { jvmTarget = ... }` / `compilerOptions { jvmTarget = ... }` blocks (Groovy and " +
            "Kotlin DSL). Will not downgrade if the existing Kotlin target is higher than the requested version.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        String newVersion = version.toString();
        int target = version;
        // Each language visitor already accepts only its own source kind (the Maven visitor even narrows to actual
        // Maven poms), so route on `isAcceptable` rather than re-checking compilation-unit types here.
        TreeVisitor<?, ExecutionContext> maven = mavenVisitor(target);
        TreeVisitor<?, ExecutionContext> groovy = gradleGroovyVisitor(newVersion, target);
        TreeVisitor<?, ExecutionContext> kotlin = gradleKotlinDslVisitor(newVersion, target);
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof SourceFile) {
                    SourceFile sourceFile = (SourceFile) tree;
                    if (maven.isAcceptable(sourceFile, ctx)) {
                        return maven.visit(tree, ctx);
                    }
                    if (groovy.isAcceptable(sourceFile, ctx)) {
                        int effective = UpgradeGradleJavaVersion.targetFor(sourceFile, version, ctx);
                        return gradleGroovyVisitor(Integer.toString(effective), effective).visit(tree, ctx);
                    }
                    if (kotlin.isAcceptable(sourceFile, ctx)) {
                        int effective = UpgradeGradleJavaVersion.targetFor(sourceFile, version, ctx);
                        return gradleKotlinDslVisitor(Integer.toString(effective), effective).visit(tree, ctx);
                    }
                }
                return tree;
            }
        };
    }

    private static MavenIsoVisitor<ExecutionContext> mavenVisitor(int target) {
        return new MavenIsoVisitor<ExecutionContext>() {
            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                Xml.Tag t = super.visitTag(tag, ctx);
                if (!isPluginTag("org.jetbrains.kotlin", "kotlin-maven-plugin")) {
                    return t;
                }
                Xml.Tag jvmTarget = t.getChild("configuration")
                        .flatMap(config -> config.getChild("jvmTarget"))
                        .orElse(null);
                if (jvmTarget == null) {
                    return t;
                }
                Integer current = parseJvmTarget(jvmTarget.getValue().orElse(null));
                if (current == null || current >= target) {
                    return t;
                }
                return (Xml.Tag) new ChangeTagValueVisitor<>(jvmTarget, Integer.toString(target)).visitNonNull(t, ctx);
            }
        };
    }

    private static GroovyIsoVisitor<ExecutionContext> gradleGroovyVisitor(String newVersion, int target) {
        return new GroovyIsoVisitor<ExecutionContext>() {
            @Override
            public J.Assignment visitAssignment(J.Assignment assignment, ExecutionContext ctx) {
                J.Assignment a = super.visitAssignment(assignment, ctx);
                String block = kotlinCompilerBlockOfJvmTarget(a.getVariable(), getCursor());
                if (block == null) {
                    return a;
                }
                Expression rhs = a.getAssignment();
                if (rhs instanceof J.MethodInvocation && "fromTarget".equals(((J.MethodInvocation) rhs).getSimpleName())) {
                    return a.withAssignment(bumpedFromTarget((J.MethodInvocation) rhs, newVersion, target));
                }
                if (rhs instanceof J.FieldAccess && "compilerOptions".equals(block)) {
                    return a.withAssignment(bumpedJvmTargetFieldAccess((J.FieldAccess) rhs, newVersion, target));
                }
                if (!"kotlinOptions".equals(block)) {
                    return a;
                }
                if (rhs instanceof J.MethodInvocation) {
                    return a.withAssignment(bumpedJavaVersionToString((J.MethodInvocation) rhs, target));
                }
                if (!(rhs instanceof J.Literal)) {
                    return a;
                }
                J.Literal literal = (J.Literal) rhs;
                Object value = literal.getValue();
                if (!(value instanceof String)) {
                    return a;
                }
                Integer current = parseJvmTarget((String) value);
                if (current == null || current >= target) {
                    return a;
                }
                // Preserve the original quote style (Groovy allows both ' and ").
                String original = literal.getValueSource();
                char quote = StringUtils.isNotEmpty( original ) ? original.charAt(0) : '\'';
                return a.withAssignment(literal
                        .withValue(newVersion)
                        .withValueSource(quote + newVersion + quote));
            }
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                if (!JVM_TARGET_SET.matches(mi, true) || mi.getArguments().size() != 1 ||
                    !"compilerOptions".equals(kotlinCompilerBlockOfJvmTarget(mi.getSelect(), getCursor()))) {
                    return mi;
                }
                return mi.withArguments(singletonList(bumpedJvmTarget(mi.getArguments().get(0), newVersion, target)));
            }

        };
    }

    private static KotlinIsoVisitor<ExecutionContext> gradleKotlinDslVisitor(String newVersion, int target) {
        return new KotlinIsoVisitor<ExecutionContext>() {
            @Override
            public J.Assignment visitAssignment(J.Assignment assignment, ExecutionContext ctx) {
                J.Assignment a = super.visitAssignment(assignment, ctx);
                String block = kotlinCompilerBlockOfJvmTarget(a.getVariable(), getCursor());
                if (block == null) {
                    return a;
                }
                Expression rhs = a.getAssignment();
                if (rhs instanceof J.MethodInvocation && "fromTarget".equals(((J.MethodInvocation) rhs).getSimpleName())) {
                    return a.withAssignment(bumpedFromTarget((J.MethodInvocation) rhs, newVersion, target));
                }
                if (rhs instanceof K.StringTemplate && "kotlinOptions".equals(block)) {
                    K.StringTemplate template = (K.StringTemplate) rhs;
                    if (target > 8 && template.getStrings().size() == 2 &&
                        template.getStrings().get(0) instanceof J.Literal &&
                        "1.".equals(((J.Literal) template.getStrings().get(0)).getValue()) &&
                        template.getStrings().get(1) instanceof K.StringTemplate.Expression) {
                        J expression = ((K.StringTemplate.Expression) template.getStrings().get(1)).getTree();
                        if (expression instanceof J.Identifier && modernLanguageVersionVariable(
                            getCursor().firstEnclosing(K.CompilationUnit.class), ((J.Identifier) expression).getSimpleName())) {
                            return a.withAssignment(template.withStrings(singletonList(template.getStrings().get(1))));
                        }
                    }
                }
                if (rhs instanceof J.MethodInvocation && "kotlinOptions".equals(block)) {
                    return a.withAssignment(bumpedJavaVersionToString((J.MethodInvocation) rhs, target));
                }
                if (rhs instanceof J.Literal) {
                    // A string-literal `jvmTarget` is only valid in the legacy `kotlinOptions` block. Inside
                    // `compilerOptions` it is `Property<JvmTarget>` and a String assignment does not compile, so
                    // leave such (already-invalid) input untouched — `UseJvmTargetProviderSyntax` converts it.
                    if ("kotlinOptions".equals(block)) {
                        return bumpLiteralAssignment(a, (J.Literal) rhs, newVersion, target);
                    }
                    return a;
                }
                if (rhs instanceof J.FieldAccess) {
                    J.FieldAccess fa = (J.FieldAccess) rhs;
                    J.FieldAccess bumped = bumpedJvmTargetFieldAccess(fa, newVersion, target);
                    return bumped == fa ? a : a.withAssignment(bumped);
                }
                return a;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                // Match the Provider-style setter `jvmTarget.set(JvmTarget.JVM_X)`.
                if (!JVM_TARGET_SET.matches(mi, true) || mi.getArguments().size() != 1 ||
                    kotlinCompilerBlockOfJvmTarget(mi.getSelect(), getCursor()) == null) {
                    return mi;
                }
                return mi.withArguments(singletonList(bumpedJvmTarget(mi.getArguments().get(0), newVersion, target)));
            }
        };
    }

    private static boolean modernLanguageVersionVariable(K.@Nullable CompilationUnit cu, String name) {
        if (cu == null) {
            return false;
        }
        int[] declarations = {0};
        boolean[] modern = {false};
        new KotlinIsoVisitor<Integer>() {
            @Override
            public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, Integer p) {
                if (name.equals(variable.getSimpleName())) {
                    declarations[0]++;
                    Expression init = variable.getInitializer();
                    if (init instanceof J.MethodInvocation) {
                        J.MethodInvocation mi = (J.MethodInvocation) init;
                        if ("of".equals(mi.getSimpleName()) && mi.getSelect() instanceof J.Identifier &&
                            "JavaLanguageVersion".equals(((J.Identifier) mi.getSelect()).getSimpleName()) &&
                            mi.getArguments().size() == 1 && mi.getArguments().get(0) instanceof J.Literal) {
                            Object value = ((J.Literal) mi.getArguments().get(0)).getValue();
                            modern[0] = value instanceof Integer && (Integer) value > 8;
                        }
                    }
                }
                return super.visitVariable(variable, p);
            }
        }.visit(cu, 0);
        return declarations[0] == 1 && modern[0];
    }

    /**
     * The Kotlin compile-config block that a reference to `jvmTarget` belongs to: the enclosing one for a plain
     * `jvmTarget`, or the one it is selected from, as in `kotlinOptions.jvmTarget`. {@code null} for anything else.
     */
    private static @Nullable String kotlinCompilerBlockOfJvmTarget(@Nullable Expression reference, Cursor cursor) {
        if (reference instanceof J.Identifier) {
            return "jvmTarget".equals(((J.Identifier) reference).getSimpleName()) ? enclosingKotlinCompilerBlock(cursor) : null;
        }
        if (!(reference instanceof J.FieldAccess) || !"jvmTarget".equals(((J.FieldAccess) reference).getSimpleName())) {
            return null;
        }
        Expression options = ((J.FieldAccess) reference).getTarget();
        String name = options instanceof J.Identifier ? ((J.Identifier) options).getSimpleName() :
                options instanceof J.FieldAccess ? ((J.FieldAccess) options).getSimpleName() : null;
        return "kotlinOptions".equals(name) || "compilerOptions".equals(name) ? name : null;
    }

    private static Expression bumpedJvmTarget(Expression value, String newVersion, int target) {
        if (value instanceof J.FieldAccess) {
            return bumpedJvmTargetFieldAccess((J.FieldAccess) value, newVersion, target);
        }
        return value instanceof J.MethodInvocation ? bumpedFromTarget((J.MethodInvocation) value, newVersion, target) : value;
    }

    /**
     * If the invocation is {@code JvmTarget.fromTarget("X")} with X less than {@code target}, return it with the
     * bumped version. Returns the original instance unchanged otherwise.
     */
    private static J.MethodInvocation bumpedFromTarget(J.MethodInvocation mi, String newVersion, int target) {
        if (!"fromTarget".equals(mi.getSimpleName()) || !isJvmTargetClass(mi.getSelect()) ||
            mi.getArguments().size() != 1 || !(mi.getArguments().get(0) instanceof J.Literal)) {
            return mi;
        }
        J.Literal literal = (J.Literal) mi.getArguments().get(0);
        Integer current = literal.getValue() instanceof String ? parseJvmTarget((String) literal.getValue()) : null;
        if (current == null || current >= target || StringUtils.isBlank(literal.getValueSource())) {
            return mi;
        }
        char quote = literal.getValueSource().charAt(0);
        return mi.withArguments(singletonList(literal.withValue(newVersion).withValueSource(quote + newVersion + quote)));
    }

    private static boolean isJvmTargetClass(@Nullable Expression expression) {
        return expression instanceof J.Identifier && "JvmTarget".equals(((J.Identifier) expression).getSimpleName()) ||
               expression instanceof J.FieldAccess && "JvmTarget".equals(((J.FieldAccess) expression).getSimpleName());
    }

    /**
     * The simple name of the nearest enclosing Kotlin compile-config DSL block (`kotlinOptions` or
     * `compilerOptions`), or {@code null} if there is none. Gradle build scripts lack type attribution, so the
     * enclosing block is matched by name (matchUnknownTypes=true), the same approach
     * `org.openrewrite.gradle.UpdateJavaCompatibility` uses for `java { }` / `sourceCompatibility`.
     * <p>
     * The distinction matters: `jvmTarget` is a `String` in the legacy `kotlinOptions` DSL but a
     * `Property<JvmTarget>` in `compilerOptions`, so a string-literal value is only valid under `kotlinOptions`.
     */
    private static @Nullable String enclosingKotlinCompilerBlock(Cursor cursor) {
        Iterator<Object> path = cursor.getPath();
        while (path.hasNext()) {
            Object o = path.next();
            if (o instanceof J.MethodInvocation) {
                J.MethodInvocation mi = (J.MethodInvocation) o;
                if (KOTLIN_OPTIONS.matches(mi, true)) {
                    return "kotlinOptions";
                }
                if (COMPILER_OPTIONS.matches(mi, true)) {
                    return "compilerOptions";
                }
            }
        }
        return null;
    }

    private static J.Assignment bumpLiteralAssignment(J.Assignment a, J.Literal literal, String newVersion, int target) {
        Object value = literal.getValue();
        if (!(value instanceof String)) {
            return a;
        }
        Integer current = parseJvmTarget((String) value);
        if (current == null || current >= target) {
            return a;
        }
        return a.withAssignment(literal
                .withValue(newVersion)
                .withValueSource("\"" + newVersion + "\""));
    }

    /**
     * If the invocation is {@code JavaVersion.VERSION_X.toString()}, the `String` form of the legacy
     * {@code kotlinOptions} `jvmTarget`, with X less than {@code target}, return it with the bumped constant.
     * Returns the original instance unchanged otherwise.
     */
    private static J.MethodInvocation bumpedJavaVersionToString(J.MethodInvocation mi, int target) {
        if (!"toString".equals(mi.getSimpleName()) || !(mi.getSelect() instanceof J.FieldAccess) ||
            mi.getArguments().stream().anyMatch(arg -> !(arg instanceof J.Empty))) {
            return mi;
        }
        J.FieldAccess constant = (J.FieldAccess) mi.getSelect();
        if (!(constant.getTarget() instanceof J.Identifier) ||
            !"JavaVersion".equals(((J.Identifier) constant.getTarget()).getSimpleName()) ||
            !constant.getSimpleName().startsWith("VERSION_")) {
            return mi;
        }
        // "VERSION_1_8" and "VERSION_11" normalize to "1.8" and "11"
        Integer current = parseJvmTarget(constant.getSimpleName().substring("VERSION_".length()).replace('_', '.'));
        if (current == null || current >= target) {
            return mi;
        }
        String bumped = target <= 8 ? "VERSION_1_" + target : "VERSION_" + target;
        return mi.withSelect(constant.withName(constant.getName().withSimpleName(bumped)));
    }

    /**
     * If the FieldAccess is a {@code JvmTarget.JVM_X} reference with X less than {@code target},
     * return a new FieldAccess with the bumped enum name. Returns the original instance unchanged otherwise.
     */
    private static J.FieldAccess bumpedJvmTargetFieldAccess(J.FieldAccess fa, String newVersion, int target) {
        if (!isJvmTargetClass(fa.getTarget())) {
            return fa;
        }
        String enumName = fa.getSimpleName();
        if (!enumName.startsWith("JVM_")) {
            return fa;
        }
        // Enum constants spell the version with underscores ("JVM_1_8", "JVM_11"); normalize to the dotted/plain
        // form parseJvmTarget understands ("1.8", "11").
        Integer current = parseJvmTarget(enumName.substring("JVM_".length()).replace('_', '.'));
        if (current == null || current >= target) {
            return fa;
        }
        return fa.withName(fa.getName().withSimpleName("JVM_" + newVersion));
    }

    /**
     * Parse a Kotlin {@code jvmTarget} string ("1.8", "11", "21") to the corresponding major Java version.
     * Returns {@code null} if the value cannot be parsed (do-no-harm).
     */
    private static @Nullable Integer parseJvmTarget(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if ("1.8".equals(trimmed)) {
            return 8;
        }
        try {
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
