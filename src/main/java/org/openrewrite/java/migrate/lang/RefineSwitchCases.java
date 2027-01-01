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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.staticanalysis.groovy.GroovyFileChecker;
import org.openrewrite.staticanalysis.kotlin.KotlinFileChecker;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toSet;
import static org.openrewrite.java.tree.J.Block.createEmptyBlock;

@EqualsAndHashCode(callSuper = false)
@Value
public class RefineSwitchCases extends Recipe {
    String displayName = "Use switch cases refinement when possible";

    String description = "Use guarded switch case labels and guards if all the statements in the switch block do if/else if/else on the guarded label.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> preconditions = Preconditions.and(
                new UsesJavaVersion<>(21),
                Preconditions.not(new KotlinFileChecker<>()),
                Preconditions.not(new GroovyFileChecker<>())
        );

        return Preconditions.check(preconditions, new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.Switch visitSwitch(J.Switch sw, ExecutionContext ctx) {
                J.Switch switch_ = super.visitSwitch(sw, ctx);
                J.Switch mappedSwitch = switch_.withCases(switch_.getCases()
                        .withStatements(ListUtils.flatMap(switch_.getCases().getStatements(), statement -> {
                            if (statement instanceof J.Case) {
                                J.Case case_ = (J.Case) statement;
                                if (!(case_.getBody() instanceof J.Block) || case_.getGuard() != null) {
                                    return statement;
                                }
                                List<Statement> caseStatements = ((J.Block) case_.getBody()).getStatements();
                                if (caseStatements.size() == 1 && caseStatements.get(0) instanceof J.If) {
                                    J.If if_ = (J.If) caseStatements.get(0);
                                    // Guards (`when`) are only valid on pattern case labels, not on
                                    // constant labels such as enum constants, so require bound variables
                                    Set<String> labelVariables = extractLabelVariables(case_);
                                    if (!labelVariables.isEmpty() &&
                                            labelVariables.containsAll(extractConditionVariables(if_.getIfCondition().getTree())) &&
                                            elseIfsCanBeGuards(labelVariables, if_) &&
                                            !hasLiteralCondition(if_) &&
                                            !assignsAny(labelVariables, if_)) {
                                        // Replace case with multiple cases
                                        return createGuardedCases(case_, if_);
                                    }
                                }
                            }
                            return statement;
                        })));
                if (mappedSwitch != switch_) {
                    return (J.Switch) new JavaIsoVisitor<ExecutionContext>() {
                        @Override
                        public J.Case visitCase(J.Case case_, ExecutionContext ctx) {
                            // Remove any trailing new line in empty case body
                            if (case_.getBody() instanceof J.Block) {
                                J.Block body = (J.Block) case_.getBody();
                                if (body.getStatements().isEmpty() &&
                                        body.getEnd().getComments().isEmpty() &&
                                        !body.getEnd().isEmpty()) {
                                    return case_.withBody( body.withEnd( Space.EMPTY ) );
                                }
                            }
                            return case_;
                        }
                    }.visit( autoFormat( mappedSwitch, ctx ), ctx, getCursor().getParentTreeCursor() );
                }
                return switch_;
            }

            private Set<String> extractLabelVariables(J.Case case_) {
                return case_.getCaseLabels().stream()
                        .filter(J.VariableDeclarations.class::isInstance)
                        .map(J.VariableDeclarations.class::cast)
                        .map(J.VariableDeclarations::getVariables)
                        .flatMap(List::stream)
                        .map(J.VariableDeclarations.NamedVariable::getName)
                        .map(J.Identifier::getSimpleName)
                        .collect(toSet());
            }

            private Set<String> extractConditionVariables(Expression expression) {
                return new JavaIsoVisitor<Set<String>>() {
                    @Override
                    public J.Identifier visitIdentifier(J.Identifier identifier, Set<String> identifiers) {
                        identifiers.add(identifier.getSimpleName());
                        return super.visitIdentifier(identifier, identifiers);
                    }

                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<String> identifiers) {
                        // Do not pull out method name as identifier, just any select and arguments
                        super.visit(method.getSelect(), identifiers);
                        method.getArguments().forEach(arg -> super.visit(arg, identifiers));
                        return method;
                    }
                }.reduce(expression, new HashSet<>());
            }

            /**
             * A guard can't be a constant, so each `else if` must use a variable of the label.
             * It can't use a local variable that is assigned again either, so it must use no other local variable.
             */
            private boolean elseIfsCanBeGuards(Set<String> labelVariables, J.If if_) {
                if (if_.getElsePart() == null || !(if_.getElsePart().getBody() instanceof J.If)) {
                    return true;
                }
                J.If elseIf = (J.If) if_.getElsePart().getBody();
                Expression condition = elseIf.getIfCondition().getTree();
                return extractConditionVariables(condition).stream().anyMatch(labelVariables::contains) &&
                        !usesOtherLocalVariable(labelVariables, condition) &&
                        elseIfsCanBeGuards(labelVariables, elseIf);
            }

            private boolean usesOtherLocalVariable(Set<String> labelVariables, Expression condition) {
                return new JavaIsoVisitor<AtomicBoolean>() {
                    @Override
                    public J.Identifier visitIdentifier(J.Identifier identifier, AtomicBoolean found) {
                        if (identifier.getFieldType() != null && identifier.getFieldType().getOwner() instanceof JavaType.Method &&
                                !labelVariables.contains(identifier.getSimpleName())) {
                            found.set(true);
                        }
                        return identifier;
                    }
                }.reduce(condition, new AtomicBoolean()).get();
            }

            /**
             * A guard must not be the constant {@code false}, and {@code true} makes the case after it unreachable.
             */
            private boolean hasLiteralCondition(J.If if_) {
                if (if_.getIfCondition().getTree().unwrap() instanceof J.Literal) {
                    return true;
                }
                return if_.getElsePart() != null && if_.getElsePart().getBody() instanceof J.If &&
                        hasLiteralCondition((J.If) if_.getElsePart().getBody());
            }

            /**
             * A guard can only use variables that are never assigned again.
             */
            private boolean assignsAny(Set<String> variables, J.If if_) {
                return new JavaIsoVisitor<AtomicBoolean>() {
                    @Override
                    public J.Assignment visitAssignment(J.Assignment assignment, AtomicBoolean found) {
                        check(assignment.getVariable(), found);
                        return super.visitAssignment(assignment, found);
                    }

                    @Override
                    public J.AssignmentOperation visitAssignmentOperation(J.AssignmentOperation assignOp, AtomicBoolean found) {
                        check(assignOp.getVariable(), found);
                        return super.visitAssignmentOperation(assignOp, found);
                    }

                    @Override
                    public J.Unary visitUnary(J.Unary unary, AtomicBoolean found) {
                        if (unary.getOperator().isModifying()) {
                            check(unary.getExpression(), found);
                        }
                        return super.visitUnary(unary, found);
                    }

                    private void check(Expression assigned, AtomicBoolean found) {
                        Expression variable = assigned.unwrap();
                        if (variable instanceof J.Identifier && variables.contains(((J.Identifier) variable).getSimpleName())) {
                            found.set(true);
                        }
                    }
                }.reduce(if_, new AtomicBoolean()).get();
            }

            /**
             * The body of a {@code case ->} must be an expression, a {@code throw} or a block.
             */
            private Statement toCaseBody(Statement statement) {
                if (statement instanceof J.Block || statement instanceof J.Throw ||
                        statement instanceof Expression && !(statement instanceof J.Empty)) {
                    return statement;
                }
                return createEmptyBlock()
                        .withPrefix(Space.SINGLE_SPACE)
                        .withStatements(statement instanceof J.Empty ? emptyList() : singletonList(statement));
            }

            private List<J.Case> createGuardedCases(J.Case case_, J.If if_) {
                if (case_.getBody() == null) {
                    return singletonList(case_);
                }
                List<J.Case> cases = new ArrayList<>();
                Statement caseBody = if_.getThenPart();
                if (caseBody instanceof J.Block && ((J.Block) caseBody).getStatements().size() == 1) {
                    Statement single = ((J.Block) caseBody).getStatements().get(0);
                    if (single instanceof Expression || single instanceof J.Throw) {
                        caseBody = single;
                    }
                }
                cases.add(case_.withId(Tree.randomId()).withGuard(if_.getIfCondition().getTree().withPrefix(Space.SINGLE_SPACE)).withBody(toCaseBody(caseBody)));
                if (if_.getElsePart() == null) {
                    if (case_.getBody() instanceof J.Block) {
                        cases.add(case_.withBody(createEmptyBlock().withPrefix(Space.SINGLE_SPACE)));
                    }
                } else if (if_.getElsePart().getBody() instanceof J.If) {
                    cases.addAll(createGuardedCases(case_, (J.If) if_.getElsePart().getBody()));
                } else {
                    cases.add(case_.withBody(toCaseBody(if_.getElsePart().getBody())));
                }

                return cases;
            }
        });
    }
}
