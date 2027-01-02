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
package org.openrewrite.java.migrate;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.search.UsesMethod;

public class ArrayStoreExceptionToTypeNotPresentException extends Recipe {

    private static final String ARRAY_STORE_EXCEPTION = "java.lang.ArrayStoreException";
    private static final String CLASS_GET_ANNOTATION = "java.lang.Class getAnnotation(java.lang.Class)";

    @Getter
    final String displayName = "Catch `TypeNotPresentException` thrown by `Class.getAnnotation()`";

    @Getter
    final String description = "Also catch `TypeNotPresentException` where `ArrayStoreException` is caught around `Class.getAnnotation()`, which throws the former since Java 11.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(CLASS_GET_ANNOTATION),
                new CatchAlsoVisitor(CLASS_GET_ANNOTATION, ARRAY_STORE_EXCEPTION, TypeNotPresentException.class));
    }
}
