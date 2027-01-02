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
package org.openrewrite.java.migrate.lombok;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.marker.CompactConstructor;
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.tree.*;

import static java.util.Collections.emptyList;
import static java.util.stream.Collectors.toList;
import static lombok.AccessLevel.*;
import static org.openrewrite.java.tree.J.Modifier.Type.*;

class LombokUtils {
    private static final AnnotationMatcher LOMBOK_NON_NULL = new AnnotationMatcher("@lombok.NonNull");
    private static final Set<String> NON_NULL = new HashSet<>(Arrays.asList("NonNull", "Nonnull", "NotNull"));
    private static final Set<String> NULLABLE = new HashSet<>(Arrays.asList("Nullable", "CheckForNull"));
    private static final Pattern IS_PREFIX = Pattern.compile("is[A-Z]");

    static boolean isGetter(Cursor cursor) {
        if (!(cursor.getValue() instanceof J.MethodDeclaration)) {
            return false;
        }
        J.MethodDeclaration method = cursor.getValue();
        if (method.getMethodType() == null) {
            return false;
        }
        if (method.getMarkers().findFirst(CompactConstructor.class).isPresent() || !(method.getParameters().get(0) instanceof J.Empty) || method.getReturnTypeExpression() == null) {
            return false;
        }
        if (method.getBody() == null ||
                method.getBody().getStatements().size() != 1 ||
                !(method.getBody().getStatements().get(0) instanceof J.Return)) {
            return false;
        }
        JavaType.FullyQualified declaringType = method.getMethodType().getDeclaringType();
        Expression returnExpression = ((J.Return) method.getBody().getStatements().get(0)).getExpression();
        if (returnExpression instanceof J.Identifier) {
            J.Identifier identifier = (J.Identifier) returnExpression;
            if (identifier.getFieldType() != null && declaringType == identifier.getFieldType().getOwner()) {
                // Don't replace instance methods accessing static fields
                if (identifier.getFieldType().hasFlags(Flag.Static)) {
                    return false;
                }
                return hasMatchingTypeAndGetterName(method, identifier.getType(), identifier.getSimpleName());
            }
        } else if (returnExpression instanceof J.FieldAccess) {
            J.FieldAccess fieldAccess = (J.FieldAccess) returnExpression;
            Expression target = fieldAccess.getTarget();
            // Only handle "this.field" pattern, not "someObject.field"
            if (target instanceof J.Identifier && "this".equals(((J.Identifier) target).getSimpleName())) {
                if (fieldAccess.getName().getFieldType() != null &&
                        declaringType == fieldAccess.getName().getFieldType().getOwner()) {
                    // Don't replace instance methods accessing static fields
                    if (fieldAccess.getName().getFieldType().hasFlags(Flag.Static)) {
                        return false;
                    }
                    return hasMatchingTypeAndGetterName(method, fieldAccess.getType(), fieldAccess.getSimpleName());
                }
            }
        }
        return false;
    }

    private static boolean hasMatchingTypeAndGetterName(J.MethodDeclaration method, @Nullable JavaType type, String simpleName) {
        if (method.getType() == type) {
            String deriveGetterMethodName = deriveGetterMethodName(type, simpleName);
            return method.getSimpleName().equals(deriveGetterMethodName);
        }
        return false;
    }

    public static boolean isEffectivelyGetter(J.MethodDeclaration method) {
        if (!method.getParameters().isEmpty() && !(method.getParameters().get(0) instanceof J.Empty)) {
            return false;
        }
        if (method.getBody() == null ||
                method.getBody().getStatements().size() != 1 ||
                !(method.getBody().getStatements().get(0) instanceof J.Return)) {
            return false;
        }
        Expression returnExpression = ((J.Return) method.getBody().getStatements().get(0)).getExpression();
        if (!isFieldOfDeclaringClass(returnExpression, method)) {
            return false;
        }
        // compiler already guarantees that the returned variable is a subtype of the method type, but we want an exact match
        return method.getType() == returnExpression.getType();
    }

    /**
     * Lombok only generates an accessor for a field of the class itself, such as {@code name} or {@code this.name},
     * and neither for {@code other.name} nor for a field of an outer class or a superclass.
     */
    private static boolean isFieldOfDeclaringClass(Expression expression, J.MethodDeclaration method) {
        JavaType.Variable field = null;
        if (expression instanceof J.Identifier) {
            field = ((J.Identifier) expression).getFieldType();
        } else if (expression instanceof J.FieldAccess) {
            Expression target = ((J.FieldAccess) expression).getTarget();
            if (target instanceof J.Identifier && "this".equals(((J.Identifier) target).getSimpleName())) {
                field = ((J.FieldAccess) expression).getName().getFieldType();
            }
        }
        return field != null && !field.hasFlags(Flag.Static) && method.getMethodType() != null &&
                TypeUtils.isOfClassType(field.getOwner(), method.getMethodType().getDeclaringType().getFullyQualifiedName());
    }

