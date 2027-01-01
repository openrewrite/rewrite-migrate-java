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
package org.openrewrite.java.migrate.util;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;

import static java.util.Collections.singletonList;

public class UseMapOf extends Recipe {
    private static final MethodMatcher NEW_HASH_MAP = new MethodMatcher("java.util.HashMap <constructor>()", true);
    private static final MethodMatcher MAP_PUT = new MethodMatcher("java.util.Map put(..)", true);

    private static final String PROSE_REWRITES_KEY = "use-map-of.prose-rewrites";

    private static final int DEFAULT_MAX_ENTRIES = 50;

    @Option(displayName = "Maximum entries",
            description = "The maximum number of entries a map may have to be rewritten to `Map.of(..)` or " +
                    "`Map.ofEntries(..)`. Maps with more entries are left unchanged, because javac's generic " +
                    "type inference on the resulting varargs call degrades badly. The default value is 50.",
            example = "50",
            required = false)
    @Nullable
    Integer maxEntries;

    @Getter
    final String displayName = "Prefer `Map.of(..)`";

    @Getter
    final String description = "Prefer `Map.of(..)` instead of using `java.util.Map#put(..)` in Java 10 or higher. " +
            "Two input shapes are recognised:\n\n" +
            "- Anonymous-class initialization (`new HashMap<>() {{ put(k, v); ... }}`), which is replaced " +
            "wholesale with `Map.of(k, v, ...)` (or `Map.ofEntries(...)` past ten entries) — immutable result.\n" +
            "- A `new HashMap<>()` declaration followed by a chain of `target.put(k, v)` statements, " +
            "which is collapsed to `new HashMap<>(Map.of(..))` (or `new HashMap<>(Map.ofEntries(..))`) — " +
            "preserving the mutable `HashMap`.";

    public UseMapOf() {
        this(null);
    }

    public UseMapOf(@Nullable Integer maxEntries) {
        this.maxEntries = maxEntries;
    }

