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
package org.openrewrite.java.migrate.lang.var;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.UnaryOperator;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static org.openrewrite.Tree.randomId;
import static org.openrewrite.java.tree.Space.EMPTY;

@UtilityClass
final class DeclarationCheck {

    /**
     * Determine if var is applicable with regard to location and declaration type.
     * <p>
     * Var is applicable inside methods and initializer blocks for single variable definition.
     * Var is *not* applicable to method definitions.
     *
     * @param cursor location of the visitor
     * @param vd     variable definition at question
     * @return true if var is applicable in general
     */
    public static boolean isVarApplicable(Cursor cursor, J.VariableDeclarations vd) {
        if (isField(vd, cursor) || isMethodParameter(vd, cursor) || !isSingleVariableDefinition(vd) ||
                initializedByTernary(vd) || initializedByFunctionalExpression(vd) || hasDimensionsAfterName(vd)) {
            return false;
        }

        return isInsideMethod(cursor) || isInsideInitializer(cursor, 0);
    }

    /**
     * Determine whether the declarator carries C-style array brackets after the variable name, as in {@code int a[]}.
     * JLS 14.4.1 makes extra array dimensions on a {@code var} declarator a compile-time error.
     *
     * @param vd variable definition at hand
     * @return true iff the variable name is followed by array dimensions
     */
    private static boolean hasDimensionsAfterName(J.VariableDeclarations vd) {
        return !vd.getVariables().get(0).getDimensionsAfterName().isEmpty();
    }

    /**
     * Determine if a variable definition defines a single variable that is directly initialized with value different from null, which not make use of var.
     *
     * @param vd variable definition at hand
     * @return true if single variable definition with initialization and without var
     */
    private static boolean isSingleVariableDefinition(J.VariableDeclarations vd) {
        if (!replaceableTypeExpression(vd.getTypeExpression())) {
            return false;
        }

        boolean definesSingleVariable = vd.getVariables().size() == 1;
        boolean isPureAssigment = JavaType.Primitive.Null == vd.getType();
        if (!definesSingleVariable || isPureAssigment) {
            return false;
        }

        Expression initializer = vd.getVariables().get(0).getInitializer();
        boolean isDeclarationOnly = initializer == null;
        if (isDeclarationOnly) {
            return false;
        }

        initializer = initializer.unwrap();
        boolean isNullAssigment = J.Literal.isLiteralValue(initializer, null);
        return !isNullAssigment;
    }

    /**
     * Groovy parses {@code def x = ...} into an empty {@link J.Identifier} and prints {@code def}
     * from a marker, so writing {@code var} there splices it onto the name ({@code def varx = ...}).
     */
    private static boolean replaceableTypeExpression(@Nullable TypeTree typeExpression) {
        if (typeExpression == null) {
            return false;
        }
        if (typeExpression instanceof J.Identifier) {
            String simpleName = ((J.Identifier) typeExpression).getSimpleName();
            return !simpleName.isEmpty() && !"var".equals(simpleName);
        }
        return true;
    }

    /**
     * Determine whether the variable declaration at hand defines a primitive variable
     *
     * @param vd variable declaration at hand
     * @return true iff declares primitive type
     */
    public static boolean isPrimitive(J.VariableDeclarations vd) {
        TypeTree typeExpression = vd.getTypeExpression();
        return typeExpression instanceof J.Primitive;
    }

    /**
     * Determines if the initializer has a primitive type. A variable declared as an object then holds the boxed value,
     * while {@code var} would make the variable itself primitive.
     *
     * @param initializer the variable initializer
     * @return true iff the initializer is a number, a character or a boolean
     */
    public static boolean initializedByPrimitive(@Nullable Expression initializer) {
        JavaType type = initializer == null ? null : initializer.getType();
        return type instanceof JavaType.Primitive && type != JavaType.Primitive.String && type != JavaType.Primitive.Null;
    }

    /**
     * Checks whether the variable declaration at hand has the type
     *
     * @param vd   variable declaration at hand
     * @param type type in question
     * @return true iff the declaration has a matching type definition
     */
    public static boolean declarationHasType(J.VariableDeclarations vd, JavaType type) {
        TypeTree typeExpression = vd.getTypeExpression();
        return typeExpression != null && TypeUtils.isOfType(type, typeExpression.getType());
    }

