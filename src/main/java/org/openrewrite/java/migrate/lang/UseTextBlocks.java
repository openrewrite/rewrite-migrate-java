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
package org.openrewrite.java.migrate.lang;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.*;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.style.IntelliJ;
import org.openrewrite.java.style.TabsAndIndentsStyle;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;
import org.openrewrite.staticanalysis.java.JavaFileChecker;
import org.openrewrite.style.Style;

import static java.util.Collections.singleton;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;
import static org.openrewrite.Tree.randomId;
import static org.openrewrite.java.migrate.internal.GeneratedJavaSource.isGeneratedSource;

@EqualsAndHashCode(callSuper = false)
@Value
public class UseTextBlocks extends Recipe {
    private static final Pattern CONCATENATION_INDENT = Pattern.compile("\n([ \t]*)-");

    @Option(displayName = "Convert strings without newlines",
            description = "Whether strings without newlines should be converted to text blocks. " +
                          "The default value is true.",
            example = "true",
            required = false)
    boolean convertStringsWithoutNewlines;

    @Option(displayName = "Avoid line continuation escape sequences",
            description = "When enabled, the recipe avoids using `\\` line continuation escapes in text blocks " +
                          "where the content contains newlines. Non-newline-joined strings are placed on the same " +
                          "text block line instead. The default value is false.",
            example = "true",
            required = false)
    boolean avoidLineContinuations;

    public UseTextBlocks() {
        convertStringsWithoutNewlines = true;
        avoidLineContinuations = false;
    }

    public UseTextBlocks(boolean convertStringsWithoutNewlines) {
        this.convertStringsWithoutNewlines = convertStringsWithoutNewlines;
        this.avoidLineContinuations = false;
    }

    public UseTextBlocks(boolean convertStringsWithoutNewlines, boolean avoidLineContinuations) {
        this.convertStringsWithoutNewlines = convertStringsWithoutNewlines;
        this.avoidLineContinuations = avoidLineContinuations;
    }

    String displayName = "Use text blocks";

    String description = "Text blocks are easier to read than concatenated strings.";

    Set<String> tags = singleton("RSPEC-S6126");

    Duration estimatedEffortPerOccurrence = Duration.ofMinutes( 3 );

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext> preconditions = Preconditions.and(
                // A `"""` string of Groovy keeps its indentation and replaces `$`, and one of Kotlin has no escapes
                new JavaFileChecker<>(),
                new UsesJavaVersion<>(17)
        );
        return Preconditions.check(preconditions, new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                if (isGeneratedSource(cu)) {
                    return cu;
                }
                return super.visitCompilationUnit(cu, ctx);
            }

            @Override
            public J visitBinary(J.Binary binary, ExecutionContext ctx) {
                List<J.Literal> stringLiterals = new ArrayList<>();

                StringBuilder contentSb = new StringBuilder();
                StringBuilder concatenationSb = new StringBuilder();

                boolean allLiterals = allLiterals(binary);
                if (!allLiterals) {
                    return binary; // Not super.visitBinary(binary, ctx) because we don't want to visit the children
                }

                if (containsComments(binary)) {
                    return binary;
                }

                boolean flattenable = flatAdditiveStringLiterals(binary, stringLiterals, contentSb, concatenationSb);
                if (!flattenable) {
                    return super.visitBinary(binary, ctx);
                }

                boolean hasNewLineInConcatenation = containsNewLineInContent(concatenationSb.toString());
                if (!hasNewLineInConcatenation) {
                    return super.visitBinary(binary, ctx);
                }

                String content = contentSb.toString();
                if (containsNonTextCharacters(content) || endsLineWithStrippedWhitespace(content) ||
                    stringLiterals.stream().anyMatch(UseTextBlocks::hasOctalEscape)) {
                    // A decoded octal newline can occur inside an encoded table. Keep the entire
                    // concatenation intact so a nested prefix isn't converted on its own.
                    return binary;
                }

                if (!getCursor().firstEnclosingOrThrow(SourceFile.class).getCharset().newEncoder().canEncode(content)) {
                    // A text block has the character of a unicode escape itself, which would be written as `?`
                    return binary;
                }

                if (!convertStringsWithoutNewlines && !containsNewLineInContent(content)) {
                    return super.visitBinary(binary, ctx);
                }

                return toTextBlock(binary, content, stringLiterals, concatenationSb.toString());
            }