    private int effectiveMaxEntries() {
        return maxEntries == null ? DEFAULT_MAX_ENTRIES : maxEntries;
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(
                        new UsesJavaVersion<>(10),
                        new UsesMethod<>(NEW_HASH_MAP)),
                new JavaVisitor<ExecutionContext>() {
                    @Override
                    public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                        J.NewClass n = (J.NewClass) super.visitNewClass(newClass, ctx);

                        // Prose-pattern: see if visitBlock decided this initializer should be wrapped
                        // with `new HashMap<>(Map.of(..))` or `new HashMap<>(Map.ofEntries(..))`.
                        Map<UUID, List<J.MethodInvocation>> rewrites = getCursor().getNearestMessage(PROSE_REWRITES_KEY);
                        if (rewrites != null) {
                            List<J.MethodInvocation> puts = rewrites.get(n.getId());
                            if (puts != null) {
                                boolean useEntries = puts.size() > 10;
                                List<Expression> args = new ArrayList<>();
                                StringJoiner inner = useEntries ?
                                        new StringJoiner(", ", "Map.ofEntries(", ")") :
                                        new StringJoiner(", ", "Map.of(", ")");
                                for (J.MethodInvocation put : puts) {
                                    for (Expression arg : put.getArguments()) {
                                        args.add(arg.unwrap());
                                    }
                                    if (useEntries) {
                                        inner.add("Map.entry(#{any()}, #{any()})");
                                    } else {
                                        inner.add("#{any()}");
                                        inner.add("#{any()}");
                                    }
                                }
                                String src = "new HashMap<>(" + inner + ")";
                                maybeAddImport("java.util.Map");
                                J applied = JavaTemplate.builder(src)
                                        .contextSensitive()
                                        .imports("java.util.HashMap", "java.util.Map")
                                        .build()
                                        .apply(updateCursor(n), n.getCoordinates().replace(), args.toArray());
                                // Reattach each put's prefix so the entries land one-per-line and any
                                // leading comments survive, then autoformat to nest the indentation.
                                return autoFormat(reattachPairPrefixes(applied, puts, useEntries), ctx);
                            }
                        }

                        // Anonymous-class form (original UseMapOf logic, unchanged).
                        J.Block body = n.getBody();
                        if (NEW_HASH_MAP.matches(n) && body != null && body.getStatements().size() == 1 &&
                                TypeUtils.isOfClassType(n.getClazz() != null ? n.getClazz().getType() : null, "java.util.HashMap")) {
                            Statement statement = body.getStatements().get(0);
                            if (statement instanceof J.Block) {
                                // Skip when the result is assigned to a concrete `HashMap` declared type rather
                                // than `Map`: the immutable `Map.of(..)` is not assignable to `HashMap`, and
                                // `HashMap`-only methods may be invoked on the variable later (issue #1148).
                                if (isAssignedToConcreteHashMap()) {
                                    return n;
                                }
                                // Skip when `Map.of(..)` can't hold what the braces put into the map
                                if (DoubleBraceInitialization.arguments(n, getCursor(), MAP_PUT, 2) == null) {
                                    return n;
                                }
                                List<Statement> putStatements = ((J.Block) statement).getStatements();
                                if (putStatements.size() > effectiveMaxEntries()) {
                                    // Larger maps are left unchanged: the generated `Map.ofEntries(..)` varargs
                                    // call makes javac's generic type inference degrade badly (issue #1310).
                                    return n;
                                }
                                List<Expression> args = new ArrayList<>();
                                boolean useEntries = putStatements.size() > 10;
                                StringJoiner template = useEntries ?
                                        new StringJoiner(", ", "Map.ofEntries(", ")") :
                                        new StringJoiner(", ", "Map.of(", ")");
                                for (Statement stat : putStatements) {
                                    if (!(stat instanceof J.MethodInvocation) || !MAP_PUT.matches((Expression) stat)) {
                                        return n;
                                    }
                                    J.MethodInvocation put = (J.MethodInvocation) stat;
                                    for (Expression arg : put.getArguments()) {
                                        if (J.Literal.isLiteralValue(arg, null)) {
                                            return n;
                                        }
                                    }
                                    args.addAll(put.getArguments());
                                    if (useEntries) {
                                        template.add("Map.entry(#{any()}, #{any()})");
                                    } else {
                                        template.add("#{any()}");
                                        template.add("#{any()}");
                                    }
                                }

                                maybeRemoveImport("java.util.HashMap");
                                maybeAddImport("java.util.Map");
                                J applied = JavaTemplate.builder(template.toString())
                                        .contextSensitive()
                                        .imports("java.util.Map")
                                        .build()
                                        .apply(updateCursor(n), n.getCoordinates().replace(), args.toArray());
                                if (putStatements.size() > 1 && applied instanceof J.MethodInvocation) {
                                    J.MethodInvocation mapCall = (J.MethodInvocation) applied;
                                    List<Expression> mapArgs = mapCall.getArguments();
                                    List<Expression> withPrefixes = new ArrayList<>(mapArgs.size());
                                    int step = useEntries ? 1 : 2;
                                    for (int i = 0; i < mapArgs.size(); i++) {
                                        Expression arg = mapArgs.get(i);
                                        if (i % step == 0) {
                                            arg = arg.withPrefix(putStatements.get(i / step).getPrefix());
                                        }
                                        withPrefixes.add(arg);
                                    }
                                    return mapCall.withArguments(withPrefixes);
                                }
                                return applied;
                            }
                        }

                        return n;
                    }

                    /**
                     * Re-applies the absorbed put statements' prefixes to the generated
                     * {@code new HashMap<>(Map.of(..))} / {@code new HashMap<>(Map.ofEntries(..))} so each
                     * pair keeps its own line and any leading comments. {@code puts} holds one invocation
                     * per pair, in order; for {@code Map.of} every other argument (the keys, at even
                     * indices) takes a prefix, while for {@code Map.ofEntries} every {@code Map.entry(..)}
                     * argument does.
                     */
                    private J reattachPairPrefixes(J applied, List<J.MethodInvocation> puts, boolean useEntries) {
                        if (!(applied instanceof J.NewClass)) {
                            return applied;
                        }
                        J.NewClass nc = (J.NewClass) applied;
                        if (nc.getArguments().size() != 1 || !(nc.getArguments().get(0) instanceof J.MethodInvocation)) {
                            return applied;
                        }
                        J.MethodInvocation mapCall = (J.MethodInvocation) nc.getArguments().get(0);
                        List<Expression> mapArgs = mapCall.getArguments();
                        int step = useEntries ? 1 : 2;
                        List<Expression> withPrefixes = new ArrayList<>(mapArgs.size());
                        for (int i = 0; i < mapArgs.size(); i++) {
                            Expression arg = mapArgs.get(i);
                            if (i % step == 0) {
                                arg = arg.withPrefix(puts.get(i / step).getPrefix());
                            }
                            withPrefixes.add(arg);
                        }
                        return nc.withArguments(singletonList(mapCall.withArguments(withPrefixes)));
                    }

                    /**
                     * Returns {@code true} when the {@code new HashMap<>() {{ ... }}} currently being visited is
                     * the initializer of a variable whose declared type is the concrete {@code java.util.HashMap}
                     * rather than the {@code Map} interface. In that case the immutable {@code Map.of(..)} result
                     * would not be assignable, and {@code HashMap}-specific methods may be used later, so the
                     * rewrite is skipped (issue #1148).
                     */
                    private boolean isAssignedToConcreteHashMap() {
                        Object parent = getCursor().getParentTreeCursor().getValue();
                        return parent instanceof J.VariableDeclarations.NamedVariable &&
                                TypeUtils.isOfClassType(((J.VariableDeclarations.NamedVariable) parent).getType(), "java.util.HashMap");
                    }

                    @Override
                    public J visitBlock(J.Block block, ExecutionContext ctx) {
                        Map<UUID, List<J.MethodInvocation>> rewrites = new HashMap<>();
                        Set<UUID> absorbedPutIds = new HashSet<>();
                        identifyProseRewrites(block, rewrites, absorbedPutIds);

                        if (!rewrites.isEmpty()) {
                            getCursor().putMessage(PROSE_REWRITES_KEY, rewrites);
                        }

                        J.Block b = (J.Block) super.visitBlock(block, ctx);

                        // Post-pass: drop the now-absorbed `put(..)` statements from the block.
                        return b.withStatements(ListUtils.filter(b.getStatements(), s -> !absorbedPutIds.contains(s.getId())));
                    }

                    /**
                     * Walk the block's statements looking for:
                     * <pre>
                     *     Map&lt;K, V&gt; name = new HashMap&lt;&gt;();
                     *     name.put(k1, v1);
                     *     name.put(k2, v2);
                     *     ...
                     * </pre>
                     * For each such sequence with at least two puts, record
                     * (initializer UUID, the absorbed {@code put(..)} invocations in order) in
                     * {@code rewrites} and the absorbed put statement UUIDs in {@code absorbedPutIds}.
                     */
                    private void identifyProseRewrites(
                            J.Block block,
                            Map<UUID, List<J.MethodInvocation>> rewrites,
                            Set<UUID> absorbedPutIds) {
                        List<Statement> stmts = block.getStatements();
                        int i = 0;
                        while (i < stmts.size()) {
                            Statement stmt = stmts.get(i);
                            if (!(stmt instanceof J.VariableDeclarations)) {
                                i++;
                                continue;
                            }
                            J.VariableDeclarations decl = (J.VariableDeclarations) stmt;
                            String targetName = matchingTargetName(decl);
                            if (targetName == null) {
                                i++;
                                continue;
                            }
                            J.NewClass initializer = (J.NewClass) decl.getVariables().get(0).getInitializer();

                            List<J.MethodInvocation> puts = new ArrayList<>();
                            List<UUID> absorbedHere = new ArrayList<>();
                            int j = i + 1;
                            while (j < stmts.size()) {
                                Statement next = stmts.get(j);
                                List<Expression> kv = matchPutCallOn(next, targetName);
                                if (kv == null) {
                                    break;
                                }
                                if (expressionReferences(kv.get(0), targetName) ||
                                        expressionReferences(kv.get(1), targetName)) {
                                    break;
                                }
                                puts.add((J.MethodInvocation) next);
                                absorbedHere.add(next.getId());
                                j++;
                            }
                            if (puts.size() >= 2 && puts.size() <= effectiveMaxEntries() && initializer != null) {
                                rewrites.put(initializer.getId(), puts);
                                absorbedPutIds.addAll(absorbedHere);
                                i = j;
                            } else {
                                i++;
                            }
                        }
                    }

                    /**
                     * Returns the variable name if {@code decl} is a single-variable, parameterized
                     * {@code Map<K, V>} declaration whose initializer is a no-arg {@code new HashMap<>()}
                     * with no anonymous-class body. Returns {@code null} otherwise.
                     */
                    private String matchingTargetName(J.VariableDeclarations decl) {
                        if (decl.getVariables().size() != 1) {
                            return null;
                        }
                        if (!(decl.getTypeExpression() instanceof J.ParameterizedType)) {
                            return null;
                        }
                        J.VariableDeclarations.NamedVariable nv = decl.getVariables().get(0);
                        if (!(nv.getInitializer() instanceof J.NewClass)) {
                            return null;
                        }
                        J.NewClass nc = (J.NewClass) nv.getInitializer();
                        if (!NEW_HASH_MAP.matches(nc)) {
                            return null;
                        }
                        // Skip `HashMap` subclasses like `LinkedHashMap`/`TreeMap`: `Map.of(..)` makes no
                        // iteration-order guarantee, so absorbing their `put(..)` chain would silently drop
                        // the ordering contract the original code relied on (issue #1163, matching #1113).
                        if (!TypeUtils.isOfClassType(nc.getClazz() != null ? nc.getClazz().getType() : null, "java.util.HashMap")) {
                            return null;
                        }
                        if (nc.getBody() != null) {
                            return null;
                        }
                        return nv.getSimpleName();
                    }

                    /**
                     * If {@code stmt} is {@code targetName.put(k, v)} matching {@link #MAP_PUT},
                     * returns [key, value] as a list; otherwise {@code null}. Returns {@code null}
                     * unless both arguments are proven non-null, since {@code Map.of(..)} and
                     * {@code Map.entry(..)} reject nulls.
                     */
                    private List<Expression> matchPutCallOn(Statement stmt, String targetName) {
                        if (!(stmt instanceof J.MethodInvocation)) {
                            return null;
                        }
                        J.MethodInvocation mi = (J.MethodInvocation) stmt;
                        if (!MAP_PUT.matches(mi)) {
                            return null;
                        }
                        if (mi.getArguments().size() != 2) {
                            return null;
                        }
                        if (!(mi.getSelect() instanceof J.Identifier)) {
                            return null;
                        }
                        if (!targetName.equals(((J.Identifier) mi.getSelect()).getSimpleName())) {
                            return null;
                        }
                        for (Expression arg : mi.getArguments()) {
                            if (!isProvablyNonNull(arg)) {
                                return null;
                            }
                        }
                        return mi.getArguments();
                    }

                    private boolean isProvablyNonNull(Expression expression) {
                        expression = expression.unwrap();
                        if (expression instanceof J.Literal) {
                            return !J.Literal.isLiteralValue(expression, null);
                        }
                        if (expression instanceof J.NewClass ||
                                expression instanceof J.NewArray ||
                                expression instanceof J.Lambda ||
                                expression instanceof J.MemberReference) {
                            return true;
                        }
                        JavaType type = expression.getType();
                        return type == JavaType.Primitive.Boolean ||
                               type == JavaType.Primitive.Byte ||
                               type == JavaType.Primitive.Char ||
                               type == JavaType.Primitive.Double ||
                               type == JavaType.Primitive.Float ||
                               type == JavaType.Primitive.Int ||
                               type == JavaType.Primitive.Long ||
                               type == JavaType.Primitive.Short;
                    }

                    private boolean expressionReferences(Expression expr, String name) {
                        return new JavaIsoVisitor<AtomicBoolean>() {
                            @Override
                            public J.Identifier visitIdentifier(J.Identifier id, AtomicBoolean f) {
                                if (name.equals(id.getSimpleName())) {
                                    f.set(true);
                                }
                                return id;
                            }
                        }.reduce(expr, new AtomicBoolean(false)).get();
                    }
                });
    }

}
