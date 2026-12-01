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

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.SourceFile;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.NameTree;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Adapts the code around calls of Jedis methods that returned a {@code Set} and return a {@code List} in a later Jedis.
 * A local variable that only reads the result is declared as a {@code List}; anywhere else that needs a {@code Set},
 * the result is copied into a {@code LinkedHashSet}, which keeps the order Redis returned.
 */
class SetResultsAsList extends JavaVisitor<ExecutionContext> {

    private static final String SET = "java.util.Set";
    private static final String LIST = "java.util.List";

    private static final Set<String> READ_ONLY_METHODS = new HashSet<>(Arrays.asList(
            "contains", "containsAll", "forEach", "hashCode", "isEmpty", "iterator", "parallelStream", "size",
            "spliterator", "stream", "toArray", "toString"));

    private final Set<String> methodNames;

    SetResultsAsList(Set<String> methodNames) {
        this.methodNames = methodNames;
    }

    @Override
    public boolean isAcceptable(SourceFile sourceFile, ExecutionContext ctx) {
        return sourceFile instanceof J.CompilationUnit;
    }

    boolean matches(J.MethodInvocation m) {
        JavaType.Method type = m.getMethodType();
        return type != null && methodNames.contains(m.getSimpleName()) &&
               type.getDeclaringType().getFullyQualifiedName().startsWith("redis.clients.jedis.") &&
               TypeUtils.isOfClassType(type.getReturnType(), SET);
    }