    public static String deriveGetterMethodName(@Nullable JavaType type, String fieldName) {
        if (type == JavaType.Primitive.Boolean) {
            if (IS_PREFIX.matcher(fieldName).lookingAt()) {
                return fieldName;
            }
            return "is" + StringUtils.capitalize(fieldName);
        }
        return "get" + StringUtils.capitalize(fieldName);
    }

    static boolean isSetter(Cursor cursor) {
        if (!(cursor.getValue() instanceof J.MethodDeclaration)) {
            return false;
        }
        J.MethodDeclaration method = cursor.getValue();

        if (method.getType() != JavaType.Primitive.Void) {
            return false;
        }
        if (method.getParameters().size() != 1 || method.getParameters().get(0) instanceof J.Empty) {
            return false;
        }
        if (method.getBody() == null || //abstract methods can be null
                method.getBody().getStatements().size() != 1 ||
                !(method.getBody().getStatements().get(0) instanceof J.Assignment)) {
            return false;
        }

        // Check there's no up/down cast between parameter and field
        J.VariableDeclarations parameter = (J.VariableDeclarations) method.getParameters().get(0);
        J.VariableDeclarations.NamedVariable param = parameter.getVariables().get(0);
        J.Assignment assignment = (J.Assignment) method.getBody().getStatements().get(0);
        Expression variable = assignment.getVariable();
        if (param.getType() != variable.getType() || !isReferenceTo(assignment.getAssignment(), param)) {
            return false;
        }

        // A generated setter has no varargs, and takes the annotations of its parameter from the field
        J.ClassDeclaration classDecl = cursor.firstEnclosing(J.ClassDeclaration.class);
        JavaType.Variable field = variable instanceof J.FieldAccess ? ((J.FieldAccess) variable).getName().getFieldType() :
                variable instanceof J.Identifier ? ((J.Identifier) variable).getFieldType() : null;
        if (method.getMethodType().hasFlags(Flag.Varargs) ||
                classDecl != null && !hasParameterAnnotationsOfLombok(parameter, annotationsOf(field, classDecl))) {
            return false;
        }

        JavaType.FullyQualified declaringType = method.getMethodType().getDeclaringType();
        if (variable instanceof J.Identifier) {
            J.Identifier assignedVar = (J.Identifier) variable;
            if (hasMatchingSetterMethodName(method, assignedVar.getType(), assignedVar.getSimpleName())) {
                if (assignedVar.getFieldType() != null && declaringType == assignedVar.getFieldType().getOwner()) {
                    // Don't replace instance methods accessing static fields
                    return !assignedVar.getFieldType().hasFlags(Flag.Static);
                }
            }
        } else if (variable instanceof J.FieldAccess) {
            J.FieldAccess assignedField = (J.FieldAccess) variable;
            if (hasMatchingSetterMethodName(method, assignedField.getType(), assignedField.getSimpleName())) {
                Expression target = assignedField.getTarget();
                // Only handle "this.field" pattern, not "someObject.field"
                if (target instanceof J.Identifier && "this".equals(((J.Identifier) target).getSimpleName())) {
                    if (assignedField.getName().getFieldType() != null &&
                            declaringType == assignedField.getName().getFieldType().getOwner()) {
                        // Don't replace instance methods accessing static fields
                        return !assignedField.getName().getFieldType().hasFlags(Flag.Static);
                    }
                }
            }
        }

        return false;
    }

    private static boolean hasMatchingSetterMethodName(J.MethodDeclaration method, @Nullable JavaType type, String simpleName) {
    return method.getSimpleName().equals(deriveSetterMethodName(type, simpleName));
}

