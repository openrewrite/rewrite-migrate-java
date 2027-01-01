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
package org.openrewrite.java.migrate.javax;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RemoveAnnotation;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

@EqualsAndHashCode(callSuper = false)
@Value
public class RemoveTemporalAnnotation extends Recipe {
    private static final String TEMPORAL = "javax.persistence.Temporal";
    private static final String JAVA_SQL_TIMESTAMP = "java.sql.Timestamp";
    private static final String JAVA_SQL_TIME = "java.sql.Time";
    private static final String JAVA_SQL_DATE = "java.sql.Date";
    private static final Set<String> JAVA_SQL_DATE_TIME_TYPES = Stream.of(
            JAVA_SQL_TIMESTAMP,
            JAVA_SQL_TIME,
            JAVA_SQL_DATE
    ).collect(toSet());
    // Combinations of TemporalType and java.sql classes that do not need removal
    // TODO: maybe future recipe to handle these by creating a converter class
    // https://wiki.eclipse.org/EclipseLink/Examples/JPA/Migration/OpenJPA/Mappings#.40Temporal_on_java.sql.Date.2FTime.2FTimestamp_fields
    private static final Map<String, String> DO_NOT_REMOVE = Stream.of(new String[][]{
            {"DATE", JAVA_SQL_TIMESTAMP},
            {"TIME", JAVA_SQL_TIMESTAMP},
            {"TIMESTAMP", JAVA_SQL_DATE}
    }).collect(toMap(data -> data[0], data -> data[1]));

    String displayName = "Remove the `@Temporal` annotation for some `java.sql` attributes";

    String description = "OpenJPA persists the fields of attributes of type `java.sql.Date`, `java.sql.Time`, or `java.sql.Timestamp` " +
               "that have a `javax.persistence.Temporal` annotation, whereas EclipseLink throws an exception. " +
               "Remove the `@Temporal` annotation so the behavior in EclipseLink will match the behavior in OpenJPA.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(
                        new UsesType<>(TEMPORAL, true),
                        Preconditions.or(
                                new UsesType<>(JAVA_SQL_DATE, true),
                                new UsesType<>(JAVA_SQL_TIME, true),
                                new UsesType<>(JAVA_SQL_TIMESTAMP, true)
                        )
                ),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        return isUnsupported(multiVariable.getLeadingAnnotations(), multiVariable.getType()) ?
                                removeTemporal(multiVariable, ctx) : multiVariable;
                    }

                    @Override
                    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                        J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                        return m.getReturnTypeExpression() != null &&
                               isUnsupported(m.getLeadingAnnotations(), m.getReturnTypeExpression().getType()) ?
                                removeTemporal(m, ctx) : m;
                    }

                    private <T extends J> T removeTemporal(T attribute, ExecutionContext ctx) {
                        // RemoveAnnotation's visitor runs on this declaration only,
                        // so its own import removal never reaches the compilation unit.
                        maybeRemoveImport(TEMPORAL);
                        maybeRemoveImport("javax.persistence.TemporalType");
                        //noinspection unchecked
                        return (T) new RemoveAnnotation(TEMPORAL).getVisitor().visitNonNull(attribute, ctx, getCursor().getParentOrThrow());
                    }
                }
        );
    }

    private static boolean isUnsupported(List<J.Annotation> annotations, @Nullable JavaType type) {
        if (type == null || !JAVA_SQL_DATE_TIME_TYPES.contains(type.toString())) {
            return false;
        }
        for (J.Annotation annotation : annotations) {
            if (TypeUtils.isOfClassType(annotation.getType(), TEMPORAL)) {
                String temporalType = getTemporalType(annotation);
                return temporalType != null && !DO_NOT_REMOVE.get(temporalType).equals(type.toString());
            }
        }
        return false;
    }

    private static @Nullable String getTemporalType(J.Annotation temporal) {
        if (temporal.getArguments() == null || temporal.getArguments().isEmpty()) {
            return null;
        }
        Expression arg = temporal.getArguments().get(0);
        if (arg instanceof J.Assignment) {
            arg = ((J.Assignment) arg).getAssignment();
        }
        JavaType.Variable constant = null;
        if (arg instanceof J.Identifier) {
            constant = ((J.Identifier) arg).getFieldType();
        } else if (arg instanceof J.FieldAccess) {
            constant = ((J.FieldAccess) arg).getName().getFieldType();
        }
        if (constant == null ||
                !TypeUtils.isOfClassType(constant.getOwner(), "javax.persistence.TemporalType") ||
                !DO_NOT_REMOVE.containsKey(constant.getName())) {
            return null;
        }
        return constant.getName();
    }
}