    @Override
    public J visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
        J j = super.visitVariableDeclarations(multiVariable, ctx);
        if (!(j instanceof J.VariableDeclarations)) {
            return j;
        }
        J.VariableDeclarations vd = (J.VariableDeclarations) j;
        if (getCursor().getMessage("declareAsList") == null || vd.getTypeExpression() == null) {
            return vd;
        }
        TypeTree newTypeExpression = asList(vd.getTypeExpression());
        if (newTypeExpression == null) {
            return vd;
        }
        JavaType newType = newTypeExpression.getType();
        TypeTree clazz = newTypeExpression instanceof J.ParameterizedType ?
                (TypeTree) ((J.ParameterizedType) newTypeExpression).getClazz() : newTypeExpression;
        if (clazz instanceof J.Identifier) {
            maybeAddImport(LIST);
        }
        maybeRemoveImport(SET);
        return vd.withTypeExpression(newTypeExpression).withVariables(ListUtils.map(vd.getVariables(), v -> {
            JavaType.Variable variableType = v.getVariableType();
            return v.withVariableType(variableType == null ? null : variableType.withType(newType))
                    .withName(v.getName().withType(newType)
                            .withFieldType(variableType == null ? null : variableType.withType(newType)));
        }));
    }

    @Override
    public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
        J j = super.visitMethodInvocation(method, ctx);
        if (!(j instanceof J.MethodInvocation) || !matches((J.MethodInvocation) j)) {
            return j;
        }
        J.MethodInvocation m = (J.MethodInvocation) j;
        Cursor parentCursor = getCursor().getParentTreeCursor();
        Object parent = parentCursor.getValue();
        if (parent instanceof J.VariableDeclarations.NamedVariable) {
            Cursor declarationsCursor = parentCursor.getParentTreeCursor();
            J.VariableDeclarations declarations = declarationsCursor.getValue();
            if (!TypeUtils.isOfClassType(declarations.getType(), SET)) {
                return m;
            }
            J.VariableDeclarations.NamedVariable variable = (J.VariableDeclarations.NamedVariable) parent;
            if (declarations.getVariables().size() == 1 && asList(declarations.getTypeExpression()) != null &&
                isLocal(declarationsCursor) && onlyReadAsCollection(variable, declarationsCursor)) {
                declarationsCursor.putMessage("declareAsList", true);
                return m;
            }
            return copyIntoSet(m);
        }
        if (needsSet(parentCursor, m)) {
            return copyIntoSet(m);
        }
        return m;
    }

    /**
     * The type of a declaration that names {@code Set} as one that names {@code List}, however it is spelled, or
     * {@code null} when it is not spelled as a simple or qualified name, with or without type arguments.
     */
    private static @Nullable TypeTree asList(@Nullable TypeTree typeExpression) {
        JavaType.FullyQualified list = JavaType.ShallowClass.build(LIST);
        if (typeExpression instanceof J.ParameterizedType) {
            J.ParameterizedType pt = (J.ParameterizedType) typeExpression;
            NameTree clazz = asList(pt.getClazz(), list);
            if (clazz == null) {
                return null;
            }
            JavaType.Parameterized parameterized = TypeUtils.asParameterized(pt.getType());
            return pt.withClazz(clazz).withType(parameterized == null ? list :
                    new JavaType.Parameterized(null, list, parameterized.getTypeParameters()));
        }
        return typeExpression instanceof NameTree ? (TypeTree) asList((NameTree) typeExpression, list) : null;
    }

    private static @Nullable NameTree asList(NameTree name, JavaType.FullyQualified list) {
        if (name instanceof J.Identifier) {
            return ((J.Identifier) name).withSimpleName("List").withType(list);
        }
        if (name instanceof J.FieldAccess) {
            J.FieldAccess fieldAccess = (J.FieldAccess) name;
            return fieldAccess.withName(fieldAccess.getName().withSimpleName("List").withType(list)).withType(list);
        }
        return null;
    }

    private J copyIntoSet(J.MethodInvocation m) {
        maybeAddImport("java.util.LinkedHashSet");
        return JavaTemplate.builder("new LinkedHashSet<>(#{any(java.util.Collection)})")
                .imports("java.util.LinkedHashSet")
                .build()
                .apply(getCursor(), m.getCoordinates().replace(), m);
    }

    private static boolean isLocal(Cursor declarationsCursor) {
        Object parent = declarationsCursor.getParentTreeCursor().getValue();
        return parent instanceof J.Block && !(declarationsCursor.getParentTreeCursor().getParentTreeCursor().getValue() instanceof J.ClassDeclaration);
    }

    private boolean needsSet(Cursor parentCursor, J.MethodInvocation m) {
        Object parent = parentCursor.getValue();
        if (parent instanceof J.Assignment) {
            return ((J.Assignment) parent).getAssignment() == m &&
                   TypeUtils.isOfClassType(((J.Assignment) parent).getVariable().getType(), SET);
        }
        if (parent instanceof J.Return) {
            Cursor enclosing = parentCursor.dropParentUntil(t -> t instanceof J.MethodDeclaration || t instanceof J.Lambda || t == Cursor.ROOT_VALUE);
            if (enclosing.getValue() instanceof J.MethodDeclaration) {
                JavaType.Method methodType = ((J.MethodDeclaration) enclosing.getValue()).getMethodType();
                return methodType != null && TypeUtils.isOfClassType(methodType.getReturnType(), SET);
            }
            return false;
        }
        if (parent instanceof J.MethodInvocation || parent instanceof J.NewClass) {
            JavaType parameterType = parameterType(parent, m);
            return TypeUtils.isOfClassType(parameterType, SET);
        }
        return false;
    }

    private static @Nullable JavaType parameterType(Object call, Expression argument) {
        List<Expression> arguments;
        JavaType.Method methodType;
        if (call instanceof J.MethodInvocation) {
            arguments = ((J.MethodInvocation) call).getArguments();
            methodType = ((J.MethodInvocation) call).getMethodType();
        } else {
            arguments = ((J.NewClass) call).getArguments();
            methodType = ((J.NewClass) call).getConstructorType();
        }
        if (methodType == null) {
            return null;
        }
        for (int i = 0; i < arguments.size(); i++) {
            if (arguments.get(i) == argument) {
                List<JavaType> parameterTypes = methodType.getParameterTypes();
                return i < parameterTypes.size() ? parameterTypes.get(i) : null;
            }
        }
        return null;
    }

    private static boolean onlyReadAsCollection(J.VariableDeclarations.NamedVariable variable, Cursor declarationsCursor) {
        JavaType.Variable variableType = variable.getVariableType();
        if (variableType == null) {
            return false;
        }
        J.Block scope = declarationsCursor.getParentTreeCursor().getValue();
        boolean[] ok = {true};
        new JavaIsoVisitor<Integer>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                if (!ok[0] || identifier.getFieldType() != variableType || identifier == variable.getName()) {
                    return identifier;
                }
                Object parent = getCursor().getParentTreeCursor().getValue();
                if (parent instanceof J.MethodInvocation && ((J.MethodInvocation) parent).getSelect() == identifier) {
                    ok[0] = READ_ONLY_METHODS.contains(((J.MethodInvocation) parent).getSimpleName());
                } else if (parent instanceof J.ForEachLoop.Control) {
                    ok[0] = ((J.ForEachLoop.Control) parent).getIterable() == identifier;
                } else if (parent instanceof J.MethodInvocation || parent instanceof J.NewClass) {
                    JavaType parameterType = parameterType(parent, identifier);
                    ok[0] = TypeUtils.isOfClassType(parameterType, "java.util.Collection") ||
                            TypeUtils.isOfClassType(parameterType, "java.lang.Iterable");
                } else if (parent instanceof J.Binary) {
                    J.Binary binary = (J.Binary) parent;
                    ok[0] = binary.getOperator() == J.Binary.Type.Equal || binary.getOperator() == J.Binary.Type.NotEqual ?
                            isNull(binary.getLeft()) || isNull(binary.getRight()) :
                            binary.getOperator() == J.Binary.Type.Addition;
                } else {
                    ok[0] = false;
                }
                return identifier;
            }
        }.visit(scope, 0);
        return ok[0];
    }

    private static boolean isNull(Expression e) {
        return e instanceof J.Literal && ((J.Literal) e).getValue() == null && ((J.Literal) e).getType() == JavaType.Primitive.Null;
    }
}
