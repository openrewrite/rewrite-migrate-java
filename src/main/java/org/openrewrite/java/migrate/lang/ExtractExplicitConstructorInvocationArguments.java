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
package org.openrewrite.java.migrate.lang;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.lang.model.SourceVersion;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.*;
import org.openrewrite.staticanalysis.java.JavaFileChecker;

import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNull;

public class ExtractExplicitConstructorInvocationArguments extends Recipe {

    @Getter
    final String displayName = "Extract complex `super(..)` and `this(..)` arguments into local variables";

    @Getter
    final String description = "[JEP 513](https://openjdk.org/jeps/513) allows statements before an explicit `super(..)` or " +
                              "`this(..)` constructor invocation. When such a call computes one of its arguments through a method " +
                              "invocation or object creation, this recipe extracts the non-trivial arguments into local variables " +
                              "declared right before the call, surfacing the work done before construction.\n\n" +
                              "This is a strictly behavior-preserving transformation: argument expressions are already evaluated " +
                              "before the delegate constructor body runs, and such an argument can never reference the instance under " +
                              "construction, so hoisting them into preceding statements changes neither the order of side effects nor " +
                              "the set of legal references. Arguments are extracted in their original left-to-right order, and trivial " +
                              "arguments (literals and local variable references, which have no side effects) are left in place. " +
                              "Statements that follow the constructor invocation are deliberately *not* moved, as reordering them " +
                              "relative to the delegate constructor's side effects could change behavior.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.and(
                // JEP 513 is a Java language feature, and the rewrite is expressed as a `JavaTemplate`, which
                // parses its stub as Java. Other JVM languages sharing the Java LST are therefore out of scope.
                new JavaFileChecker<>(),
                new UsesJavaVersion<>(25)), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);
                if (!md.isConstructor() || md.getBody() == null) {
                    return md;
                }

                J.MethodInvocation superCall = findExplicitConstructorInvocation(md.getBody().getStatements());
                if (superCall == null || superCall.getMethodType() == null) {
                    return md;
                }
                JavaType.Method ctorType = superCall.getMethodType();
                List<Expression> args = superCall.getArguments();
                List<JavaType> paramTypes = ctorType.getParameterTypes();
                List<String> paramNames = ctorType.getParameterNames();
                if (paramTypes.size() != args.size()) {
                    return md;
                }

                // Only act when at least one argument actually does work worth surfacing. This is the
                // cheapest decisive check, so make it first and bail before any name generation, scope
                // scanning, or templating that an unaffected constructor would not need.
                if (args.stream().noneMatch(arg -> arg instanceof J.MethodInvocation || arg instanceof J.NewClass)) {
                    return md;
                }

                // Plan the extraction: hoist everything but trivial, side-effect-free arguments, in order.
                Set<String> usedNames = new LinkedHashSet<>();
                String[] names = new String[args.size()];
                Map<String, JavaType> extractedTypes = new HashMap<>();
                Set<String> imports = new LinkedHashSet<>();
                StringBuilder declarations = new StringBuilder();
                List<Expression> declarationArgs = new ArrayList<>();
                for (int i = 0; i < args.size(); i++) {
                    Expression arg = args.get(i);
                    if (isInlineSafe(arg) && !isAssignedByAny(arg, args)) {
                        continue;
                    }
                    JavaType paramType = paramTypes.get(i);
                    String typeName = denotableTypeName(paramType);
                    if (typeName == null) {
                        // Cannot safely name this parameter's type; bail rather than partially extract and risk reordering
                        return md;
                    }
                    String name = uniqueName(baseName(arg, paramNames.get(i)), usedNames);
                    names[i] = name;
                    extractedTypes.put(name, paramType);
                    declarations.append(typeName).append(' ').append(name).append(" = #{any()};\n");
                    declarationArgs.add(arg);
                    if (paramType instanceof JavaType.FullyQualified) {
                        JavaType.FullyQualified topLevel = (JavaType.FullyQualified) paramType;
                        while (topLevel.getOwningClass() != null) {
                            topLevel = topLevel.getOwningClass();
                        }
                        imports.add(topLevel.getFullyQualifiedName());
                    }
                }

                // 1. Declare the extracted arguments right before the constructor invocation, preserving their order
                JavaTemplate.Builder declarationTemplate = JavaTemplate.builder(declarations.toString());
                for (String fqn : imports) {
                    declarationTemplate.imports(fqn);
                    maybeAddImport(fqn);
                }
                J.MethodDeclaration withDeclarations = declarationTemplate.build()
                        .apply(updateCursor(md), superCall.getCoordinates().before(), declarationArgs.toArray());

                // 2. Attribute the declarations with the parameter types, which a context-free template cannot resolve
                // when they are declared in other sources of the project, and point the arguments at them
                J.Block body = requireNonNull(withDeclarations.getBody());
                Map<String, J.Identifier> declared = new HashMap<>();
                List<Statement> statements = ListUtils.map(body.getStatements(), statement -> {
                    if (statement instanceof J.VariableDeclarations) {
                        J.VariableDeclarations declaration = (J.VariableDeclarations) statement;
                        String name = declaration.getVariables().get(0).getSimpleName();
                        JavaType type = extractedTypes.get(name);
                        if (type != null && !declared.containsKey(name)) {
                            declaration = withDeclaredType(declaration, type, md.getMethodType());
                            declared.put(name, declaration.getVariables().get(0).getName());
                        }
                        return declaration;
                    }
                    if (statement.getId().equals(superCall.getId())) {
                        J.MethodInvocation invocation = (J.MethodInvocation) statement;
                        return invocation.withArguments(ListUtils.map(invocation.getArguments(), (i, arg) -> {
                            J.Identifier local = names[i] == null ? null : declared.get(names[i]);
                            return local == null ? arg : local.withId(Tree.randomId()).withPrefix(arg.getPrefix());
                        }));
                    }
                    return statement;
                });
                if (!declared.keySet().containsAll(extractedTypes.keySet())) {
                    return md;
                }
                return withDeclarations.withBody(body.withStatements(statements));
            }

            private J.VariableDeclarations withDeclaredType(J.VariableDeclarations declaration, JavaType type, JavaType.@Nullable Method owner) {
                TypeTree typeExpression = declaration.getTypeExpression();
                if (typeExpression instanceof J.Identifier || typeExpression instanceof J.FieldAccess) {
                    declaration = declaration.withTypeExpression((TypeTree) withTypeName((Expression) typeExpression, type));
                }
                return declaration.withVariables(ListUtils.map(declaration.getVariables(), variable -> {
                    JavaType.Variable variableType = new JavaType.Variable(null, 0, variable.getSimpleName(), owner, type, emptyList());
                    return variable.withVariableType(variableType)
                            .withName(variable.getName().withType(type).withFieldType(variableType));
                }));
            }

            private Expression withTypeName(Expression typeName, @Nullable JavaType type) {
                if (typeName instanceof J.Identifier) {
                    return ((J.Identifier) typeName).withType(type);
                }
                if (typeName instanceof J.FieldAccess) {
                    J.FieldAccess fieldAccess = (J.FieldAccess) typeName;
                    JavaType.FullyQualified owner = type instanceof JavaType.FullyQualified ? ((JavaType.FullyQualified) type).getOwningClass() : null;
                    return fieldAccess
                            .withTarget(owner == null ? fieldAccess.getTarget() : withTypeName(fieldAccess.getTarget(), owner))
                            .withName(fieldAccess.getName().withType(type))
                            .withType(type);
                }
                return typeName;
            }

            private J.@Nullable MethodInvocation findExplicitConstructorInvocation(List<Statement> statements) {
                for (Statement statement : statements) {
                    if (statement instanceof J.MethodInvocation && isExplicitConstructorInvocation((J.MethodInvocation) statement)) {
                        return (J.MethodInvocation) statement;
                    }
                }
                return null;
            }

            private boolean isExplicitConstructorInvocation(J.MethodInvocation mi) {
                return mi.getSelect() == null &&
                       ("super".equals(mi.getSimpleName()) || "this".equals(mi.getSimpleName()));
            }

            /**
             * An argument is safe to leave in place only if it cannot be observably reordered relative to the
             * extracted arguments, i.e. it has no side effects, cannot throw, and cannot trigger class initialization.
             * That holds for literals and references to local variables or parameters, but not for field accesses
             * (a static field read may trigger class initialization) or any compound expression.
             */
            private boolean isInlineSafe(Expression arg) {
                if (arg instanceof J.Literal) {
                    return true;
                }
                if (arg instanceof J.Identifier) {
                    JavaType.Variable fieldType = ((J.Identifier) arg).getFieldType();
                    return fieldType != null && !(fieldType.getOwner() instanceof JavaType.FullyQualified);
                }
                return false;
            }

            /**
             * In `super(i, parse(i++))` the first argument must be read before `i` changes.
             */
            private boolean isAssignedByAny(Expression arg, List<Expression> args) {
                if (!(arg instanceof J.Identifier)) {
                    return false;
                }
                String name = ((J.Identifier) arg).getSimpleName();
                return args.stream().anyMatch(other -> new JavaIsoVisitor<AtomicBoolean>() {
                    @Override
                    public J.Assignment visitAssignment(J.Assignment assignment, AtomicBoolean assigned) {
                        check(assignment.getVariable(), assigned);
                        return super.visitAssignment(assignment, assigned);
                    }

                    @Override
                    public J.AssignmentOperation visitAssignmentOperation(J.AssignmentOperation assignOp, AtomicBoolean assigned) {
                        check(assignOp.getVariable(), assigned);
                        return super.visitAssignmentOperation(assignOp, assigned);
                    }

                    @Override
                    public J.Unary visitUnary(J.Unary unary, AtomicBoolean assigned) {
                        if (unary.getOperator().isModifying()) {
                            check(unary.getExpression(), assigned);
                        }
                        return super.visitUnary(unary, assigned);
                    }

                    private void check(Expression target, AtomicBoolean assigned) {
                        Expression variable = target.unwrap();
                        if (variable instanceof J.Identifier && name.equals(((J.Identifier) variable).getSimpleName())) {
                            assigned.set(true);
                        }
                    }
                }.reduce(other, new AtomicBoolean()).get());
            }

            private @Nullable String denotableTypeName(JavaType type) {
                if (type instanceof JavaType.Primitive) {
                    return ((JavaType.Primitive) type).getKeyword();
                }
                // Only non-generic class types can be safely named without risking out-of-scope type variables
                if (type instanceof JavaType.FullyQualified && !(type instanceof JavaType.Parameterized)) {
                    return ((JavaType.FullyQualified) type).getClassName().replace('$', '.');
                }
                return null;
            }

            private String baseName(Expression arg, @Nullable String paramName) {
                if (isValidBaseName(paramName)) {
                    return paramName;
                }
                String name = null;
                if (arg instanceof J.MethodInvocation) {
                    name = ((J.MethodInvocation) arg).getSimpleName();
                } else {
                    JavaType.FullyQualified created = TypeUtils.asFullyQualified(arg.getType());
                    if (created != null) {
                        String className = created.getClassName();
                        name = StringUtils.uncapitalize(className.substring(className.lastIndexOf('.') + 1));
                    }
                }
                return isValidBaseName(name) ? name : "value";
            }

            private boolean isValidBaseName(@Nullable String name) {
                // Reject synthetic parameter names (`arg0`, `arg1`, ...) from constructors compiled without `-parameters`
                return name != null && SourceVersion.isName(name) && !name.matches("arg\\d+");
            }

            private String uniqueName(String base, Set<String> usedNames) {
                String candidate = Scope.at(getCursor()).freeName(base, usedNames::contains);
                usedNames.add(candidate);
                return candidate;
            }
        });
    }
}
