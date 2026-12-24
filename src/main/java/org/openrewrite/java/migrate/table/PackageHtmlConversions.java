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
import org.jspecify.annotations.Nullable;
import org.openrewrite.Column;
import org.openrewrite.DataTable;
import org.openrewrite.Recipe;

public class PackageHtmlConversions extends DataTable<PackageHtmlConversions.Row> {

    public PackageHtmlConversions(Recipe recipe) {
        super(recipe,
                "`package.html` conversions",
                "What became of each `package.html`, and why those left in place were not converted.");
    }

    @Value
    public static class Row {
        @Column(displayName = "Source path",
                description = "The path of the `package.html`.")
        String sourcePath;

        @Column(displayName = "Outcome",
                description = "Whether the page was converted to a new `package-info.java`, merged into an existing one, or skipped.")
        Outcome outcome;

        @Column(displayName = "Reason",
                description = "Why the page was skipped.")
        @Nullable
        String reason;
    }

    public enum Outcome {
        CONVERTED,
        MERGED,
        SKIPPED
    }
}