    /**
     * Determine whether the definition or the initializer uses generics types
     *
     * @param vd variable definition at hand
     * @return true if definition or initializer uses generic types
     */
    public static boolean useGenerics(J.VariableDeclarations vd) {
        TypeTree typeExpression = vd.getTypeExpression();
        boolean isGenericDefinition = typeExpression instanceof J.ParameterizedType;
        if (isGenericDefinition) {
            return true;
        }

        Expression initializer = vd.getVariables().get(0).getInitializer();
        if (initializer == null) {
            return false;
        }
        initializer = initializer.unwrap();

        return initializer instanceof J.NewClass &&
               ((J.NewClass) initializer).getClazz() instanceof J.ParameterizedType;
    }

    /**
     * Determine if the initializer uses the ternary operator <code>Expression ? if-then : else</code>
     *
     * @param vd variable declaration at hand
     * @return true iff the ternary operator is used in the initialization
     */
    public static boolean initializedByTernary(J.VariableDeclarations vd) {
        Expression initializer = vd.getVariables().get(0).getInitializer();
        return initializer != null && initializer.unwrap() instanceof J.Ternary;
    }

    /**
     * Lambdas and method references have no standalone type, so JLS 14.4.1 rejects them as {@code var} initializers.
     */
    private static boolean initializedByFunctionalExpression(J.VariableDeclarations vd) {
        Expression initializer = vd.getVariables().get(0).getInitializer();
        if (initializer == null) {
            return false;
        }
        initializer = initializer.unwrap();
        return initializer instanceof J.Lambda || initializer instanceof J.MemberReference;
    }

    /**
     * Determines if a cursor is contained inside a Method declaration without an intermediate Class declaration
     *
     * @param cursor value to determine
     */
    private static boolean isInsideMethod(Cursor cursor) {
        Object value = cursor
                .dropParentUntil(p -> p instanceof J.MethodDeclaration || p instanceof J.ClassDeclaration || Cursor.ROOT_VALUE.equals(p))
                .getValue();

        boolean isNotRoot = !Cursor.ROOT_VALUE.equals(value);
        boolean isNotClassDeclaration = !(value instanceof J.ClassDeclaration);
        boolean isMethodDeclaration = value instanceof J.MethodDeclaration;

        return isNotRoot && isNotClassDeclaration && isMethodDeclaration;
    }

    private static boolean isField(J.VariableDeclarations vd, Cursor cursor) {
        Cursor parent = cursor.getParentTreeCursor();
        if (parent.getParent() == null) {
            return false;
        }
        Cursor grandparent = parent.getParentTreeCursor();
        return parent.getValue() instanceof J.Block && (grandparent.getValue() instanceof J.ClassDeclaration || grandparent.getValue() instanceof J.NewClass);
    }

    /**
     * Determine if the variable declaration at hand is part of a method declaration
     *
     * @param vd     variable declaration to check
     * @param cursor current location
     * @return true iff vd is part of a method declaration
     */
    private static boolean isMethodParameter(J.VariableDeclarations vd, Cursor cursor) {
        J.MethodDeclaration methodDeclaration = cursor.firstEnclosing(J.MethodDeclaration.class);
        return methodDeclaration != null && methodDeclaration.getParameters().contains(vd);
    }

    /**
     * Determine if the visitors location is inside an instance or static initializer block
     *
     * @param cursor           visitors location
     * @param nestedBlockLevel number of blocks, default for start 0
     * @return true iff the courser is inside an instance or static initializer block
     */
    private static boolean isInsideInitializer(Cursor cursor, int nestedBlockLevel) {
        if (Cursor.ROOT_VALUE.equals( cursor.getValue() )) {
            return false;
        }

        Object currentStatement = cursor.getValue();

        // initializer blocks are blocks inside the class definition block, therefor a nesting of 2 is mandatory
        boolean isClassDeclaration = currentStatement instanceof J.ClassDeclaration;
        boolean followedByTwoBlock = nestedBlockLevel >= 2;
        if (isClassDeclaration && followedByTwoBlock) {
            return true;
        }

        // count direct block nesting (block containing a block), but ignore paddings
        boolean isBlock = currentStatement instanceof J.Block;
        boolean isNoPadding = !(currentStatement instanceof JRightPadded);
        if (isBlock) {
            nestedBlockLevel += 1;
        } else if (isNoPadding) {
            nestedBlockLevel = 0;
        }

        return isInsideInitializer(requireNonNull(cursor.getParent()), nestedBlockLevel);
    }

