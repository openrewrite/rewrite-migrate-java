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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AddImport;
import org.openrewrite.java.ChangeMethodName;
import org.openrewrite.java.ChangeMethodTargetToStatic;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.RemoveImport;
import org.openrewrite.java.VariableNameUtils;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;

public class GuavaObjectsEqualToJavaUtilObjectsEquals extends Recipe {
    private static final String GUAVA_EQUAL = "com.google.common.base.Objects equal(Object, Object)";
    private static final MethodMatcher GUAVA_EQUAL_MATCHER = new MethodMatcher(GUAVA_EQUAL);

    @Getter
    final String displayName = "Migrate Guava equality without static import collisions";

    @Getter
    final String description = "Qualify originally unqualified Guava equality calls before applying the existing " +
            "method migration. Retain source files with value-qualified equality calls and Java compilation units " +
            "whose originally unqualified calls need a shadowed Java package prefix. Keep qualified calls and " +
            "references only where their migrated qualifier would be shadowed or existing type information " +
            "cannot rule out a source-package type named java.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public Tree preVisit(Tree tree, ExecutionContext ctx) {
                stopAfterPreVisit();
                if (!(tree instanceof JavaSourceFile)) {
                    return tree;
                }
                boolean hasValueQualifiedCall = new JavaIsoVisitor<AtomicBoolean>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                        Expression select = method.getSelect();
                        if (GUAVA_EQUAL_MATCHER.matches(method) && select != null && !isGuavaTypeSelect(select)) {
                            found.set(true);
                        }
                        return found.get() ? method : super.visitMethodInvocation(method, found);
                    }
                }.reduce(tree, new AtomicBoolean()).get();
                if (hasValueQualifiedCall) {
                    // Both passes must be skipped together. Renaming alone would leave a nonexistent Guava method.
                    return tree;
                }
                Tree source = tree;
                if (tree instanceof J.CompilationUnit) {
                    J.CompilationUnit cu = (J.CompilationUnit) tree;
                    boolean hadUnqualifiedGuavaCall = new JavaIsoVisitor<AtomicBoolean>() {
                        @Override
                        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                            if (method.getSelect() == null && GUAVA_EQUAL_MATCHER.matches(method)) {
                                found.set(true);
                            }
                            return found.get() ? method : super.visitMethodInvocation(method, found);
                        }
                    }.reduce(cu, new AtomicBoolean()).get();
                    if (hadUnqualifiedGuavaCall) {
                        if (VariableNameUtils.findNamesInScope(getCursor()).contains("java") || hasJavaTypeName(cu)) {
                            return cu;
                        }
                        source = apply(new JavaIsoVisitor<ExecutionContext>() {
                            private final JavaTemplate equals = JavaTemplate.builder(
                                    "java.util.Objects.equals(#{any(java.lang.Object)}, #{any(java.lang.Object)})").build();
                            private boolean cleanupScheduled;

                            @Override
                            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                                if (m.getSelect() == null && GUAVA_EQUAL_MATCHER.matches(m)) {
                                    if (!cleanupScheduled) {
                                        doAfterVisit(new RemoveImport<ExecutionContext>("com.google.common.base.Objects.equal", true));
                                        cleanupScheduled = true;
                                    }
                                    J.MethodInvocation replacement = equals.apply(updateCursor(m), m.getCoordinates().replace(),
                                            m.getArguments().get(0), m.getArguments().get(1));
                                    return replacement.withId(m.getId());
                                }
                                return m;
                            }
                        }, cu, ctx);
                    }
                }
                // Keep the original migration for remaining Java calls/references and other JavaSourceFile kinds.
                // ignoreDefinition skips the entire declaring file, including calls in the method body.
                if (((JavaSourceFile) source).getTypesInUse().declaresMethod(GUAVA_EQUAL_MATCHER)) {
                    source = apply(new JavaIsoVisitor<ExecutionContext>() {
                        @Override
                        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                            J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                            return GUAVA_EQUAL_MATCHER.matches(m) ? m.withName(m.getName().withSimpleName("equals")) : m;
                        }

                        @Override
                        public J.MemberReference visitMemberReference(J.MemberReference reference, ExecutionContext ctx) {
                            J.MemberReference m = super.visitMemberReference(reference, ctx);
                            JavaType.Method type = m.getMethodType();
                            if (type == null || !GUAVA_EQUAL_MATCHER.matches(m)) {
                                return m;
                            }
                            return m.withReference(m.getReference().withSimpleName("equals"))
                              .withMethodType(type.withName("equals"));
                        }
                    }, source, ctx);
                } else {
                    source = apply(new ChangeMethodName(GUAVA_EQUAL, "equals", null, true).getVisitor(), source, ctx);
                }
                source = apply(new ChangeMethodTargetToStatic(
                        "com.google.common.base.Objects equals(Object, Object)", "java.util.Objects", null, null).getVisitor(), source, ctx);
                return tree instanceof J.CompilationUnit ? restoreShadowedQualifiers(tree, source, ctx) : source;
            }

            private Tree restoreShadowedQualifiers(Tree original, Tree migrated, ExecutionContext ctx) {
                Map<UUID, J> originalUses = new HashMap<>();
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        if (GUAVA_EQUAL_MATCHER.matches(method)) {
                            originalUses.put(method.getId(), method);
                        }
                        return super.visitMethodInvocation(method, ctx);
                    }

                    @Override
                    public J.MemberReference visitMemberReference(J.MemberReference reference, ExecutionContext ctx) {
                        if (GUAVA_EQUAL_MATCHER.matches(reference)) {
                            originalUses.put(reference.getId(), reference);
                        }
                        return super.visitMemberReference(reference, ctx);
                    }
                }.visit(original, ctx);
                Map<UUID, J> safeEdits = new HashMap<>();
                AtomicBoolean shadowed = new AtomicBoolean();
                AtomicBoolean retainedUnqualified = new AtomicBoolean();
                new JavaIsoVisitor<ExecutionContext>() {
                    private boolean packageTypesChecked;
                    private boolean packageShadowed;

                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        if (originalUses.containsKey(method.getId())) {
                            collect(method, method.getSelect());
                        }
                        return super.visitMethodInvocation(method, ctx);
                    }

                    @Override
                    public J.MemberReference visitMemberReference(J.MemberReference reference, ExecutionContext ctx) {
                        if (originalUses.containsKey(reference.getId())) {
                            collect(reference, reference.getContaining());
                        }
                        return super.visitMemberReference(reference, ctx);
                    }

                    private void collect(J use, Expression select) {
                        // Check the emitted spelling in this scope. A simple Objects selector does
                        // not use the java prefix, and a java declaration in another scope is harmless.
                        boolean fullPackagePrefix = select instanceof J.FieldAccess &&
                                ((J.FieldAccess) select).isFullyQualifiedClassReference("java.util.Objects");
                        if (fullPackagePrefix && !packageTypesChecked) {
                            packageShadowed = packageTypeShadowsJava((J.CompilationUnit) original, ctx);
                            packageTypesChecked = true;
                        }
                        Scope scope = Scope.at(getCursor());
                        if (fullPackagePrefix &&
                            (scope.lookup("java", Scope.Namespace.VARIABLE).isPresent() ||
                             scope.lookup("java", Scope.Namespace.TYPE).isPresent() || packageShadowed)) {
                            shadowed.set(true);
                            J before = originalUses.get(use.getId());
                            if (before instanceof J.MethodInvocation && ((J.MethodInvocation) before).getSelect() == null) {
                                retainedUnqualified.set(true);
                            }
                        } else {
                            safeEdits.put(use.getId(), use);
                        }
                    }

                }.visit(migrated, ctx);
                if (!shadowed.get()) {
                    return migrated;
                }
                if (safeEdits.isEmpty()) {
                    return original;
                }
                // Apply the safe edits to the original tree so retained uses and their parents
                // keep their identity. Keep nested edits by visiting arguments before replacing a call.
                J.CompilationUnit result = (J.CompilationUnit) apply(new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                        J.MethodInvocation after = (J.MethodInvocation) safeEdits.get(m.getId());
                        return after == null ? m : after.withArguments(m.getArguments());
                    }

                    @Override
                    public J.MemberReference visitMemberReference(J.MemberReference reference, ExecutionContext ctx) {
                        J.MemberReference m = super.visitMemberReference(reference, ctx);
                        J.MemberReference after = (J.MemberReference) safeEdits.get(m.getId());
                        return after == null ? m : after;
                    }
                }, original, ctx);
                result = result.withImports(((J.CompilationUnit) migrated).getImports());
                if (retainedUnqualified.get()) {
                    result = (J.CompilationUnit) apply(new AddImport<ExecutionContext>(
                            "com.google.common.base.Objects", "equal", false), result, ctx);
                }
                return result;
            }

            private boolean packageTypeShadowsJava(J.CompilationUnit cu, ExecutionContext ctx) {
                JavaSourceSet sourceSet = cu.getMarkers().findFirst(JavaSourceSet.class).orElse(null);
                if (sourceSet == null || JavaSourceSet.isDirty(ctx, cu)) {
                    return true;
                }
                Set<String> indexed = new HashSet<>();
                List<JavaType.FullyQualified> candidates = new ArrayList<>();
                for (JavaType.FullyQualified type : sourceSet.getClasspath()) {
                    indexed.add(type.getFullyQualifiedName());
                    if (type.getOwningClass() == null && "java".equals(type.getClassName())) {
                        candidates.add(type);
                    }
                }
                for (JavaType type : cu.getTypesInUse().getTypesInUse()) {
                    if (type instanceof JavaType.FullyQualified) {
                        JavaType.FullyQualified named = (JavaType.FullyQualified) type;
                        if (named.getOwningClass() == null && "java".equals(named.getClassName())) {
                            candidates.add(named);
                        }
                    }
                }
                String sourcePackage = cu.getPackageDeclaration() == null ? "" :
                        cu.getPackageDeclaration().getPackageName();
                for (JavaType.FullyQualified type : candidates) {
                    if (sourcePackage.equals(type.getPackageName())) {
                        return true;
                    }
                    if (type.hasFlags(Flag.Public) || type instanceof JavaType.ShallowClass) {
                        for (J.Import anImport : cu.getImports()) {
                            if (!anImport.isStatic() && "*".equals(anImport.getQualid().getSimpleName()) &&
                                type.getPackageName().equals(anImport.getPackageName())) {
                                return true;
                            }
                        }
                    }
                }
                // Dependency-only classpaths do not rule out unreferenced source-package types.
                // Retain full package qualifiers until this file's own types are indexed too.
                for (J.ClassDeclaration declaration : cu.getClasses()) {
                    if (declaration.getType() == null || !indexed.contains(declaration.getType().getFullyQualifiedName())) {
                        return true;
                    }
                }
                return false;
            }

            private boolean hasJavaTypeName(J.CompilationUnit cu) {
                return new JavaIsoVisitor<AtomicBoolean>() {
                    @Override
                    public J.Import visitImport(J.Import anImport, AtomicBoolean shadowed) {
                        // Only the covered JDK java.util wildcard is exempt. Other ordinary wildcards
                        // may expose a java type that is absent from used-type attribution.
                        if ("java".equals(anImport.getQualid().getSimpleName()) ||
                            !anImport.isStatic() && "*".equals(anImport.getQualid().getSimpleName()) &&
                            !"java.util".equals(anImport.getPackageName())) {
                            shadowed.set(true);
                        } else if (anImport.isStatic() && "*".equals(anImport.getQualid().getSimpleName())) {
                            checkMembers(anImport.getQualid().getTarget().getType(), shadowed);
                        }
                        return anImport;
                    }

                    @Override
                    public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration declaration, AtomicBoolean shadowed) {
                        if ("java".equals(declaration.getSimpleName())) {
                            shadowed.set(true);
                        }
                        checkMembers(declaration.getType(), shadowed);
                        return super.visitClassDeclaration(declaration, shadowed);
                    }

                    @Override
                    public J.NewClass visitNewClass(J.NewClass newClass, AtomicBoolean shadowed) {
                        if (newClass.getBody() != null) {
                            checkMembers(newClass.getType(), shadowed);
                        }
                        return super.visitNewClass(newClass, shadowed);
                    }

                    @Override
                    public J.TypeParameter visitTypeParameter(J.TypeParameter parameter, AtomicBoolean shadowed) {
                        if (parameter.getName() instanceof J.Identifier &&
                            "java".equals(((J.Identifier) parameter.getName()).getSimpleName())) {
                            shadowed.set(true);
                        }
                        return super.visitTypeParameter(parameter, shadowed);
                    }

                    private void checkMembers(JavaType type, AtomicBoolean shadowed) {
                        if (type instanceof JavaType.FullyQualified) {
                            ((JavaType.FullyQualified) type).getVisibleMembers().forEachRemaining(member -> {
                                if ("java".equals(member.getName())) {
                                    shadowed.set(true);
                                }
                            });
                        }
                    }
                }.reduce(cu, new AtomicBoolean()).get();
            }

            private Tree apply(TreeVisitor<?, ExecutionContext> visitor, Tree source, ExecutionContext ctx) {
                return visitor.visitNonNull(source, ctx, getCursor().getParentOrThrow());
            }

            private boolean isGuavaTypeSelect(Expression select) {
                if (select instanceof J.Identifier) {
                    J.Identifier identifier = (J.Identifier) select;
                    return identifier.getFieldType() == null && "Objects".equals(identifier.getSimpleName());
                }
                return select instanceof J.FieldAccess &&
                       ((J.FieldAccess) select).getName().getFieldType() == null &&
                       ((J.FieldAccess) select).isFullyQualifiedClassReference("com.google.common.base.Objects");
            }
        };
    }
}
