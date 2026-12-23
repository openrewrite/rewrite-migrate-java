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
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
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
import org.openrewrite.xml.XmlVisitor;
import org.openrewrite.xml.tree.Content;
import org.openrewrite.xml.tree.Xml;

import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;
import static org.openrewrite.java.migrate.table.PackageHtmlConversions.Outcome.*;

@Value
@EqualsAndHashCode(callSuper = false)
public class ConvertPackageHtmlToPackageInfo extends ScanningRecipe<Map<Path, ConvertPackageHtmlToPackageInfo.Directory>> {

    private static final String PACKAGE_HTML = "package.html";
    private static final String PACKAGE_INFO = "package-info.java";

    private static final Pattern BODY = Pattern.compile("<body\\b[^>]*>(.*)</body\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HTML_COMMENT = Pattern.compile("<!--(.*?)-->", Pattern.DOTALL);
    private static final Pattern LICENSE = Pattern.compile("licen[sc]e|copyright", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECLARED_CHARSET = Pattern.compile("(?:charset|encoding)\\s*=\\s*[\"']?([\\w.:-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRE_TAG = Pattern.compile("<(/?)pre\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern COMMENT_END_IN_LITERAL_TAG = Pattern.compile("\\{@(?:code|literal|snippet)\\b[^}]*\\*/");
    private static final Pattern UNICODE_ESCAPE = Pattern.compile("(?<!\\\\)((?:\\\\\\\\)*)\\\\u");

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
                String source = directory.page.header(directory.charset) +
                        directory.page.javadoc(directory.charset) + directory.page.newline +
                        "package " + directory.packageNames.iterator().next() + ";" + directory.page.newline;
                JavaParser.fromJavaVersion().build()
                        .parse(ctx, source)
                        .map(cu -> (SourceFile) cu
                                .withSourcePath(path.resolve(PACKAGE_INFO))
                                .withMarkers(directory.markers))
                        .map(cu -> (SourceFile) cu.withCharset(directory.charset))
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
                    return withJavadoc((J.CompilationUnit) sourceFile, directory.page);
                }
                return sourceFile;
            }
        };
    }

    private static J.CompilationUnit withJavadoc(J.CompilationUnit packageInfo, Page page) {
        String javadoc = page.javadoc(packageInfo.getCharset());
        Comment comment = new TextComment(true, javadoc.substring("/*".length(), javadoc.length() - "*/".length()),
                page.newline, Markers.EMPTY);
        return packageInfo.withPrefix(packageInfo.getPrefix()
                .withComments(ListUtils.concat(packageInfo.getPrefix().getComments(), comment)));
    }

    private static boolean isNamed(SourceFile sourceFile, String fileName) {
        return sourceFile.getSourcePath().endsWith(fileName);
    }

    private static Path directoryOf(SourceFile sourceFile) {
        Path parent = sourceFile.getSourcePath().getParent();
        return parent == null ? Paths.get("") : parent;
    }

    private static Directory directory(Map<Path, Directory> acc, SourceFile sourceFile) {
        return acc.computeIfAbsent(directoryOf(sourceFile), path -> new Directory());
    }

    private enum PackageInfo {
        ABSENT,
        WITHOUT_JAVADOC,
        WITH_JAVADOC,
        UNREADABLE
    }

    public static class Directory {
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
            if (packageNames.isEmpty()) {
                charset = cu.getCharset();
                markers = Markers.build(cu.getMarkers().getMarkers().stream()
                        .filter(m -> m instanceof JavaProject || m instanceof JavaSourceSet || m instanceof JavaVersion)
                        .collect(toList()));
            }
            packageNames.add(cu.getPackageDeclaration() == null ? "" : cu.getPackageDeclaration().getPackageName());
        }

        private static boolean isJavadoc(Comment comment) {
            return comment instanceof Javadoc ||
                    comment instanceof TextComment && comment.isMultiline() && ((TextComment) comment).getText().startsWith("*");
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
            if (packageInfo == PackageInfo.WITH_JAVADOC) {
                return "The existing package-info.java already has Javadoc";
            }
            if (packageInfo == PackageInfo.UNREADABLE) {
                return "The existing package-info.java could not be parsed";
            }
            return requireNonNull(page).unreadableReason;
        }
    }

    @Value
    private static class Page {
        String body;
        List<String> licenses;
        String newline;

        @Nullable
        String unreadableReason;

        static Page read(SourceFile sourceFile) {
            List<String> bodies = new ArrayList<>();
            List<String> comments = new ArrayList<>();
            if (sourceFile instanceof Xml.Document) {
                new XmlVisitor<Integer>() {
                    @Override
                    public Xml visitTag(Xml.Tag tag, Integer p) {
                        if (!"body".equalsIgnoreCase(tag.getName())) {
                            return super.visitTag(tag, p);
                        }
                        List<? extends Content> content = tag.getContent();
                        bodies.add(content == null ? "" : content.stream().map(c -> c.print(getCursor())).collect(joining()));
                        return tag;
                    }

                    @Override
                    public Xml visitComment(Xml.Comment comment, Integer p) {
                        comments.add(comment.getText());
                        return comment;
                    }
                }.visit(sourceFile, 0);
            } else if (sourceFile instanceof PlainText) {
                // A stray closing tag keeps a page from parsing as markup, but does not move where its body starts and ends
                String text = ((PlainText) sourceFile).getText();
                Matcher body = BODY.matcher(text);
                if (body.find()) {
                    bodies.add(body.group(1));
                    Matcher comment = HTML_COMMENT.matcher(text.substring(0, body.start()) + text.substring(body.end()));
                    while (comment.find()) {
                        comments.add(comment.group(1));
                    }
                }
            }
            if (bodies.size() != 1) {
                return unreadable("The page does not have a single <body>");
            }
            if (bodies.get(0).trim().isEmpty()) {
                return unreadable("The <body> is empty");
            }
            if (COMMENT_END_IN_LITERAL_TAG.matcher(bodies.get(0)).find()) {
                return unreadable("The page has a `*/` in a {@code} or {@literal} tag, where it can not be escaped");
            }

            String source = sourceFile.printAll();
            Charset misreadCharset = misreadCharset(source, sourceFile.getCharset());
            if (misreadCharset != null && source.indexOf('\uFFFD') >= 0) {
                return unreadable("The page is not readable in the charset it declares");
            }
            return new Page(
                    decode(bodies.get(0), sourceFile.getCharset(), misreadCharset),
                    comments.stream()
                            .filter(comment -> LICENSE.matcher(comment).find())
                            .map(comment -> decode(comment, sourceFile.getCharset(), misreadCharset))
                            .collect(toList()),
                    source.contains("\r\n") ? "\r\n" : "\n",
                    null);
        }

        private static Page unreadable(String reason) {
            return new Page("", new ArrayList<>(), "\n", reason);
        }

        /// The charset a page declares, when the parser had to read it in another. The parser does not look at the
        /// declaration, and reads what is not UTF-8 as Windows-1252, which browsers also take ISO-8859-1 to mean.
        private static @Nullable Charset misreadCharset(String source, Charset readAs) {
            Matcher declared = DECLARED_CHARSET.matcher(source);
            if (StandardCharsets.UTF_8.equals(readAs) || !declared.find()) {
                return null;
            }
            try {
                Charset charset = Charset.forName(declared.group(1));
                return charset.equals(readAs) || charset.equals(StandardCharsets.UTF_8) ||
                        charset.equals(StandardCharsets.ISO_8859_1) || charset.equals(StandardCharsets.US_ASCII) ?
                        null : charset;
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        private static String decode(String text, Charset readAs, @Nullable Charset misreadCharset) {
            return misreadCharset == null ? text : new String(text.getBytes(readAs), misreadCharset);
        }

        String header(Charset charset) {
            return licenses.stream()
                    .map(license -> comment("/*", withoutCommentDelimiters(license), charset) + newline)
                    .collect(joining());
        }

        String javadoc(Charset charset) {
            return comment("/**", body, charset);
        }

        private static String withoutCommentDelimiters(String license) {
            return license.replaceAll("(?m)^[ \\t]*(?:/\\*+|\\*+/)[ \\t]*$", "")
                    .replaceAll("(?m)^[ \\t]*\\*(?!/)", "");
        }

        private String comment(String open, String text, Charset charset) {
            return lines(escape(text, charset)).stream()
                    .map(line -> line.isEmpty() ? " *" : " * " + line)
                    .collect(joining(newline, open + newline, newline + " */"));
        }

        /// Java reads Unicode escapes in comments too, so a backslash before a `u` has to be escaped itself, and an
        /// escape is how to write a character the project encoding does not have.
        private static String escape(String text, Charset charset) {
            String escaped = UNICODE_ESCAPE.matcher(text.replace("*/", "*&#47;")).replaceAll("$1\\\\u005cu");
            CharsetEncoder encoder = charset.newEncoder();
            if (encoder.canEncode(escaped)) {
                return escaped;
            }
            StringBuilder encodable = new StringBuilder();
            escaped.codePoints().forEach(codePoint -> {
                String character = new String(Character.toChars(codePoint));
                if (encoder.canEncode(character)) {
                    encodable.append(character);
                } else {
                    character.chars().forEach(c -> encodable.append(String.format("\\u%04x", c)));
                }
            });
            return encodable.toString();
        }

        /// The lines without surrounding blank lines and shared indentation, except in `<pre>` where it is content.
        private static List<String> lines(String text) {
            String[] raw = text.split("\\r?\\n", -1);
            boolean[] preformatted = new boolean[raw.length];
            boolean inPre = false;
            int indent = Integer.MAX_VALUE;
            for (int i = 0; i < raw.length; i++) {
                preformatted[i] = inPre;
                if (i > 0 && !inPre && !raw[i].trim().isEmpty()) {
                    indent = Math.min(indent, indentOf(raw[i]));
                }
                Matcher pre = PRE_TAG.matcher(raw[i]);
                while (pre.find()) {
                    inPre = pre.group(1).isEmpty();
                }
            }

            List<String> lines = new ArrayList<>();
            for (int i = 0; i < raw.length; i++) {
                if (raw[i].trim().isEmpty()) {
                    lines.add("");
                } else if (preformatted[i]) {
                    lines.add(raw[i]);
                } else {
                    // The first line starts right after the opening tag, so it does not have the indentation of the others
                    int stripped = i == 0 ? indentOf(raw[i]) : indent;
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

        private static int indentOf(String line) {
            int indent = 0;
            while (indent < line.length() && Character.isWhitespace(line.charAt(indent))) {
                indent++;
            }
            return indent;
        }
    }
}