    /**
     * Checks whether the initializer {@linkplain Expression} is a {@linkplain J.MethodInvocation} targeting a static method.
     *
     * @param initializer {@linkplain J.VariableDeclarations.NamedVariable#getInitializer()} value
     * @return true iff is initialized by static method
     */
    public static boolean initializedByStaticMethod(@Nullable Expression initializer) {
        J.MethodInvocation invocation = getMethodInvocation(initializer);
        if (invocation == null || invocation.getMethodType() == null) {
            return false;
        }
        return invocation.getMethodType().hasFlags(Flag.Static);
    }

    /**
     * Checks whether the initializer {@linkplain Expression} is a {@linkplain J.MethodInvocation} of a generic method
     * whose type parameter is only inferable from the declared type, as in {@code <T> T getArgument(int index)}.
     *
     * @param initializer {@linkplain J.VariableDeclarations.NamedVariable#getInitializer()} value
     * @return true iff is initialized by a generic method that needs the declared type to infer its return type
     */
    public static boolean initializedByUnresolvableGenericMethod(@Nullable Expression initializer) {
        J.MethodInvocation invocation = getMethodInvocation(initializer);
        return invocation != null && isUnresolvableGenericMethod(invocation);
    }

    private static J.@Nullable MethodInvocation getMethodInvocation(@Nullable Expression initializer) {
        if (initializer == null) {
            return null;
        }
        initializer = initializer.unwrap();

        if (!(initializer instanceof J.MethodInvocation)) {
            return null;
        }

        return (J.MethodInvocation) initializer;
    }

    private static boolean isUnresolvableGenericMethod(J.MethodInvocation mi) {
        JavaType.Method mt = mi.getMethodType();
        if (mt == null || mi.getTypeParameters() != null) {
            return false;
        }
        // The invocation's types are already resolved against the declared type, so the declaration is consulted instead
        return declaresUninferableReturnType(mt.getDeclaringType(), mt.getName(), mt.getParameterTypes().size(), newIdentitySet());
    }

    private static boolean declaresUninferableReturnType(JavaType.@Nullable FullyQualified clazz, String name, int arity, Set<JavaType> seen) {
        if (clazz == null || !seen.add(clazz)) {
            return false;
        }
        for (JavaType.Method method : clazz.getMethods()) {
            if (name.equals(method.getName()) && method.getParameterTypes().size() == arity && returnsUninferableTypeParameter(method)) {
                return true;
            }
        }
        if (declaresUninferableReturnType(clazz.getSupertype(), name, arity, seen)) {
            return true;
        }
        for (JavaType.FullyQualified anInterface : clazz.getInterfaces()) {
            if (declaresUninferableReturnType(anInterface, name, arity, seen)) {
                return true;
            }
        }
        return false;
    }

    private static boolean returnsUninferableTypeParameter(JavaType.Method method) {
        for (String typeParameterName : method.getDeclaredFormalTypeNames()) {
            if (mentions(method.getReturnType(), typeParameterName, newIdentitySet()) &&
                    !mentionsAny(method.getParameterTypes(), typeParameterName, newIdentitySet())) {
                return true;
            }
        }
        return false;
    }

    static boolean mentions(JavaType type, String typeParameterName) {
        return mentions(type, typeParameterName, newIdentitySet());
    }

