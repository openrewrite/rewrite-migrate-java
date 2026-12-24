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

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.marker.JavaVersion;
import org.openrewrite.java.migrate.table.PackageHtmlConversions;
import org.openrewrite.java.tree.Comment;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Javadoc;
import org.openrewrite.java.tree.TextComment;
import org.openrewrite.marker.Markers;
import org.openrewrite.text.PlainText;
import org.openrewrite.tree.ParseError;
import org.openrewrite.xml.tree.Xml;

import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;
import static org.openrewrite.java.migrate.table.PackageHtmlConversions.Outcome.*;

@Value
@EqualsAndHashCode(callSuper = false)
public class ConvertPackageHtmlToPackageInfo extends ScanningRecipe<Map<Path, ConvertPackageHtmlToPackageInfo.Directory>> {

    private static final String PACKAGE_HTML = "package.html";
    private static final String PACKAGE_INFO = "package-info.java";

    private static final Pattern RESOURCES = Pattern.compile("(?:^|/)src/[^/]+/resources(?:/|$)");
    private static final Pattern MARKUP = Pattern.compile("<!--(.*?)-->|<(/?)(body|main|html)\\b[^>]*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern AROUND_BODY = Pattern.compile(
            "<!--.*?-->|<(head|title|style|script)\\b.*?</\\1\\s*>|</[^>]*>|<(?:[!?]|(?:html|head|title|meta|link|base|body|main)\\b)[^>]*>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LICENSE = Pattern.compile("licen[sc]e|copyright", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECLARES_CHARSET = Pattern.compile("(?:charset|encoding)\\s*=", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECLARES_LATIN_1 = Pattern.compile("(?:charset|encoding)\\s*=\\s*[\"']?(?:iso-8859-1|windows-1252)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRE_TAG = Pattern.compile("<(/?)pre\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern LITERAL_TAG = Pattern.compile("\\{@(?:code|literal|snippet)\\b");

    String displayName = "Convert `package.html` to `package-info.java`";

    String description = "Moves the package documentation in a `package.html` to the Javadoc of a `package-info.java`, which since Java 5 " +
            "is the recommended place for it and can also hold package annotations. A `package-info.java` without " +
            "Javadoc gains the documentation; when it already has Javadoc both files are left as they are.";

    transient PackageHtmlConversions conversions = new PackageHtmlConversions(this);

    @Override
    public Map<Path, Directory> getInitialValue(ExecutionContext ctx) {
        return new LinkedHashMap<>();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Map<Path, Directory> acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                SourceFile sourceFile = (SourceFile) requireNonNull(tree);
                if (isNamed(sourceFile, PACKAGE_HTML)) {
                    directory(acc, sourceFile).page = Page.read(sourceFile);
                } else if (sourceFile instanceof J.CompilationUnit && !isNamed(sourceFile, "module-info.java")) {
                    directory(acc, sourceFile).add((J.CompilationUnit) sourceFile);
                } else if (isNamed(sourceFile, PACKAGE_INFO)) {
                    directory(acc, sourceFile).packageInfo = PackageInfo.UNREADABLE;
                }
                return sourceFile;
            }
        };
    }

