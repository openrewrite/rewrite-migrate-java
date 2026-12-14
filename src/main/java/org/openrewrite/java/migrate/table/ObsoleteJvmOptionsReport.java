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

public class ObsoleteJvmOptionsReport extends DataTable<ObsoleteJvmOptionsReport.Row> {

    public ObsoleteJvmOptionsReport(Recipe recipe) {
        super(recipe, "Obsolete JVM options",
                "JVM options that are ignored or rejected by the JVM at the target Java version.");
    }

    @Value
    public static class Row {
        @Column(displayName = "Source file",
                description = "The file holding the option.")
        String sourceFile;

        @Column(displayName = "Setting",
                description = "The setting that holds the option, such as an XML tag, a property key, an environment variable or a Dockerfile instruction.")
        String setting;

        @Column(displayName = "Flag",
                description = "The option as written, with its value.")
        String flag;

        @Column(displayName = "Status at target",
                description = "`fatal` when the JVM refuses to start with it, `warning` when the JVM ignores it with a warning.")
        String status;

        @Column(displayName = "Replacement",
                description = "What to use instead, if anything.")
        String replacement;

        @Column(displayName = "Editable",
                description = "`yes` when `RemoveObsoleteJvmOptions` removes it, otherwise why it is left alone.")
        String editable;
    }
}
