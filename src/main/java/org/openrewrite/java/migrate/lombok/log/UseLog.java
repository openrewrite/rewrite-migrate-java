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
package org.openrewrite.java.migrate.lombok.log;

import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import static java.util.Collections.singleton;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseLog extends UseLogRecipeTemplate {

    private static final MethodMatcher CLASS_GET_NAME = new MethodMatcher("java.lang.Class getName()");

    @Override
    public String getDisplayName() {
        return getDisplayName("@Log");
    }

    @Override
    public String getDescription() {
        return getDescription("@Log", "java.util.logging.Logger");
    }

    @Option(displayName = "Name of the log field",
            description = FIELD_NAME_DESCRIPTION,
            example = "LOGGER",
            required = false)
    @Nullable
    String fieldName;

    @Override
    protected boolean isSupported(Settings settings) {
        return generatesLogger(settings, "javaUtilLogging");
    }

    @Override
    protected Set<String> getWrittenTypeNames() {
        return singleton("Log");
    }

    @Override
    protected TreeVisitor<?, ExecutionContext> getAnnotatingVisitor() {
        return new LogVisitor(
                "java.util.logging.Logger",
                "java.util.logging.Logger getLogger(String)",
                "lombok.extern.java.Log",
                fieldName) {

            @Override
            protected boolean isFactoryParameter(Expression argument, JavaType.FullyQualified classType) {
                return argument instanceof J.MethodInvocation &&
                        CLASS_GET_NAME.matches((J.MethodInvocation) argument) &&
                        isClassLiteral(((J.MethodInvocation) argument).getSelect(), classType);
            }
        }.withPrecondition();
    }
}
