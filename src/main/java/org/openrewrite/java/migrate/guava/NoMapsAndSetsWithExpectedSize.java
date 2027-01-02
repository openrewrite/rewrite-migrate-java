/*
 * Copyright 2025 the original author or authors.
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

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaCoordinates;

public class NoMapsAndSetsWithExpectedSize extends Recipe {

    private static final MethodMatcher NEW_HASHMAP = new MethodMatcher("com.google.common.collect.Maps newHashMapWithExpectedSize(int)", false);
    private static final MethodMatcher NEW_LINKED_HASHMAP = new MethodMatcher("com.google.common.collect.Maps newLinkedHashMapWithExpectedSize(int)", false);
    private static final MethodMatcher NEW_HASHSET = new MethodMatcher("com.google.common.collect.Sets newHashSetWithExpectedSize(int)", false);
    private static final MethodMatcher NEW_LINKED_HASHSET = new MethodMatcher("com.google.common.collect.Sets newLinkedHashSetWithExpectedSize(int)", false);

    @Getter
    final String displayName = "Prefer JDK methods for Maps and Sets of an expected size";

    @Getter
    final String description = "Replace Guava's `Maps.newHashMapWithExpectedSize(int)`, `Maps.newLinkedHashMapWithExpectedSize(int)`, " +
            "`Sets.newHashSetWithExpectedSize(int)` and `Sets.newLinkedHashSetWithExpectedSize(int)` with the Java 19 " +
            "`HashMap.newHashMap(int)`, `LinkedHashMap.newLinkedHashMap(int)`, `HashSet.newHashSet(int)` and " +
            "`LinkedHashSet.newLinkedHashSet(int)`, which size the collection for the expected number of elements as Guava does.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(
                        new UsesJavaVersion<>(19),
                        Preconditions.or(
                                new UsesMethod<>(NEW_HASHMAP),
                                new UsesMethod<>(NEW_LINKED_HASHMAP),
                                new UsesMethod<>(NEW_HASHSET),
                                new UsesMethod<>(NEW_LINKED_HASHSET)
                        )
                ),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation j = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                        if (NEW_HASHMAP.matches(j)) {
                            maybeRemoveImport("com.google.common.collect.Maps");
                            maybeAddImport("java.util.HashMap");
                            JavaCoordinates coordinates = j.getCoordinates().replace();
                            J.MethodInvocation withSize = JavaTemplate.builder("HashMap.newHashMap(#{any(int)})")
                                    .imports("java.util.HashMap")
                                    .build()
                                    .apply(getCursor(), coordinates, j.getArguments().toArray());
                            return withSize.getPadding().withTypeParameters(j.getPadding().getTypeParameters());
                        }
                        if (NEW_LINKED_HASHMAP.matches(j)) {
                            maybeRemoveImport("com.google.common.collect.Maps");
                            maybeAddImport("java.util.LinkedHashMap");
                            JavaCoordinates coordinates = j.getCoordinates().replace();
                            J.MethodInvocation withSize = JavaTemplate.builder("LinkedHashMap.newLinkedHashMap(#{any(int)})")
                                    .imports("java.util.LinkedHashMap")
                                    .build()
                                    .apply(getCursor(), coordinates, j.getArguments().toArray());
                            return withSize.getPadding().withTypeParameters(j.getPadding().getTypeParameters());
                        }
                        if (NEW_HASHSET.matches(j)) {
                            maybeRemoveImport("com.google.common.collect.Sets");
                            maybeAddImport("java.util.HashSet");
                            JavaCoordinates coordinates = j.getCoordinates().replace();
                            J.MethodInvocation withSize = JavaTemplate.builder("HashSet.newHashSet(#{any(int)})")
                                    .imports("java.util.HashSet")
                                    .build()
                                    .apply(getCursor(), coordinates, j.getArguments().toArray());
                            return withSize.getPadding().withTypeParameters(j.getPadding().getTypeParameters());
                        }
                        if (NEW_LINKED_HASHSET.matches(j)) {
                            maybeRemoveImport("com.google.common.collect.Sets");
                            maybeAddImport("java.util.LinkedHashSet");
                            JavaCoordinates coordinates = j.getCoordinates().replace();
                            J.MethodInvocation withSize = JavaTemplate.builder("LinkedHashSet.newLinkedHashSet(#{any(int)})")
                                    .imports("java.util.LinkedHashSet")
                                    .build()
                                    .apply(getCursor(), coordinates, j.getArguments().toArray());
                            return withSize.getPadding().withTypeParameters(j.getPadding().getTypeParameters());
                        }
                        return j;
                    }
                }
        );
    }
}