    private static boolean mentions(JavaType type, String typeParameterName, Set<JavaType> seen) {
        if (!seen.add(type)) {
            return false;
        }
        if (type instanceof JavaType.GenericTypeVariable) {
            JavaType.GenericTypeVariable generic = (JavaType.GenericTypeVariable) type;
            if (typeParameterName.equals(generic.getName())) {
                return true;
            }
            return mentionsAny(generic.getBounds(), typeParameterName, seen);
        }
        if (type instanceof JavaType.Array) {
            return mentions(((JavaType.Array) type).getElemType(), typeParameterName, seen);
        }
        if (type instanceof JavaType.Parameterized) {
            return mentionsAny(((JavaType.Parameterized) type).getTypeParameters(), typeParameterName, seen);
        }
        return false;
    }

    private static boolean mentionsAny(List<JavaType> types, String typeParameterName, Set<JavaType> seen) {
        for (JavaType type : types) {
            if (mentions(type, typeParameterName, seen)) {
                return true;
            }
        }
        return false;
    }

    private static Set<JavaType> newIdentitySet() {
        return newSetFromMap(new IdentityHashMap<>());
    }

    /**
     * Determine whether the variable declared in {@code vd} is later reassigned within the
     * enclosing method. Reassignments matter when the declared type differs from the
     * initializer's concrete type, since switching to {@code var} narrows the inferred type
     * and may break subsequent assignments of supertype values.
     *
     * @param cursor location of the visitor
     * @param vd     variable definition at hand
     * @return true iff the variable is reassigned within the enclosing method
     */
    public static boolean isReassigned(Cursor cursor, J.VariableDeclarations vd) {
        JavaType.Variable variableType = vd.getVariables().get(0).getVariableType();
        if (variableType == null) {
            return false;
        }
        J.MethodDeclaration method = cursor.firstEnclosing(J.MethodDeclaration.class);
        if (method == null) {
            return false;
        }
        return new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Assignment visitAssignment(J.Assignment assignment, AtomicBoolean found) {
                if (found.get()) {
                    return assignment;
                }
                if (assignment.getVariable() instanceof J.Identifier &&
                        TypeUtils.isOfType(variableType, ((J.Identifier) assignment.getVariable()).getFieldType())) {
                    found.set(true);
                    return assignment;
                }
                return super.visitAssignment(assignment, found);
            }
        }.reduce(method, new AtomicBoolean(false)).get();
    }

    /**
     * Determine whether the method invocation's resolved parameter types reveal that target type inference
     * widened a generic argument. For example, in {@code List<I> x = singletonList(c)} where {@code c} is a
     * {@code C extends I}, the parameter type for {@code T} is resolved to {@code I} (widened from {@code C}).
     * Switching to {@code var} drops the target type, so javac re-infers {@code List<C>} and breaks any usage
     * that requires the declared supertype.
     */
    public static boolean targetTypeInferenceWidens(J.MethodInvocation invocation) {
        JavaType.Method methodType = invocation.getMethodType();
        if (methodType == null) {
            return false;
        }
        List<JavaType> parameterTypes = methodType.getParameterTypes();
        List<Expression> arguments = invocation.getArguments();
        if (parameterTypes.isEmpty() || arguments.isEmpty()) {
            return false;
        }
        int lastParamIndex = parameterTypes.size() - 1;
        JavaType varargComponentType = null;
        if (methodType.hasFlags(Flag.Varargs)) {
            JavaType last = parameterTypes.get(lastParamIndex);
            varargComponentType = last instanceof JavaType.Array ? ((JavaType.Array) last).getElemType() : last;
        }
        for (int i = 0; i < arguments.size(); i++) {
            Expression argument = arguments.get(i);
            if (argument instanceof J.Empty || J.Literal.isLiteralValue(argument, null)) {
                continue;
            }
            JavaType parameterType = varargComponentType != null && i >= lastParamIndex ?
                    varargComponentType :
                    i < parameterTypes.size() ? parameterTypes.get(i) : null;
            // Only flag when the parameter type is a bare class (not parameterized) that is a strict
            // supertype of the argument's type. That pattern indicates a type variable like `<T>` that
            // target inference widened from the argument's concrete type to the variable's declared type.
            JavaType argumentType = argument.getType();
            if (parameterType instanceof JavaType.FullyQualified &&
                    !(parameterType instanceof JavaType.Parameterized) &&
                    !TypeUtils.isOfType(parameterType, argumentType) &&
                    TypeUtils.isAssignableTo(parameterType, argumentType)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determine whether writing the type arguments of a diamond could make javac call another constructor.
     * With {@code H(T t)} and {@code H(CharSequence c)}, {@code new H<>("s")} calls the second one and
     * {@code new H<String>("s")} the first.
     *
     * @param newClass constructor call with a diamond
     * @return true iff several constructors could take the arguments and one of them has a type parameter of the class
     */
    static boolean typeArgumentsMaySelectAnotherConstructor(J.NewClass newClass) {
        JavaType.Method called = newClass.getConstructorType();
        if (called == null) {
            return true;
        }
        List<Expression> arguments = newClass.getArguments();
        int arity = arguments.size() == 1 && arguments.get(0) instanceof J.Empty ? 0 : arguments.size();
        int candidates = 0;
        boolean generic = false;
        for (JavaType.Method constructor : called.getDeclaringType().getMethods()) {
            if (!constructor.isConstructor() || constructor.getParameterTypes().size() != arity) {
                continue;
            }
            boolean accepts = true;
            for (int i = 0; i < arity && accepts; i++) {
                accepts = mayAccept(constructor.getParameterTypes().get(i), arguments.get(i).getType());
            }
            if (accepts) {
                candidates++;
                generic |= constructor.getParameterTypes().stream().anyMatch(DeclarationCheck::mentionsTypeVariable);
            }
        }
        return candidates > 1 && generic;
    }

    private static boolean mayAccept(JavaType parameter, @Nullable JavaType argument) {
        boolean primitive = argument instanceof JavaType.Primitive && argument != JavaType.Primitive.String && argument != JavaType.Primitive.Null;
        if (parameter instanceof JavaType.FullyQualified) {
            String name = ((JavaType.FullyQualified) parameter).getFullyQualifiedName();
            // a primitive argument is boxed, and the boxed types only have supertypes of these packages
            return primitive ? name.startsWith("java.lang.") || "java.io.Serializable".equals(name) :
                    !(argument instanceof JavaType.FullyQualified) || TypeUtils.isAssignableTo(name, argument);
        }
        if (parameter instanceof JavaType.Primitive && parameter != JavaType.Primitive.String) {
            return primitive || argument instanceof JavaType.FullyQualified &&
                    ((JavaType.FullyQualified) argument).getFullyQualifiedName().startsWith("java.lang.");
        }
        return true;
    }

    private static boolean mentionsTypeVariable(JavaType type) {
        if (type instanceof JavaType.Array) {
            return mentionsTypeVariable(((JavaType.Array) type).getElemType());
        }
        return type instanceof JavaType.GenericTypeVariable ||
               type instanceof JavaType.Parameterized &&
               ((JavaType.Parameterized) type).getTypeParameters().stream().anyMatch(DeclarationCheck::mentionsTypeVariable);
    }

    public static J.VariableDeclarations transformToVar(J.VariableDeclarations vd) {
        return transformToVar(vd, it -> it);
    }

    public static <T extends Expression> J.VariableDeclarations transformToVar(J.VariableDeclarations vd, UnaryOperator<T> transformerInitializer) {
        T initializer = (T) vd.getVariables().get(0).getInitializer();
        if (initializer == null) {
            return vd;
        }

        Expression transformedInitializer = transformerInitializer.apply(initializer);

        List<J.VariableDeclarations.NamedVariable> variables = ListUtils.mapFirst(vd.getVariables(), it -> it
                .withName(it.getName().withType(transformedInitializer.getType()))
                .withInitializer(transformedInitializer));
        J.Identifier typeExpression = new J.Identifier(randomId(), vd.getTypeExpression() == null ? EMPTY : vd.getTypeExpression().getPrefix(),
                Markers.build(singleton(JavaVarKeyword.build())), emptyList(), "var", transformedInitializer.getType(), null);

        return vd.withVariables(variables).withTypeExpression(typeExpression);
    }
}
