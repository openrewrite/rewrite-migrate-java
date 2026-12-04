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
package org.openrewrite.java.migrate.table;

import lombok.Value;
import org.openrewrite.Column;
import org.openrewrite.DataTable;
import org.openrewrite.Recipe;

public class UnsupportedLambdaRuntimeTargets extends DataTable<UnsupportedLambdaRuntimeTargets.Row> {

    public UnsupportedLambdaRuntimeTargets(Recipe recipe) {
        super(
                recipe,
                "Java Lambda runtimes left unchanged",
                "Lambda runtimes that were not upgraded because AWS Lambda offers no managed runtime for the target Java version."
        );
    }

    @Value
    public static class Row {

        @Column(displayName = "Source path",
                description = "The path of the file holding the Lambda runtime.")
        String sourcePath;

        @Column(displayName = "Runtime",
                description = "The Lambda runtime identifier that was left unchanged.")
        String runtime;

        @Column(displayName = "Target Java version",
                description = "The Java version that was asked for.")
        int targetVersion;

        @Column(displayName = "Reason",
                description = "Why the runtime was not upgraded.")
        String reason;
    }
}
