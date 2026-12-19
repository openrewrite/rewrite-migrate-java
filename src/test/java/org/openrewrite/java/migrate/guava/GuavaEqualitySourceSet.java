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
package org.openrewrite.java.migrate.guava;

import org.openrewrite.SourceFile;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.openrewrite.Tree.randomId;

final class GuavaEqualitySourceSet {
    private GuavaEqualitySourceSet() {
    }

    // Inline tests have no build-produced source-set marker. Supply their actual
    // declared types as the classpath inventory, without changing source expectations.
    static void attach(List<SourceFile> sources) {
        List<JavaType.FullyQualified> types = new ArrayList<>();
        for (SourceFile source : sources) {
            if (source instanceof J.CompilationUnit) {
                for (J.ClassDeclaration declaration : ((J.CompilationUnit) source).getClasses()) {
                    if (declaration.getType() != null) {
                        types.add(declaration.getType());
                    }
                }
            }
        }
        JavaSourceSet marker = new JavaSourceSet(randomId(), "main", types, Collections.emptyMap());
        for (int i = 0; i < sources.size(); i++) {
            SourceFile source = sources.get(i);
            if (source instanceof J.CompilationUnit && !source.getMarkers().findFirst(JavaSourceSet.class).isPresent()) {
                sources.set(i, source.withMarkers(source.getMarkers().add(marker)));
            }
        }
    }
}