            private J.Literal toTextBlock(J.Binary binary, String content, List<J.Literal> stringLiterals, String concatenation) {
                final String passPhrase;
                try {
                    passPhrase = generatePassword(content);
                } catch (NoSuchAlgorithmException e) {
                    throw new RuntimeException(e);
                }

                StringBuilder sb = new StringBuilder();
                StringBuilder originalContent = new StringBuilder();
                stringLiterals = stringLiterals.stream()
                        .filter(s -> s.getValue() != null && !s.getValue().toString().isEmpty())
                        .collect(toList());
                boolean skipLineContinuations = avoidLineContinuations && containsNewLineInContent(content);
                for (int i = 0; i < stringLiterals.size(); i++) {
                    String s = requireNonNull(stringLiterals.get(i).getValue()).toString();
                    sb.append(s);
                    originalContent.append(s);
                    if (i != stringLiterals.size() - 1) {
                        String nextLine = requireNonNull(stringLiterals.get(i + 1).getValue()).toString();
                        char nextChar = nextLine.charAt(0);
                        if (!s.endsWith("\n") && nextChar != '\n' && !skipLineContinuations) {
                            sb.append(passPhrase);
                        }
                    }
                }

                TabsAndIndentsStyle style = Style.from(TabsAndIndentsStyle.class, getCursor().firstEnclosingOrThrow(SourceFile.class));
                String indentation = getIndents(concatenation,
                        style == null ? IntelliJ.tabsAndIndents().getTabSize() : style.getTabSize());

                // references:
                //  - https://docs.oracle.com/en/java/javase/14/docs/specs/text-blocks-jls.html
                //  - https://javaalmanac.io/features/textblocks/

                content = sb.toString();
                // escape backslashes
                content = content.replace("\\", "\\\\");
                // re-escape tab and form feed characters as escape sequences. A literal tab or form feed is
                // indistinguishable from incidental leading whitespace, so javac may strip it during text block
                // whitespace processing (JLS 3.10.6), silently changing the string's value.
                content = content.replace("\t", "\\t");
                content = content.replace("\f", "\\f");
                // escape triple quotes
                content = content.replace("\"\"\"", "\"\"\\\"");
                // preserve trailing spaces before a newline
                content = content.replace(" \n", "\\s\n");
                // preserve a trailing space on the final content line, which a text block would otherwise strip,
                // silently changing the string's value
                boolean endsWithTrailingSpace = content.endsWith(" ");
                if (endsWithTrailingSpace) {
                    content = content.substring(0, content.length() - 1) + "\\s";
                }
                boolean everyLineStartsWithWhitespace = everyLineStartsWithWhitespace(content.replace(passPhrase, "\n"));
                // Indent content and the closing delimiter without adding whitespace to empty lines.
                content = content.replaceAll("\n(?!\n)", "\n" + indentation);
                // handle line continuations
                content = content.replace(passPhrase, "\\\n" + indentation);

                // add first line
                content = "\n" + (content.startsWith("\n") ? "" : indentation) + content;

                // add last line to ensure the closing delimiter is in a new line to manage indentation & remove the
                // need to escape ending quote in the content. A trailing space additionally requires a line
                // continuation so the closing delimiter does not introduce a spurious newline. So does whitespace that
                // starts every line, which javac strips unless the closing delimiter's line has less of it.
                if (isEndsWithSpecialCharacters(sb.toString()) || endsWithTrailingSpace || everyLineStartsWithWhitespace) {
                    content = content + "\\\n" + indentation;
                }

                return new J.Literal(randomId(), binary.getPrefix(), Markers.EMPTY, originalContent.toString(),
                        String.format("\"\"\"%s\"\"\"", content), null, JavaType.Primitive.String);
            }

