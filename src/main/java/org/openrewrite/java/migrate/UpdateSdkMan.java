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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.binary.Binary;
import org.openrewrite.quark.Quark;
import org.openrewrite.remote.Remote;
import org.openrewrite.semver.LatestRelease;
import org.openrewrite.text.PlainText;
import org.openrewrite.text.PlainTextParser;

import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

@EqualsAndHashCode(callSuper = false)
@Value
public class UpdateSdkMan extends Recipe {

    /**
     * Candidates carry the vendor build between the version and the distribution, as in `17.0.20+1.1-zulu`, and that
     * lands in the qualifier the distribution is matched against. Only a build is tolerated ahead of the distribution,
     * so a variant such as `.crac-zulu` is still a distinct distribution rather than a match for plain `-zulu`.
     */
    private static final String BUILD_METADATA = "(\\+[^-]*)?";

    /**
     * A JavaFX or CRaC variant sits ahead of the build: older candidates spell it `11.0.25.fx-zulu`, newer ones
     * `11.0.33.0-fx+10-zulu`, so either spelling of the variant matches both.
     */
    private static final Pattern DISTRIBUTION = Pattern.compile("(?:[.-](?<variant>fx|crac))?(?:\\+[^-]*)?(?<vendor>-.*)");

    private static final Pattern JAVA_VERSION = Pattern.compile("(?m)^(\\s*java\\s*=\\s*)([^\\s#]*?)([.a-z]*-[^\\s#]*)");

    @Option(displayName = "Java version",
            description = "The Java version to update to. Use `latest.patch` to upgrade to the latest version within the current major version.",
            required = false,
            example = "17")
    @Nullable
    String newVersion;

    @Option(displayName = "Distribution",
            description = "The JVM distribution to use.",
            required = false,
            example = "tem")
    @Nullable
    String newDistribution;

    String displayName = "Update SDKMAN! Java version";

    String description = "Update the SDKMAN! JDK version in the `.sdkmanrc` file. Given a major release (e.g., 17), the recipe " +
                "will update the current distribution to the current default SDKMAN! version of the specified major " +
                "release. The distribution option can be used to specify a specific JVM distribution. " +
                "Note that these must correspond to valid SDKMAN! distributions.";

    @Override
    public Validated<Object> validate(ExecutionContext ctx) {
        return super.validate(ctx)
                .and(Validated.required("newVersion", newVersion)
                        .or(Validated.required("newDistribution", newDistribution)));
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> visitor = new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                SourceFile sourceFile = (SourceFile) requireNonNull(tree);
                if (sourceFile instanceof Quark || sourceFile instanceof Remote || sourceFile instanceof Binary) {
                    return sourceFile;
                }
                PlainText plainText = PlainTextParser.convert(sourceFile);

                Matcher matcher = JAVA_VERSION.matcher(plainText.getText());
                if (matcher.find()) {
                    String ver;
                    if ("latest.patch".equalsIgnoreCase(newVersion)) {
                        ver = matcher.group(2).split("\\.")[0];
                    } else if (newVersion == null) {
                        ver = matcher.group(2);
                    } else {
                        ver = newVersion;
                    }
                    String dist = newDistribution == null ? matcher.group(3) : "-" + newDistribution;
                    String newBasis = ver + dist;
                    Pattern majorPattern = Pattern.compile("^" + Pattern.quote(ver) + "[.+-].*");
                    String distPattern = distributionPattern(dist);
                    LatestRelease releaseComparator = new LatestRelease(distPattern);
                    String idealCandidate = readSdkmanJavaCandidates().stream()
                            .filter(candidate -> majorPattern.matcher(candidate).matches())
                            .filter(candidate -> releaseComparator.isValid(newBasis, candidate))
                            .max(releaseComparator)
                            .orElse(null);
                    if (idealCandidate != null && !isRequestedDowngrade(matcher.group(2) + dist, idealCandidate, distPattern)) {
                        return plainText.withText(matcher.replaceFirst("$1" + Matcher.quoteReplacement(idealCandidate)));
                    }
                }
                return sourceFile;
            }

            private String distributionPattern(String dist) {
                Matcher distribution = DISTRIBUTION.matcher(dist);
                if (!distribution.matches()) {
                    return BUILD_METADATA + Pattern.quote(dist);
                }
                String variant = distribution.group("variant");
                return (variant == null ? "" : "[.-]" + variant) + BUILD_METADATA + Pattern.quote(distribution.group("vendor"));
            }

            private boolean isRequestedDowngrade(String currentVersionWithNewDist, String requestedVersionWithDist, String dist) {
                return new LatestRelease(dist).compare(null, currentVersionWithNewDist, requestedVersionWithDist) > 0;
            }

            private List<String> readSdkmanJavaCandidates() {
                try (InputStream resourceAsStream = UpdateSdkMan.class.getResourceAsStream("/sdkman-java.csv");
                     InputStreamReader inputStreamReader = new InputStreamReader(resourceAsStream, StandardCharsets.UTF_8);
                     BufferedReader bufferedReader = new BufferedReader(inputStreamReader)) {
                    return bufferedReader.lines().collect(toList());
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        };
        return Preconditions.check(new FindSourceFiles(".sdkmanrc"), visitor);
    }
}