    @Override
    public Collection<? extends SourceFile> generate(Map<Path, Directory> acc, ExecutionContext ctx) {
        List<SourceFile> generated = new ArrayList<>();
        acc.forEach((path, directory) -> {
            if (directory.page != null && directory.packageInfo == PackageInfo.ABSENT && directory.skipReason() == null) {
                JavaParser.fromJavaVersion().build()
                        .parse(ctx, "package " + directory.packageNames.iterator().next() + ";" + directory.page.newline)
                        .map(cu -> (J.CompilationUnit) cu.withCharset(directory.charset))
                        .map(cu -> withDocumentation(cu, directory)
                                .withSourcePath(path.resolve(PACKAGE_INFO))
                                .withMarkers(directory.markers))
                        .forEach(generated::add);
            }
        });
        return generated;
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Map<Path, Directory> acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                SourceFile sourceFile = (SourceFile) requireNonNull(tree);
                Directory directory = acc.get(directoryOf(sourceFile));
                if (directory == null || directory.page == null) {
                    return sourceFile;
                }
                String skipReason = directory.skipReason();
                if (isNamed(sourceFile, PACKAGE_HTML)) {
                    conversions.insertRow(ctx, new PackageHtmlConversions.Row(
                            sourceFile.getSourcePath().toString(),
                            skipReason != null ? SKIPPED : directory.packageInfo == PackageInfo.ABSENT ? CONVERTED : MERGED,
                            skipReason));
                    return skipReason == null ? null : sourceFile;
                }
                if (skipReason == null && directory.packageInfo == PackageInfo.WITHOUT_JAVADOC && isNamed(sourceFile, PACKAGE_INFO)) {
                    return withDocumentation((J.CompilationUnit) sourceFile, directory);
                }
                return sourceFile;
            }
        };
    }

    private static J.CompilationUnit withDocumentation(J.CompilationUnit packageInfo, Directory directory) {
        Page page = requireNonNull(directory.page);
        Charset charset = packageInfo.getCharset().equals(directory.charset) ? directory.charset : StandardCharsets.US_ASCII;
        String newline = packageInfo.printAll().contains("\r\n") ? "\r\n" : "\n";
        List<Comment> comments = packageInfo.getPrefix().getComments();
        if (comments.stream().noneMatch(comment -> LICENSE.matcher(comment.printComment(new Cursor(null, packageInfo))).find())) {
            comments = ListUtils.concatAll(page.headers(charset, newline), comments);
        }
        return packageInfo.withPrefix(packageInfo.getPrefix()
                .withComments(ListUtils.concat(comments, page.javadoc(charset, newline))));
    }

    private static boolean isNamed(SourceFile sourceFile, String fileName) {
        return sourceFile.getSourcePath().endsWith(fileName);
    }

    private static Path directoryOf(SourceFile sourceFile) {
        Path parent = sourceFile.getSourcePath().getParent();
        return parent == null ? Paths.get("") : parent;
    }

    private static Directory directory(Map<Path, Directory> acc, SourceFile sourceFile) {
        return acc.computeIfAbsent(directoryOf(sourceFile), Directory::new);
    }

    private enum PackageInfo {
        ABSENT,
        WITHOUT_JAVADOC,
        WITH_JAVADOC,
        UNREADABLE
    }

    @RequiredArgsConstructor
    public static class Directory {
        final Path path;

        @Nullable
        Page page;

        PackageInfo packageInfo = PackageInfo.ABSENT;
        final Set<String> packageNames = new HashSet<>();
        Charset charset = StandardCharsets.UTF_8;
        Markers markers = Markers.EMPTY;

        void add(J.CompilationUnit cu) {
            if (isNamed(cu, PACKAGE_INFO)) {
                packageInfo = cu.getPrefix().getComments().stream().anyMatch(Directory::isJavadoc) ?
                        PackageInfo.WITH_JAVADOC : PackageInfo.WITHOUT_JAVADOC;
            }
            // A file of only ASCII characters reads as UTF-8 whatever the project encoding is
            if (StandardCharsets.UTF_8.equals(charset)) {
                charset = cu.getCharset();
            }
            if (packageNames.isEmpty()) {
                markers = Markers.build(cu.getMarkers().getMarkers().stream()
                        .filter(m -> m instanceof JavaProject || m instanceof JavaSourceSet || m instanceof JavaVersion)
                        .collect(toList()));
            }
            packageNames.add(cu.getPackageDeclaration() == null ? "" : cu.getPackageDeclaration().getPackageName());
        }

        private static boolean isJavadoc(Comment comment) {
            return comment instanceof Javadoc ||
                    comment instanceof TextComment && ((TextComment) comment).getText().startsWith(comment.isMultiline() ? "*" : "/");
        }

        private String sourceRoot() {
            String directory = PathUtils.separatorsToUnix(path.toString());
            String packagePath = packageNames.iterator().next().replace('.', '/');
            return directory.endsWith(packagePath) ? directory.substring(0, directory.length() - packagePath.length()) : directory;
        }

        @Nullable
        String skipReason() {
            if (packageNames.isEmpty()) {
                return "There are no Java sources in the same directory";
            }
            if (packageNames.size() > 1) {
                return "The Java sources in the same directory declare different packages";
            }
            if (packageNames.contains("")) {
                return "The Java sources in the same directory are in the default package";
            }
            if (RESOURCES.matcher(sourceRoot()).find()) {
                return "The Java sources in the same directory are resources";
            }
            if (packageInfo == PackageInfo.WITH_JAVADOC) {
                return "The existing package-info.java already has Javadoc";
            }
            if (packageInfo == PackageInfo.UNREADABLE) {
                return "The existing package-info.java could not be parsed";
            }
            if (requireNonNull(page).unreadableReason == null && !page.isDecoded() &&
                    (packageInfo != PackageInfo.ABSENT || !page.charset.equals(charset))) {
                return "The encoding of the page is not certain";
            }
            return page.unreadableReason;
        }
    }

    @Value
    private static class Page {
        String body;
        List<String> licenses;
        Charset charset;
        String newline;

        /// Whether the characters are known to be the ones the author wrote. When they are not, only a file in the same
        /// encoding still gets the bytes right.
        boolean decoded;

        @Nullable
        String unreadableReason;

        /// Follows how Javadoc finds the documentation, which goes by the text. The elements of the parsed page are no
        /// guide, as a stray end tag either closes `<body>` early or keeps the page from being parsed at all.
        static Page read(SourceFile sourceFile) {
            if (!(sourceFile instanceof Xml.Document || sourceFile instanceof PlainText || sourceFile instanceof ParseError)) {
                return unreadable("The page is not text");
            }
            String source = sourceFile.printAll();
            List<String> licenses = new ArrayList<>();
            int start = -1;
            int end = -1;
            String element = "body";
            Matcher markup = MARKUP.matcher(source);
            while (markup.find()) {
                String name = markup.group(3) == null ? "" : markup.group(3).toLowerCase();
                if (name.isEmpty()) {
                    if ((start < 0 || end >= 0) && LICENSE.matcher(markup.group(1)).find()) {
                        licenses.add(markup.group(1));
                    }
                } else if (markup.group(2).isEmpty()) {
                    if (start < 0 && "body".equals(name) ||
                            start >= 0 && end < 0 && "main".equals(name) && StringUtils.isBlank(source.substring(start, markup.start()))) {
                        start = markup.end();
                        element = name;
                    }
                } else if (start >= 0 && end < 0 && (element.equals(name) || !"main".equals(name))) {
                    end = markup.start();
                }
            }
            if (start < 0) {
                return unreadable("The page does not have a <body>");
            }
            if (end < 0) {
                end = source.length();
            }
            String body = source.substring(start, end);
            if (StringUtils.isBlank(body)) {
                return unreadable("The <body> is empty");
            }
            String head = source.substring(0, start);
            if (!StringUtils.isBlank(AROUND_BODY.matcher(head).replaceAll("")) ||
                    !StringUtils.isBlank(AROUND_BODY.matcher(source.substring(end)).replaceAll(""))) {
                return unreadable("The page has content outside of its <body>");
            }
            if (hasCommentEndInLiteralTag(body)) {
                return unreadable("The page has a `*/` in a {@code} or {@literal} tag, where it can not be escaped");
            }
            // An escape character starts the other characters of a 7-bit encoding, such as ISO-2022-JP
            if (source.indexOf('\uFFFD') >= 0 || source.indexOf('\u001B') >= 0) {
                return unreadable("The page has characters that could not be decoded");
            }
            boolean decoded = isDecoded(source, head, sourceFile.getCharset());
            // The second byte of a multi-byte character can look like a backslash, which must then not be escaped
            if (!decoded && (DECLARES_CHARSET.matcher(head).find() || body.contains("\\u"))) {
                return unreadable("The encoding of the page is not certain");
            }
            return new Page(body, licenses, sourceFile.getCharset(), source.contains("\r\n") ? "\r\n" : "\n", decoded, null);
        }

        private static Page unreadable(String reason) {
            return new Page("", emptyList(), StandardCharsets.UTF_8, "\n", true, reason);
        }

        /// The parser does not look at the charset a page declares, and reads what is not UTF-8 as Windows-1252, which
        /// browsers also take ISO-8859-1 to mean.
        private static boolean isDecoded(String source, String head, Charset charset) {
            return StandardCharsets.UTF_8.equals(charset) ||
                    source.chars().allMatch(c -> c < 128) ||
                    DECLARES_LATIN_1.matcher(head).find();
        }

        private static boolean hasCommentEndInLiteralTag(String body) {
            Matcher tag = LITERAL_TAG.matcher(body);
            while (tag.find()) {
                int depth = 1;
                for (int i = tag.end(); i < body.length() && depth > 0; i++) {
                    if (body.startsWith("*/", i)) {
                        return true;
                    }
                    depth += body.charAt(i) == '{' ? 1 : body.charAt(i) == '}' ? -1 : 0;
                }
            }
            return false;
        }

        List<Comment> headers(Charset charset, String newline) {
            return licenses.stream()
                    .map(license -> comment("", withoutCommentDelimiters(license), charset, newline))
                    .collect(toList());
        }

        Comment javadoc(Charset charset, String newline) {
            return comment("*", body, charset, newline);
        }

        private static String withoutCommentDelimiters(String license) {
            return license.replaceAll("(?m)^[ \\t]*/\\*+|\\*+/[ \\t]*$", "")
                    .replaceAll("(?m)^[ \\t]*\\*(?!/)", "");
        }

        private Comment comment(String open, String text, Charset charset, String newline) {
            String commentText = lines(escape(text, !this.charset.equals(charset))).stream()
                    .map(line -> line.isEmpty() ? " *" : " * " + line)
                    .collect(joining(newline, open + newline, newline + " "));
            return new TextComment(true, commentText, newline, Markers.EMPTY);
        }

        /// Java reads Unicode escapes in comments too, so a backslash before a `u` has to be escaped itself. Only an
        /// even number of backslashes before it lets a backslash start an escape.
        private static String escape(String text, boolean asciiOnly) {
            StringBuilder escaped = new StringBuilder(text.length());
            int backslashes = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                char next = i + 1 < text.length() ? text.charAt(i + 1) : ' ';
                if (c == '/' && i > 0 && text.charAt(i - 1) == '*') {
                    escaped.append("&#47;");
                } else if (asciiOnly && c > 127 ||
                        c == '\\' && backslashes % 2 == 0 && (next == 'u' || asciiOnly && next > 127)) {
                    escaped.append(String.format("\\u%04x", (int) c));
                } else {
                    escaped.append(c);
                }
                backslashes = c == '\\' ? backslashes + 1 : 0;
            }
            return escaped.toString();
        }

        /// The lines without surrounding blank lines and shared indentation, except in `<pre>` where it is content.
        private static List<String> lines(String text) {
            String[] raw = text.split("\\r?\\n", -1);
            boolean[] preformatted = new boolean[raw.length];
            boolean inPre = false;
            int indent = Integer.MAX_VALUE;
            for (int i = 0; i < raw.length; i++) {
                preformatted[i] = inPre;
                if (i > 0 && !inPre && !StringUtils.isBlank(raw[i])) {
                    indent = Math.min(indent, StringUtils.indent(raw[i]).length());
                }
                Matcher pre = PRE_TAG.matcher(raw[i]);
                while (pre.find()) {
                    inPre = pre.group(1).isEmpty();
                }
            }

            List<String> lines = new ArrayList<>();
            for (int i = 0; i < raw.length; i++) {
                if (StringUtils.isBlank(raw[i])) {
                    lines.add("");
                } else if (preformatted[i]) {
                    lines.add(raw[i]);
                } else {
                    // The first line starts right after the opening tag, so it does not have the indentation of the others
                    int stripped = i == 0 ? StringUtils.indent(raw[i]).length() : indent;
                    lines.add(raw[i].substring(stripped).replaceAll("\\s+$", ""));
                }
            }
            while (!lines.isEmpty() && lines.get(0).isEmpty()) {
                lines.remove(0);
            }
            while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
                lines.remove(lines.size() - 1);
            }
            return lines;
        }
    }
}