    public static boolean isEffectivelySetter(J.MethodDeclaration method) {
        if (method.getType() != JavaType.Primitive.Void) {
            return false;
        }
        if (method.getParameters().size() != 1 || method.getParameters().get(0) instanceof J.Empty) {
            return false;
        }

        J.VariableDeclarations variableDeclarations = (J.VariableDeclarations) method.getParameters().get(0);
        J.VariableDeclarations.NamedVariable param = variableDeclarations.getVariables().get(0);
        String paramName = param.getName().toString();

        if (method.getBody() == null ||
                method.getBody().getStatements().size() != 1 ||
                !(method.getBody().getStatements().get(0) instanceof J.Assignment)) {
            return false;
        }
        J.Assignment assignment = (J.Assignment) method.getBody().getStatements().get(0);

        if (!isFieldOfDeclaringClass(assignment.getVariable(), method)) {
            return false;
        }

        JavaType fieldType = assignment.getVariable().getType();
        return assignment.getAssignment().toString().equals(paramName) &&
                        param.getType() != null &&
                        TypeUtils.isOfType(param.getType(), fieldType);
    }

    public static String deriveSetterMethodName(JavaType.Variable fieldType) {
    return deriveSetterMethodName(fieldType.getType(), fieldType.getName());
}

    private static String deriveSetterMethodName(@Nullable JavaType type, String fieldName) {
        String setterBaseName = type == JavaType.Primitive.Boolean && IS_PREFIX.matcher(fieldName).lookingAt() ?
            fieldName.substring(2) : fieldName;
        return "set" + StringUtils.capitalize(setterBaseName);
}

