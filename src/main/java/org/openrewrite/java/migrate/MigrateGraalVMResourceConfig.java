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

import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.json.JsonIsoVisitor;
import org.openrewrite.json.tree.Json;
import org.openrewrite.json.tree.JsonRightPadded;
import org.openrewrite.json.tree.JsonValue;
import org.openrewrite.json.tree.Space;
import org.openrewrite.marker.Markers;
import org.openrewrite.marker.SearchResult;

import static java.util.Collections.singletonList;

@Value
@EqualsAndHashCode(callSuper = false)
public class MigrateGraalVMResourceConfig extends Recipe {

    String displayName = "Migrate GraalVM `resource-config.json` to glob patterns";

    String description = "Migrates GraalVM `native-image` `resource-config.json` files from the legacy regex pattern format " +
            "(JDK 21 and earlier) to the new glob pattern format (JDK 23+). " +
            "Moves the patterns that a glob can express to the `globs` list. " +
            "Other patterns and `excludes` stay in `resources`, which GraalVM still reads.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new FindSourceFiles("**/resource-config.json"),
                new ResourceConfigVisitor()
        );
    }

    private static class ResourceConfigVisitor extends JsonIsoVisitor<ExecutionContext> {
        private static final String PARTIAL_GLOBSTAR =
                "This pattern would become a glob where `**` is only part of a path segment, which isn't allowed. Convert it by hand.";

        @Override
        public Json.Document visitDocument(Json.Document document, ExecutionContext ctx) {
            Json.Document doc = super.visitDocument(document, ctx);
            JsonValue value = doc.getValue();

            if (!(value instanceof Json.JsonObject)) {
                return doc;
            }

            Json.JsonObject root = (Json.JsonObject) value;
            Json.Member resourcesMember = findMember(root, "resources");

            if (resourcesMember == null) {
                return doc;
            }

            // `resources` is a list in `reachability-metadata.json`, but GraalVM reads globs in this file only from `globs`
            if (resourcesMember.getValue() instanceof Json.Array) {
                return findMember(root, "globs") == null && holdsOnlyGlobs((Json.Array) resourcesMember.getValue()) ?
                        doc.withValue(replaceMember(root, resourcesMember, singletonList(withKey(resourcesMember, "resources", "globs")))) :
                        doc;
            }

            // Check if in old format (resources is an object with includes/excludes)
            if (!(resourcesMember.getValue() instanceof Json.JsonObject)) {
                return doc;
            }

            Json.JsonObject resourcesObj = (Json.JsonObject) resourcesMember.getValue();
            Json.Member includesMember = findMember(resourcesObj, "includes");
            if (includesMember == null || !(includesMember.getValue() instanceof Json.Array) || findMember(root, "globs") != null) {
                return doc;
            }
            Json.Array includesArray = (Json.Array) includesMember.getValue();

            List<JsonValue> globs = new ArrayList<>();
            List<JsonValue> remaining = new ArrayList<>();
            boolean hasUnconvertiblePatterns = false;
            for (JsonValue entry : includesArray.getValues()) {
                ConvertedEntry converted = entry instanceof Json.JsonObject ? convertPatternEntry((Json.JsonObject) entry) : null;
                if (converted == null) {
                    remaining.add(entry);
                } else if (converted.hasWarning) {
                    remaining.add(converted.entry);
                    hasUnconvertiblePatterns = true;
                } else {
                    globs.add(converted.entry);
                }
            }

            List<Json> newMembers = new ArrayList<>();
            if (!globs.isEmpty()) {
                Json.Array globsArray = withValues(includesArray, globs).withId(Tree.randomId()).withPrefix(resourcesObj.getPrefix());
                newMembers.add(withKey(resourcesMember, "resources", "globs").withId(Tree.randomId()).withValue(globsArray));
            }
            // GraalVM still reads patterns from `resources`, and its `excludes` also apply to globs
            if (globs.isEmpty() || !remaining.isEmpty() || findMember(resourcesObj, "excludes") != null) {
                Json.Member newIncludes = includesMember.withValue(withValues(includesArray, remaining));
                newMembers.add(resourcesMember.withValue(replaceMember(resourcesObj, includesMember, singletonList(newIncludes))));
            }
            if (globs.isEmpty() && !hasUnconvertiblePatterns) {
                return doc;
            }
            doc = doc.withValue(replaceMember(root, resourcesMember, newMembers));

            if (hasUnconvertiblePatterns) {
                doc = SearchResult.found(doc, "Some patterns below could not be converted to globs. Rewrite the marked ones by hand.");
            }

            return doc;
        }

        private static boolean holdsOnlyGlobs(Json.Array entries) {
            return entries.getValues().stream().allMatch(entry -> entry instanceof Json.JsonObject &&
                    findMember((Json.JsonObject) entry, "glob") != null && findMember((Json.JsonObject) entry, "pattern") == null);
        }

        private static Json.JsonObject replaceMember(Json.JsonObject object, Json.Member member, List<Json> replacements) {
            return object.getPadding().withMembers(ListUtils.flatMap(object.getPadding().getMembers(), padded -> {
                if (padded.getElement() != member) {
                    return padded;
                }
                if (replacements.size() == 1) {
                    return padded.withElement(replacements.get(0));
                }
                List<JsonRightPadded<Json>> newMembers = new ArrayList<>();
                for (int i = 0; i < replacements.size(); i++) {
                    newMembers.add(padded.withElement(replacements.get(i))
                            .withAfter(i == replacements.size() - 1 ? padded.getAfter() : Space.EMPTY));
                }
                return newMembers;
            }));
        }

        /**
         * The space before the closing bracket belongs to the last value, so it has to move to the new last one.
         */
        private static Json.Array withValues(Json.Array array, List<JsonValue> values) {
            List<JsonRightPadded<JsonValue>> oldValues = array.getPadding().getValues();
            if (values.isEmpty()) {
                return array.getPadding().withValues(singletonList(new JsonRightPadded<>(
                        new Json.Empty(Tree.randomId(), Space.EMPTY, Markers.EMPTY), Space.EMPTY, Markers.EMPTY)));
            }
            if (values.size() == oldValues.size()) {
                return array.getPadding().withValues(ListUtils.map(oldValues, (i, padded) -> padded.withElement(values.get(i))));
            }
            List<JsonRightPadded<JsonValue>> newValues = new ArrayList<>();
            for (int i = 0; i < values.size(); i++) {
                newValues.add(new JsonRightPadded<>(values.get(i),
                        i == values.size() - 1 ? oldValues.get(oldValues.size() - 1).getAfter() : Space.EMPTY, Markers.EMPTY));
            }
            return array.getPadding().withValues(newValues);
        }

        private static Json.Member withKey(Json.Member member, String oldName, String newName) {
            if (member.getKey() instanceof Json.Literal) {
                Json.Literal key = (Json.Literal) member.getKey();
                return member.getPadding().withKey(member.getPadding().getKey()
                        .withElement(key.withSource(key.getSource().replace(oldName, newName)).withValue(newName)));
            }
            Json.Identifier key = (Json.Identifier) member.getKey();
            return member.getPadding().withKey(member.getPadding().getKey().withElement(key.withName(newName)));
        }

        @RequiredArgsConstructor(access = AccessLevel.PACKAGE)
        private static final class ConvertedEntry {
            final Json.JsonObject entry;
            final boolean hasWarning;
        }

        private @Nullable ConvertedEntry convertPatternEntry(Json.JsonObject entryObj) {
            Json.Member patternMember = findMember(entryObj, "pattern");
            if (patternMember == null) {
                // Already in glob format or unknown format, keep as is
                return new ConvertedEntry(entryObj, false);
            }

            String patternValue = getLiteralValue(patternMember.getValue());
            if (patternValue == null) {
                return new ConvertedEntry(entryObj, false);
            }

            // The parser keeps JSON's escapes, so a single backslash arrives as two
            String regex = patternValue.replace("\\\\", "\\");
            int moduleEnd = regex.indexOf(':');
            String module = moduleEnd < 0 ? null : regex.substring(0, moduleEnd);
            ConversionResult result = convertRegexToGlob(regex.substring(moduleEnd + 1));

            if (!result.isSuccessful()) {
                // Mark the entry for manual review but keep the original pattern
                return new ConvertedEntry(
                        SearchResult.found(entryObj, result.warningMessage),
                        true
                );
            }

            List<Json> newMembers = new ArrayList<>();
            Json.Member globMember = createMember(patternMember, "glob", result.glob);
            if (module != null) {
                newMembers.add(createMember(patternMember, "module", module));
                globMember = globMember.withPrefix(patternMember.getPrefix().getWhitespace().contains("\n") ?
                        patternMember.getPrefix() : Space.SINGLE_SPACE);
            }
            newMembers.add(globMember);
            Json.JsonObject newEntry = replaceMember(entryObj, patternMember, newMembers);
            return new ConvertedEntry(newEntry, false);
        }

        private static Json.Member createMember(Json.Member patternMember, String name, String value) {
            Json.Literal oldValue = (Json.Literal) patternMember.getValue();
            return withKey(patternMember, "pattern", name)
                    .withId(Tree.randomId())
                    .withValue(oldValue.withSource("\"" + escapeJsonString(value) + "\"").withValue(value));
        }

        private static Json.@Nullable Member findMember(Json.JsonObject obj, String keyName) {
            for (JsonRightPadded<Json> paddedMember : obj.getPadding().getMembers()) {
                if (paddedMember.getElement() instanceof Json.Member) {
                    Json.Member member = (Json.Member) paddedMember.getElement();
                    if (keyName.equals(getKeyName(member))) {
                        return member;
                    }
                }
            }
            return null;
        }

        private static @Nullable String getKeyName(Json.Member member) {
            if (member.getKey() instanceof Json.Literal) {
                Object value = ((Json.Literal) member.getKey()).getValue();
                return value instanceof String ? (String) value : null;
            }
            if (member.getKey() instanceof Json.Identifier) {
                return ((Json.Identifier) member.getKey()).getName();
            }
            return null;
        }

        private static @Nullable String getLiteralValue(JsonValue value) {
            if (value instanceof Json.Literal) {
                Object v = ((Json.Literal) value).getValue();
                return v instanceof String ? (String) v : null;
            }
            return null;
        }

        private static String escapeJsonString(String s) {
            StringBuilder sb = new StringBuilder();
            for (char c : s.toCharArray()) {
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        sb.append(c);
                }
            }
            return sb.toString();
        }

        @RequiredArgsConstructor(access = AccessLevel.PACKAGE)
        private static final class ConversionResult {
            final @Nullable String glob;
            final @Nullable String warningMessage;

            boolean isSuccessful() {
                return glob != null;
            }
        }

        private static ConversionResult convertRegexToGlob(String regex) {
            if (StringUtils.isNullOrEmpty(regex)) {
                return new ConversionResult(null, "This pattern is empty, so there is no glob to convert it to.");
            }

            StringBuilder glob = new StringBuilder();
            for (int i = 0; i < regex.length(); i++) {
                char c = regex.charAt(i);
                if (regex.startsWith("\\Q", i)) {
                    int end = regex.indexOf("\\E", i);
                    end = end < 0 ? regex.length() : end;
                    regex.substring(i + 2, end).chars().forEach(literal -> appendLiteral(glob, (char) literal));
                    i = end + 1;
                } else if (c == '\\' && i + 1 < regex.length() && !Character.isLetterOrDigit(regex.charAt(i + 1))) {
                    appendLiteral(glob, regex.charAt(++i));
                } else if (regex.startsWith("[^/]*", i) || regex.startsWith("[^/]+", i)) {
                    glob.append('*');
                    i += 4;
                } else if (regex.startsWith(".*", i)) {
                    if (glob.length() > 0 && glob.charAt(glob.length() - 1) != '/') {
                        return new ConversionResult(null, PARTIAL_GLOBSTAR);
                    }
                    glob.append("**");
                    i++;
                    if (i + 1 < regex.length() && regex.charAt(i + 1) != '/') {
                        // `.*\.txt` also matches part of a file name
                        glob.append("/*");
                    }
                } else {
                    String unconvertibleReason = findUnconvertibleConstruct(regex, i);
                    if (unconvertibleReason != null) {
                        return new ConversionResult(null, unconvertibleReason);
                    }
                    appendLiteral(glob, c);
                }
            }

            String validationError = validateGlob(glob.toString());
            return validationError == null ? new ConversionResult(glob.toString(), null) : new ConversionResult(null, validationError);
        }

        private static void appendLiteral(StringBuilder glob, char c) {
            if ("*?[]{}\\".indexOf(c) >= 0) {
                glob.append('\\');
            }
            glob.append(c);
        }

        private static @Nullable String findUnconvertibleConstruct(String regex, int i) {
            switch (regex.charAt(i)) {
                case '\\':
                    return i + 1 < regex.length() && Character.isDigit(regex.charAt(i + 1)) ?
                            "A glob can't express the backreference in this pattern. Convert it by hand." :
                            "A glob can't express a character class such as `\\d`. Convert this pattern by hand.";
                case '[':
                    return "A glob can't express the character class in this pattern. Convert it by hand.";
                case '(':
                    if (regex.startsWith("(?", i) && !regex.startsWith("(?:", i)) {
                        return "A glob can't express the lookahead or lookbehind in this pattern. Convert it by hand.";
                    }
                    return regex.contains("|") ?
                            "A glob can't express the alternatives in this pattern. Write one glob for each of them." :
                            "A glob can't express the group in this pattern. Convert it by hand.";
                case '|':
                    return "A glob can't express the alternatives in this pattern. Write one glob for each of them.";
                case '{':
                    return "A glob can't express a quantifier such as `{2,3}`. Convert this pattern by hand.";
                case '*':
                case '+':
                    return "A glob can't express the repetition marked with `" + regex.charAt(i) + "` in this pattern. Convert it by hand.";
                case '?':
                    return "A glob can't express the optional part marked with `?` in this pattern. Convert it by hand.";
                case '^':
                case '$':
                    return "A glob can't express the anchors `^` and `$`. Convert this pattern by hand.";
                default:
                    return null;
            }
        }

        private static @Nullable String validateGlob(String glob) {
            if (glob.isEmpty()) {
                return "This pattern would become an empty glob. Convert it by hand.";
            }

            if (glob.endsWith("/")) {
                return "This pattern would become a glob that ends with `/`, which isn't allowed. Convert it by hand.";
            }

            if (glob.contains("***")) {
                return "This pattern would become a glob with more than two `*` in a row, which isn't allowed. Convert it by hand.";
            }

            if (glob.contains("//")) {
                return "This pattern would become a glob with an empty path segment (`//`), which isn't allowed. Convert it by hand.";
            }

            if (glob.contains("**/**")) {
                return "This pattern would become a glob with two `**` in a row, which isn't allowed. Convert it by hand.";
            }

            // Globstar (**) must be the entire path segment
            for (String segment : glob.split("/")) {
                if (segment.contains("**") && !"**".equals(segment)) {
                    return PARTIAL_GLOBSTAR;
                }
            }

            return null;
        }
    }
}
