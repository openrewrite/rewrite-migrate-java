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
package org.openrewrite.java.migrate.jedis;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JContainer;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.NameTree;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;

public class JedisPoolAbstractToPool extends Recipe {

    private static final String JEDIS_POOL_ABSTRACT = "redis.clients.jedis.JedisPoolAbstract";
    private static final String POOL = "redis.clients.jedis.util.Pool";
    private static final String JEDIS = "redis.clients.jedis.Jedis";

    @Getter
    final String displayName = "Replace `JedisPoolAbstract` with `Pool<Jedis>`";

    @Getter
    final String description = "Jedis 4.0 removed `JedisPoolAbstract`, the common superclass of `JedisPool` and " +
            "`JedisSentinelPool`. Both extend `Pool<Jedis>`, which declares the same methods.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(JEDIS_POOL_ABSTRACT, false), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                J.VariableDeclarations vd = super.visitVariableDeclarations(multiVariable, ctx);
                TypeTree replaced = replace(vd.getTypeExpression());
                return replaced == null ? vd : vd.withTypeExpression(replaced);
            }

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                TypeTree replaced = replace(m.getReturnTypeExpression());
                return replaced == null ? m : m.withReturnTypeExpression(replaced);
            }

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration c = super.visitClassDeclaration(classDecl, ctx);
                TypeTree replaced = replace(c.getExtends());
                return replaced == null ? c : c.withExtends(replaced);
            }

            @Override
            public J.TypeCast visitTypeCast(J.TypeCast typeCast, ExecutionContext ctx) {
                J.TypeCast t = super.visitTypeCast(typeCast, ctx);
                TypeTree replaced = replace(t.getClazz().getTree());
                return replaced == null ? t : t.withClazz(t.getClazz().withTree(replaced));
            }

            private @Nullable TypeTree replace(@Nullable TypeTree typeTree) {
                if (!(typeTree instanceof J.Identifier || typeTree instanceof J.FieldAccess) ||
                    !TypeUtils.isOfClassType(typeTree.getType(), JEDIS_POOL_ABSTRACT)) {
                    return null;
                }
                maybeAddImport(POOL);
                maybeAddImport(JEDIS);
                maybeRemoveImport(JEDIS_POOL_ABSTRACT);
                JavaType.FullyQualified pool = JavaType.ShallowClass.build(POOL);
                JavaType.FullyQualified jedis = JavaType.ShallowClass.build(JEDIS);
                JavaType.Parameterized type = new JavaType.Parameterized(null, pool, singletonList(jedis));
                NameTree clazz = new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), "Pool", pool, null);
                J.Identifier jedisName = new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), "Jedis", jedis, null);
                return new J.ParameterizedType(Tree.randomId(), typeTree.getPrefix(), Markers.EMPTY, clazz,
                        JContainer.build(Space.EMPTY, singletonList(JRightPadded.build(jedisName)), Markers.EMPTY), type);
            }
        });
    }
}