    /**
     * Whether Lombok can generate the same method as this getter or setter. A generated accessor is never
     * {@code synchronized} and declares no exceptions. Lombok generates none where the class declares another method that takes as many
     * arguments and has one of the names an accessor of the field can have, whatever its case.
     */
    static boolean canLombokGenerate(Cursor accessor) {
        J.MethodDeclaration method = accessor.getValue();
        if (method.hasModifier(Synchronized) || method.getThrows() != null && !method.getThrows().isEmpty()) {
            return false;
        }
        Object body = accessor.getParentTreeCursor().getValue();
        if (!(body instanceof J.Block)) {
            return true;
        }
        int arguments = method.getParameters().get(0) instanceof J.Empty ? 0 : method.getParameters().size();
        Set<String> names = accessorNames(method, arguments == 0);
        for (Statement statement : ((J.Block) body).getStatements()) {
            if (statement instanceof J.MethodDeclaration && !method.isScope(statement) &&
                    names.contains(((J.MethodDeclaration) statement).getSimpleName()) &&
                    acceptsArguments((J.MethodDeclaration) statement, arguments)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the annotation of the field's declaration can describe this accessor. An annotation that is there already
     * stays as it is, and the variables of one declaration share its access level and its annotations for the method.
     */
    static boolean canAnnotateField(Cursor accessor, Class<?> annotation) {
        Object body = accessor.getParentTreeCursor().getValue();
        J.VariableDeclarations declaration = body instanceof J.Block ? declarationOf(accessedField(accessor.getValue()), (J.Block) body) : null;
        if (declaration == null) {
            return true;
        }
        // Lombok copies some annotations of the field to the accessor, where a second one would not compile
        List<J.Annotation> onField = new AnnotationService().getAllAnnotations(new Cursor(accessor.getParent(), declaration));
        for (J.Annotation onAccessor : methodAnnotations(accessor)) {
            if (onField.stream().anyMatch(a -> TypeUtils.isOfType(a.getType(), onAccessor.getType()))) {
                return false;
            }
        }
        for (J.Annotation existing : declaration.getLeadingAnnotations()) {
            if (annotation.getSimpleName().equals(existing.getSimpleName())) {
                return (existing.getArguments() == null || existing.getArguments().isEmpty()) &&
                        getAccessLevel(accessor.getValue()) == PUBLIC && methodAnnotations(accessor).isEmpty();
            }
        }
        if (declaration.getVariables().size() > 1) {
            boolean getter = isGetter(accessor);
            for (Statement statement : ((J.Block) body).getStatements()) {
                Cursor other = new Cursor(accessor.getParent(), statement);
                if (statement != accessor.getValue() && (getter ? isGetter(other) : isSetter(other)) &&
                        declaration == declarationOf(accessedField((J.MethodDeclaration) statement), (J.Block) body) &&
                        (getAccessLevel((J.MethodDeclaration) statement) != getAccessLevel(accessor.getValue()) ||
                                !methodAnnotations(other).isEmpty() || !methodAnnotations(accessor).isEmpty())) {
                    return false;
                }
            }
        }
        return true;
    }

    private static List<J.Annotation> methodAnnotations(Cursor accessor) {
        return new AnnotationService().getAllAnnotations(accessor).stream()
                .filter(annotation -> !"Override".equals(annotation.getSimpleName()))
                .collect(toList());
    }

    private static JavaType.@Nullable Variable accessedField(J.MethodDeclaration accessor) {
        Statement statement = accessor.getBody().getStatements().get(0);
        Expression field = statement instanceof J.Return ?
                ((J.Return) statement).getExpression() : ((J.Assignment) statement).getVariable();
        return field instanceof J.FieldAccess ?
                ((J.FieldAccess) field).getName().getFieldType() : ((J.Identifier) field).getFieldType();
    }

    private static J.@Nullable VariableDeclarations declarationOf(JavaType.@Nullable Variable field, J.Block body) {
        for (Statement statement : body.getStatements()) {
            if (statement instanceof J.VariableDeclarations && ((J.VariableDeclarations) statement).getVariables().stream()
                    .anyMatch(variable -> variable.getName().getFieldType() == field)) {
                return (J.VariableDeclarations) statement;
            }
        }
        return null;
    }

    private static Set<String> accessorNames(J.MethodDeclaration accessor, boolean getter) {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        String name = accessor.getSimpleName();
        names.add(name);
        if (getter && name.startsWith("is")) {
            String property = name.substring(2);
            names.add("get" + property);
            names.add("isIs" + property);
            names.add("getIs" + property);
        } else if (!getter && ((J.VariableDeclarations) accessor.getParameters().get(0)).getType() == JavaType.Primitive.Boolean) {
            names.add("setIs" + name.substring(3));
        }
        return names;
    }

    private static boolean acceptsArguments(J.MethodDeclaration method, int arguments) {
        List<Statement> parameters = method.getParameters();
        int declared = parameters.get(0) instanceof J.Empty ? 0 : parameters.size();
        boolean varargs = method.getMethodType() != null && method.getMethodType().hasFlags(Flag.Varargs);
        return declared == arguments || varargs && declared <= arguments + 1;
    }

    static AccessLevel getAccessLevel(J.MethodDeclaration methodDeclaration) {
        if (methodDeclaration.hasModifier(Public)) {
            return PUBLIC;
        }
        if (methodDeclaration.hasModifier(Protected)) {
            return PROTECTED;
        }
        if (methodDeclaration.hasModifier(Private)) {
            return PRIVATE;
        }
        return PACKAGE;
    }

    /**
     * Returns the "required" fields for a class in declaration order: non-static final fields
     * without initializers, plus non-static {@code @lombok.NonNull} fields without initializers.
     */
    static List<J.VariableDeclarations.NamedVariable> getRequiredFields(J.ClassDeclaration classDecl) {
        List<J.VariableDeclarations.NamedVariable> result = new ArrayList<>();
        for (Statement stmt : classDecl.getBody().getStatements()) {
            if (!(stmt instanceof J.VariableDeclarations)) {
                continue;
            }
            J.VariableDeclarations varDecls = (J.VariableDeclarations) stmt;
            if (varDecls.hasModifier(Static)) {
                continue;
            }
            boolean isFinal = varDecls.hasModifier(Final);
            boolean hasNonNull = varDecls.getLeadingAnnotations().stream()
                    .anyMatch(LOMBOK_NON_NULL::matches);
            if (!isFinal && !hasNonNull) {
                continue;
            }
            for (J.VariableDeclarations.NamedVariable var : varDecls.getVariables()) {
                if (var.getInitializer() == null) {
                    result.add(var);
                }
            }
        }
        return result;
    }

    static List<J.VariableDeclarations.NamedVariable> getAllNonStaticFields(J.ClassDeclaration classDecl) {
        List<J.VariableDeclarations.NamedVariable> result = new ArrayList<>();
        for (Statement stmt : classDecl.getBody().getStatements()) {
            if (!(stmt instanceof J.VariableDeclarations)) {
                continue;
            }
            J.VariableDeclarations varDecls = (J.VariableDeclarations) stmt;
            if (varDecls.hasModifier(Static)) {
                continue;
            }
            result.addAll(varDecls.getVariables());
        }
        return result;
    }

    /**
     * Checks that a constructor's body consists entirely of simple field assignments
     * matching the given fields in order, with matching parameter types. Lombok declares no exceptions and no
     * varargs, and takes the annotations of a parameter and its null check from the field.
     */
    static boolean isConstructorAssigningExactFields(J.ClassDeclaration classDecl,
                                                     J.MethodDeclaration constructor,
                                                     List<J.VariableDeclarations.NamedVariable> expectedFields) {
        if (constructor.getBody() == null || constructor.getThrows() != null && !constructor.getThrows().isEmpty() ||
                constructor.getMethodType() != null && constructor.getMethodType().hasFlags(Flag.Varargs)) {
            return false;
        }
        List<Statement> statements = constructor.getBody().getStatements();
        if (statements.size() != expectedFields.size()) {
            return false;
        }

        List<Statement> params = constructor.getParameters();
        if (expectedFields.isEmpty()) {
            return false;
        }
        if (params.size() != expectedFields.size() || params.get(0) instanceof J.Empty) {
            return false;
        }

        JavaType.FullyQualified declaringType = constructor.getMethodType() != null ?
                constructor.getMethodType().getDeclaringType() : null;

        for (int i = 0; i < expectedFields.size(); i++) {
            J.VariableDeclarations.NamedVariable expectedField = expectedFields.get(i);

            if (!(params.get(i) instanceof J.VariableDeclarations)) {
                return false;
            }
            J.VariableDeclarations paramDecl = (J.VariableDeclarations) params.get(i);
            J.VariableDeclarations.NamedVariable param = paramDecl.getVariables().get(0);
            if (!hasParameterAnnotationsOfLombok(paramDecl, annotationsOf(expectedField.getName().getFieldType(), classDecl))) {
                return false;
            }
            if (!TypeUtils.isOfType(param.getType(), expectedField.getType())) {
                return false;
            }

            if (!(statements.get(i) instanceof J.Assignment)) {
                return false;
            }
            J.Assignment assignment = (J.Assignment) statements.get(i);

            String assignedFieldName = getAssignedFieldName(assignment.getVariable(), declaringType);
            if (assignedFieldName == null || !assignedFieldName.equals(expectedField.getSimpleName())) {
                return false;
            }

            if (!isReferenceTo(assignment.getAssignment(), param)) {
                return false;
            }
        }
        return true;
    }

    private static List<J.Annotation> annotationsOf(JavaType.@Nullable Variable field, J.ClassDeclaration classDecl) {
        for (Statement statement : classDecl.getBody().getStatements()) {
            if (statement instanceof J.VariableDeclarations && ((J.VariableDeclarations) statement).getVariables().stream()
                    .anyMatch(variable -> variable.getName().getFieldType() == field)) {
                return ((J.VariableDeclarations) statement).getLeadingAnnotations();
            }
        }
        return emptyList();
    }

    /**
     * Lombok copies nullness annotations from the field to the parameter, and checks a non-null parameter for null.
     * Only {@code @lombok.NonNull} on the parameter does so without Lombok's constructor.
     */
    private static boolean hasParameterAnnotationsOfLombok(J.VariableDeclarations parameter, List<J.Annotation> fieldAnnotations) {
        for (J.Annotation annotation : parameter.getLeadingAnnotations()) {
            if (!LOMBOK_NON_NULL.matches(annotation) && !NULLABLE.contains(annotation.getSimpleName()) ||
                    fieldAnnotations.stream().noneMatch(a -> TypeUtils.isOfType(a.getType(), annotation.getType()))) {
                return false;
            }
        }
        return parameter.getLeadingAnnotations().stream().anyMatch(LOMBOK_NON_NULL::matches) ||
                fieldAnnotations.stream().noneMatch(a -> NON_NULL.contains(a.getSimpleName()));
    }

    private static @Nullable String getAssignedFieldName(Expression variable, JavaType.@Nullable FullyQualified declaringType) {
        if (variable instanceof J.Identifier) {
            J.Identifier id = (J.Identifier) variable;
            if (id.getFieldType() != null && (declaringType == null || declaringType == id.getFieldType().getOwner())) {
                return id.getSimpleName();
            }
        } else if (variable instanceof J.FieldAccess) {
            J.FieldAccess fa = (J.FieldAccess) variable;
            Expression target = fa.getTarget();
            if (target instanceof J.Identifier && "this".equals(((J.Identifier) target).getSimpleName())) {
                if (fa.getName().getFieldType() != null &&
                        (declaringType == null || declaringType == fa.getName().getFieldType().getOwner())) {
                    return fa.getSimpleName();
                }
            }
        }
        return null;
    }

    private static boolean isReferenceTo(Expression expr, J.VariableDeclarations.NamedVariable param) {
        if (expr instanceof J.Identifier) {
            J.Identifier id = (J.Identifier) expr;
            return id.getSimpleName().equals(param.getSimpleName()) &&
                    TypeUtils.isOfType(id.getType(), param.getType());
        }
        return false;
    }

}
