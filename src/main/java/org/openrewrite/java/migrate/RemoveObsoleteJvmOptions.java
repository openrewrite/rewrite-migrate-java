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
package org.openrewrite.java.migrate;

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.migrate.jvmoptions.JvmOptionsVisitor;
import org.openrewrite.java.migrate.jvmoptions.ObsoleteJvmOptions;
import org.openrewrite.java.migrate.table.ObsoleteJvmOptionsReport;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

@EqualsAndHashCode(callSuper = false)
@Value
public class RemoveObsoleteJvmOptions extends ScanningRecipe<ObsoleteJvmOptions> {

    @Option(displayName = "Target Java version",
            description = "Options that are obsolete or removed at this version are removed.",
            example = "17")
    Integer version;

    transient ObsoleteJvmOptionsReport report = new ObsoleteJvmOptionsReport(this);

    String displayName = "Remove JVM options that are obsolete at a Java version";

    String description = "Removes literal JVM options that the JVM ignores or rejects at the target Java version, " +
            "such as `-XX:MaxPermSize` or `-XX:+UseConcMarkSweepGC`, from Maven and Gradle build files, `.mvn/jvm.config`, " +
            "`gradle.properties`, Dockerfiles, YAML manifests and scripts. " +
            "A deprecated option that still has an effect is kept until it becomes obsolete. " +
            "Options built from placeholders, options that need a migration rather than a removal such as GC logging flags, " +
            "and text that mentions `IgnoreUnrecognizedVMOptions` or an OpenJ9 option are left alone. " +
            "Use `FindObsoleteJvmOptions` to list what remains.";

    Set<String> tags = new HashSet<>(Arrays.asList("java", "jvm"));

    @Override
    public ObsoleteJvmOptions getInitialValue(ExecutionContext ctx) {
        return ObsoleteJvmOptions.load();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(ObsoleteJvmOptions catalog) {
        return TreeVisitor.noop();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(ObsoleteJvmOptions catalog) {
        return new JvmOptionsVisitor(catalog, version, true, report);
    }
}