            private boolean isEndsWithSpecialCharacters(String content) {
                return content.endsWith("\"") ||
                       content.endsWith("=") ||
                       content.endsWith("}") ||
                       content.endsWith(";");
            }
        });
    }

    private static boolean containsNonTextCharacters(String content) {
        return content.codePoints().anyMatch(c -> {
            int type = Character.getType(c);
            return (Character.isISOControl(c) && c != '\n' && c != '\t' && c != '\f') ||
                   type == Character.FORMAT || type == Character.LINE_SEPARATOR ||
                   type == Character.PARAGRAPH_SEPARATOR || type == Character.PRIVATE_USE ||
                   type == Character.UNASSIGNED || type == Character.SURROGATE;
        });
    }

    // A text block strips trailing `Character.isWhitespace` from each line. Spaces, tabs and form feeds are escaped
    // to survive that, but whitespace such as U+3000 cannot be, as a unicode escape is translated before stripping.
    private static boolean endsLineWithStrippedWhitespace(String content) {
        for (String line : content.split("\n", -1)) {
            if (!line.isEmpty()) {
                int last = line.codePointBefore(line.length());
                if (Character.isWhitespace(last) && last != ' ' && last != '\t' && last != '\f') {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean everyLineStartsWithWhitespace(String content) {
        if (content.isEmpty() || content.endsWith("\n")) {
            // The closing delimiter is already on a line of its own.
            return false;
        }
        for (String line : content.split("\n")) {
            if (!line.isEmpty() && !Character.isWhitespace(line.charAt(0))) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasOctalEscape(J.Literal literal) {
        String source = requireNonNull(literal.getValueSource());
        for (int i = source.indexOf('\\'); i >= 0 && i + 1 < source.length(); i = source.indexOf('\\', i + 2)) {
            char escaped = source.charAt(i + 1);
            if (escaped >= '0' && escaped <= '7') {
                return true;
            }
        }
        return false;
    }

    private static boolean containsComments(Expression expression) {
        if (expression instanceof J.Binary) {
            J.Binary b = (J.Binary) expression;
            if (!b.getPrefix().getComments().isEmpty() ||
                !b.getPadding().getOperator().getBefore().getComments().isEmpty()) {
                return true;
            }
            return containsComments(b.getLeft()) || containsComments(b.getRight());
        }
        return expression instanceof J.Literal && !expression.getPrefix().getComments().isEmpty();
    }

    private static boolean allLiterals(Expression exp) {
        return isRegularStringLiteral(exp) || exp instanceof J.Binary &&
                                              ((J.Binary) exp).getOperator() == J.Binary.Type.Addition &&
                                              allLiterals(((J.Binary) exp).getLeft()) && allLiterals(((J.Binary) exp).getRight());
    }

    private static boolean flatAdditiveStringLiterals(Expression expression,
                                                      List<J.Literal> stringLiterals,
                                                      StringBuilder contentSb,
                                                      StringBuilder concatenationSb) {
        if (expression instanceof J.Binary) {
            J.Binary b = (J.Binary) expression;
            if (b.getOperator() != J.Binary.Type.Addition) {
                return false;
            }
            concatenationSb.append(b.getPrefix().getWhitespace()).append("-");
            concatenationSb.append(b.getPadding().getOperator().getBefore().getWhitespace()).append("-");
            return flatAdditiveStringLiterals(b.getLeft(), stringLiterals, contentSb, concatenationSb) &&
                    flatAdditiveStringLiterals(b.getRight(), stringLiterals, contentSb, concatenationSb);
        }
        if (isRegularStringLiteral(expression)) {
            J.Literal l = (J.Literal) expression;
            stringLiterals.add(l);
            contentSb.append(requireNonNull(l.getValue()));
            concatenationSb.append(l.getPrefix().getWhitespace()).append("-");
            return true;
        }

        return false;
    }

    private static boolean isRegularStringLiteral(Expression expr) {
        if (expr instanceof J.Literal) {
            J.Literal l = (J.Literal) expr;
            return TypeUtils.isString(l.getType()) &&
                   l.getValueSource() != null &&
                   !l.getValueSource().startsWith("\"\"\"") &&
                   // Defend against literals whose value still looks like the source (e.g. parser failed to
                   // decode supplementary characters encoded as surrogate pairs); skipping prevents emitting
                   // a broken text block that drops or re-escapes content.
                   !l.getValueSource().equals(l.getValue());
        }
        return false;
    }

    private static boolean containsNewLineInContent(String content) {
        // ignore the new line is the last character
        for (int i = 0; i < content.length() - 1; i++) {
            char c = content.charAt(i);
            if (c == '\n') {
                return true;
            }
        }
        return false;
    }

    private static String getIndents(String concatenation, int tabSize) {
        String tabAsSpaces = StringUtils.repeat(" ", tabSize);
        String indentation = "";
        int shortestWidth = Integer.MAX_VALUE;
        Matcher matcher = CONCATENATION_INDENT.matcher(concatenation);
        while (matcher.find()) {
            String prefix = matcher.group(1);
            String expanded = prefix.replace("\t", tabAsSpaces);
            if (expanded.length() < shortestWidth) {
                shortestWidth = expanded.length();
                indentation = prefix;
            }
        }
        return indentation;
    }

    private static String generatePassword(String originalStr) throws NoSuchAlgorithmException {
        final String SALT = "kun";
        String saltedStr = originalStr + SALT;

        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = md.digest(saltedStr.getBytes());

        String password = Base64.getEncoder().encodeToString(hashBytes);

        while (originalStr.contains(password)) {
            hashBytes = md.digest(password.getBytes());
            password = Base64.getEncoder().encodeToString(hashBytes);
        }

        return password;
    }
}
