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
package org.openrewrite.java.migrate.jvmoptions;

import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.docker.DockerIsoVisitor;
import org.openrewrite.docker.tree.Docker;
import org.openrewrite.gradle.IsBuildGradle;
import org.openrewrite.groovy.tree.G;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.DeleteStatement;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.migrate.table.ObsoleteJvmOptionsReport;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.MavenIsoVisitor;
import org.openrewrite.properties.PropertiesIsoVisitor;
import org.openrewrite.properties.tree.Properties;
import org.openrewrite.text.PlainText;
import org.openrewrite.text.PlainTextVisitor;
import org.openrewrite.xml.RemoveContentVisitor;
import org.openrewrite.xml.tree.Xml;
import org.openrewrite.yaml.YamlIsoVisitor;
import org.openrewrite.yaml.tree.Yaml;

import static org.openrewrite.internal.StringUtils.isBlank;

/**
 * Finds, or removes, obsolete JVM options in the literal values of the files that hold them.
 */
public class JvmOptionsVisitor extends TreeVisitor<Tree, ExecutionContext> {

    private static final Pattern ENV_NAME = Pattern.compile("(?i)(_?java_?opts|java_tool_options|jdk_java_options|_java_options|jvm_?args|jvm_?opts|jvm_?options|maven_opts|gradle_opts|catalina_opts|javaopts|jvmargs|jvmoptions|.*_java_opts)");
    private static final Pattern PLAIN_TEXT_FILE = Pattern.compile("(?i)(.*\\.(sh|bash|zsh|ksh|cmd|bat|vmoptions|options)|jvm\\.config|maven\\.config|\\.?jvmopts|\\.?sbtopts|procfile)");

    private final ObsoleteJvmOptions catalog;
    private final int target;
    private final @Nullable ObsoleteJvmOptionsReport report;
    private final boolean remove;

    /**
     * @param report the table to report obsolete options in, or {@code null} to remove them instead
     */
    public JvmOptionsVisitor(ObsoleteJvmOptions catalog, int target, @Nullable ObsoleteJvmOptionsReport report) {
        this.catalog = catalog;
        this.target = target;
        this.report = report;
        this.remove = report == null;
    }

    @Override
    public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
        if (tree instanceof Xml.Document) {
            return new PomEditor(this).visit(tree, ctx);
        } else if (tree instanceof Properties.File) {
            return new PropertiesEditor(this).visit(tree, ctx);
        } else if (tree instanceof JavaSourceFile && IsBuildGradle.matches(((SourceFile) tree).getSourcePath())) {
            return new GradleEditor(this).visit(tree, ctx);
        } else if (tree instanceof Yaml.Documents) {
            return new YamlEditor(this).visit(tree, ctx);
        } else if (tree instanceof Docker.File) {
            return new DockerEditor(this).visit(tree, ctx);
        } else if (tree instanceof PlainText) {
            if (PLAIN_TEXT_FILE.matcher(fileName((SourceFile) tree)).matches()) {
                return new PlainTextEditor(this).visit(tree, ctx);
            }
        }
        return tree;
    }

    private static String fileName(SourceFile sf) {
        return sf.getSourcePath().getFileName().toString();
    }

    private String edit(String text, SourceFile file, String setting, ExecutionContext ctx, boolean[] found) {
        return edit(text, () -> text, file, setting, ctx, found);
    }

    /**
     * Reports the obsolete options in the text when finding, and returns the text without the removable ones when removing.
     * The first element of {@code found} is set when the text holds an obsolete option.
     *
     * @param scope the text that holds this text together with its sibling options, which decides whether they are
     *              tolerated on purpose or meant for OpenJ9
     */
    private String edit(String text, Supplier<String> scope, SourceFile file, String setting, ExecutionContext ctx, boolean[] found) {
        List<ObsoleteJvmOptions.Occurrence> occurrences = ListUtils.filter(catalog.scan(text), o -> !o.getOption().statusAt(target).isEmpty());
        if (occurrences.isEmpty()) {
            return text;
        }
        found[0] = true;
        boolean guarded = ObsoleteJvmOptions.isGuarded(scope.get());
        if (report == null) {
            return guarded ? text : catalog.remove(text, occurrences, target);
        }
        for (ObsoleteJvmOptions.Occurrence o : occurrences) {
            String editable = guarded ? "no: tolerated on purpose or OpenJ9" :
                    !o.isLiteral() ? "no: dynamic value" :
                            o.getOption().isRemovableAt(target) ? "yes" : "no: needs a migration, not a removal";
            report.insertRow(ctx, new ObsoleteJvmOptionsReport.Row(file.getSourcePath().toString(), setting, o.getText(),
                    o.getOption().statusAt(target), o.getOption().getReplacement(), editable));
        }
        return text;
    }

    private static class PomEditor extends MavenIsoVisitor<ExecutionContext> {
        private static final Pattern POM_SETTING = Pattern.compile("(?i).*(argline|jvmargs?|jvmarguments|jvmflags|jvmoptions|javaopts|java[._]opts|maven_opts|vmargs).*|argument|arg|commandlineargs");

        private final JvmOptionsVisitor options;

        PomEditor(JvmOptionsVisitor options) {
            this.options = options;
        }

        @Override
        public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
            Xml.Tag t = super.visitTag(tag, ctx);
            if (!POM_SETTING.matcher(t.getName()).matches()) {
                return t;
            }
            Optional<String> value = t.getValue();
            if (!value.isPresent()) {
                return t;
            }
            boolean[] found = new boolean[1];
            Cursor parent = getCursor().getParentTreeCursor();
            Supplier<String> scope = () -> parent.getValue() instanceof Xml.Tag ? ((Xml.Tag) parent.getValue()).printTrimmed(parent.getParentTreeCursor()) : value.get();
            String edited = options.edit(value.get(), scope, getCursor().firstEnclosingOrThrow(Xml.Document.class), t.getName(), ctx, found);
            if (!found[0]) {
                return t;
            }
            if (!options.remove) {
                return SearchResult.found(t);
            }
            if (edited.equals(value.get())) {
                return t;
            }
            if (isBlank(edited)) {
                doAfterVisit(new RemoveContentVisitor<>(t, false, false));
                return t;
            }
            return t.withValue(edited);
        }
    }

    private static class PropertiesEditor extends PropertiesIsoVisitor<ExecutionContext> {
        private static final Pattern PROPERTY_KEY = Pattern.compile("(?i).*(argline|jvmargs?|jvmarguments|jvmflags|jvmoptions|javaopts|java[._]opts|maven_opts|vmargs|_opts|_options).*");

        private final JvmOptionsVisitor options;

        PropertiesEditor(JvmOptionsVisitor options) {
            this.options = options;
        }

        @Override
        public Properties.@Nullable Entry visitEntry(Properties.Entry entry, ExecutionContext ctx) {
            Properties.Entry e = super.visitEntry(entry, ctx);
            if (!PROPERTY_KEY.matcher(e.getKey()).matches()) {
                return e;
            }
            String value = e.getValue().getText();
            boolean[] found = new boolean[1];
            String edited = options.edit(value, getCursor().firstEnclosingOrThrow(Properties.File.class), e.getKey(), ctx, found);
            if (!found[0]) {
                return e;
            }
            if (!options.remove) {
                return SearchResult.found(e);
            }
            if (edited.equals(value) || isMultiLine(e)) {
                return e;
            }
            return isBlank(edited) ? null : e.withValue(e.getValue().withText(edited));
        }

        private boolean isMultiLine(Properties.Entry entry) {
            String printed = entry.printTrimmed(getCursor().getParentOrThrow());
            return printed.contains("\\\n") || printed.contains("\\\r");
        }
    }

    private static class GradleEditor extends JavaIsoVisitor<ExecutionContext> {
        private static final String JAVA_FORK_OPTIONS = "org.gradle.process.JavaForkOptions";
        private static final String JAVA_APPLICATION = "org.gradle.api.plugins.JavaApplication";
        private static final MethodMatcher JVM_ARGS = new MethodMatcher(JAVA_FORK_OPTIONS + " *vmArgs(..)", true);
        private static final MethodMatcher APPLICATION_DEFAULT_JVM_ARGS = new MethodMatcher(JAVA_APPLICATION + " setApplicationDefaultJvmArgs(..)", true);
        private static final MethodMatcher ADD_TO_COLLECTION = new MethodMatcher("java.util.Collection add*(..)", true);
        private static final MethodMatcher KOTLIN_LIST_OF = new MethodMatcher("kotlin.collections.CollectionsKt *istOf(..)");
        private static final MethodMatcher ARRAYS_AS_LIST = new MethodMatcher("java.util.Arrays asList(..)");
        private static final MethodMatcher LIST_OF = new MethodMatcher("java.util.List of(..)");

        private final JvmOptionsVisitor options;
        private final Set<UUID> emptied = new HashSet<>();

        GradleEditor(JvmOptionsVisitor options) {
            this.options = options;
        }

        @Override
        public J.Literal visitLiteral(J.Literal literal, ExecutionContext ctx) {
            J.Literal l = super.visitLiteral(literal, ctx);
            if (!(l.getValue() instanceof String)) {
                return l;
            }
            String setting = jvmArgsSetting();
            if (setting == null) {
                return l;
            }
            String value = (String) l.getValue();
            Cursor parentCursor = getCursor().getParentTreeCursor();
            Object parent = parentCursor.getValue();
            boolean inList = parent instanceof J.MethodInvocation ||
                             parent instanceof J.NewArray || parent instanceof G.ListLiteral;
            Supplier<String> scope = () -> inList ? ((J) parent).printTrimmed(parentCursor.getParentTreeCursor()) : value;
            boolean[] found = new boolean[1];
            String edited = options.edit(value, scope, getCursor().firstEnclosingOrThrow(JavaSourceFile.class), setting, ctx, found);
            if (!found[0]) {
                return l;
            }
            if (!options.remove) {
                return SearchResult.found(l);
            }
            String source = l.getValueSource();
            if (edited.equals(value) || !isPlainQuoted(source)) {
                return l;
            }
            if (isBlank(edited)) {
                if (inList) {
                    emptied.add(l.getId());
                }
                return l;
            }
            if (source.indexOf('\\') >= 0) {
                return l;
            }
            String quote = source.substring(0, 1);
            return l.withValue(edited).withValueSource(quote + edited + quote);
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
            List<Expression> remaining = dropEmptied(m.getArguments());
            if (remaining == m.getArguments()) {
                return m;
            }
            if (remaining.isEmpty() || remaining.size() == 1 && remaining.get(0) instanceof J.Empty) {
                if (getCursor().getParentTreeCursor().getValue() instanceof J.Block) {
                    doAfterVisit(new DeleteStatement<>(m));
                    return m;
                }
            }
            return m.withArguments(remaining);
        }

        @Override
        public J.NewArray visitNewArray(J.NewArray newArray, ExecutionContext ctx) {
            J.NewArray n = super.visitNewArray(newArray, ctx);
            return n.getInitializer() == null ? n : n.withInitializer(dropEmptied(n.getInitializer()));
        }

        @Override
        public J postVisit(J tree, ExecutionContext ctx) {
            if (tree instanceof G.ListLiteral) {
                G.ListLiteral list = (G.ListLiteral) tree;
                return list.withElements(dropEmptied(list.getElements()));
            }
            return tree;
        }

        private List<Expression> dropEmptied(List<Expression> elements) {
            if (emptied.isEmpty() || elements.stream().noneMatch(e -> emptied.contains(e.getId()))) {
                return elements;
            }
            Expression first = elements.get(0);
            List<Expression> result = ListUtils.map(elements, e -> emptied.contains(e.getId()) ? null : e);
            if (emptied.contains(first.getId()) && !result.isEmpty()) {
                result = ListUtils.mapFirst(result, e -> e.withPrefix(first.getPrefix()));
            }
            return result;
        }

        private boolean isPlainQuoted(@Nullable String source) {
            if (source == null || source.length() < 2 || source.startsWith("\"\"\"") || source.startsWith("'''")) {
                return false;
            }
            char quote = source.charAt(0);
            return (quote == '"' || quote == '\'') && source.charAt(source.length() - 1) == quote;
        }

        /**
         * @return the name of the setting the literal is an option of, or {@code null} when it is not a JVM option
         */
        private @Nullable String jvmArgsSetting() {
            int depth = 0;
            for (Cursor c = getCursor().getParent(); c != null && depth < 8; c = c.getParent(), depth++) {
                Object v = c.getValue();
                if (v instanceof J.MethodInvocation) {
                    J.MethodInvocation mi = (J.MethodInvocation) v;
                    if (JVM_ARGS.matches(mi) || APPLICATION_DEFAULT_JVM_ARGS.matches(mi)) {
                        return mi.getSimpleName();
                    }
                    if (ADD_TO_COLLECTION.matches(mi)) {
                        return jvmArgsProperty(mi.getSelect());
                    }
                    if (!KOTLIN_LIST_OF.matches(mi) && !ARRAYS_AS_LIST.matches(mi) && !LIST_OF.matches(mi)) {
                        return null;
                    }
                } else if (v instanceof J.Assignment) {
                    return jvmArgsProperty(((J.Assignment) v).getVariable());
                } else if (v instanceof J.AssignmentOperation) {
                    return jvmArgsProperty(((J.AssignmentOperation) v).getVariable());
                } else if (v instanceof J.Block || v instanceof J.Lambda || v instanceof JavaSourceFile) {
                    return null;
                }
            }
            return null;
        }

        private @Nullable String jvmArgsProperty(@Nullable Expression property) {
            JavaType.Variable field = property instanceof J.Identifier ? ((J.Identifier) property).getFieldType() :
                    property instanceof J.FieldAccess ? ((J.FieldAccess) property).getName().getFieldType() : null;
            if (field == null) {
                return null;
            }
            String name = field.getName();
            if (("jvmArgs".equals(name) || "allJvmArgs".equals(name)) && TypeUtils.isAssignableTo(JAVA_FORK_OPTIONS, field.getOwner()) ||
                "applicationDefaultJvmArgs".equals(name) && TypeUtils.isAssignableTo(JAVA_APPLICATION, field.getOwner())) {
                return name;
            }
            return null;
        }
    }

    private static class YamlEditor extends YamlIsoVisitor<ExecutionContext> {
        private static final Pattern ARG_LIST_KEY = Pattern.compile("(?i)(args|command|jvmargs|jvmoptions|javaopts|java_opts)");

        private final JvmOptionsVisitor options;

        YamlEditor(JvmOptionsVisitor options) {
            this.options = options;
        }

        @Override
        public Yaml.Mapping.Entry visitMappingEntry(Yaml.Mapping.Entry entry, ExecutionContext ctx) {
            Yaml.Mapping.Entry e = super.visitMappingEntry(entry, ctx);
            if (e.getValue() instanceof Yaml.Scalar && ENV_NAME.matcher(e.getKey().getValue()).matches()) {
                Yaml.Scalar edited = editScalar((Yaml.Scalar) e.getValue(), e.getKey().getValue(), ctx);
                return edited == e.getValue() ? e : e.withValue(edited);
            }
            return e;
        }

        @Override
        public Yaml.Mapping visitMapping(Yaml.Mapping mapping, ExecutionContext ctx) {
            Yaml.Mapping m = super.visitMapping(mapping, ctx);
            String envName = null;
            for (Yaml.Mapping.Entry e : m.getEntries()) {
                if ("name".equals(e.getKey().getValue()) && e.getValue() instanceof Yaml.Scalar) {
                    String name = ((Yaml.Scalar) e.getValue()).getValue();
                    if (ENV_NAME.matcher(name).matches()) {
                        envName = name;
                    }
                }
            }
            if (envName == null) {
                return m;
            }
            String name = envName;
            return m.withEntries(ListUtils.map(m.getEntries(), e -> {
                if ("value".equals(e.getKey().getValue()) && e.getValue() instanceof Yaml.Scalar) {
                    Yaml.Scalar edited = editScalar((Yaml.Scalar) e.getValue(), name, ctx);
                    return edited == e.getValue() ? e : e.withValue(edited);
                }
                return e;
            }));
        }

        @Override
        public Yaml.Sequence visitSequence(Yaml.Sequence sequence, ExecutionContext ctx) {
            Yaml.Sequence s = super.visitSequence(sequence, ctx);
            Object parent = getCursor().getParentTreeCursor().getValue();
            if (!(parent instanceof Yaml.Mapping.Entry) || !ARG_LIST_KEY.matcher(((Yaml.Mapping.Entry) parent).getKey().getValue()).matches()) {
                return s;
            }
            String key = ((Yaml.Mapping.Entry) parent).getKey().getValue();
            Cursor cursor = getCursor();
            Supplier<String> scope = () -> s.printTrimmed(cursor.getParentOrThrow());
            Yaml.Sequence.Entry first = s.getEntries().isEmpty() ? null : s.getEntries().get(0);
            Yaml.Sequence result = s.withEntries(ListUtils.map(s.getEntries(), e -> {
                if (!(e.getBlock() instanceof Yaml.Scalar)) {
                    return e;
                }
                Yaml.Scalar scalar = (Yaml.Scalar) e.getBlock();
                boolean[] found = new boolean[1];
                String edited = options.edit(scalar.getValue(), scope, getCursor().firstEnclosingOrThrow(Yaml.Documents.class), key, ctx, found);
                if (!found[0]) {
                    return e;
                }
                if (!options.remove) {
                    return e.withBlock(SearchResult.found(scalar));
                }
                if (edited.equals(scalar.getValue())) {
                    return e;
                }
                return isBlank(edited) ? null : e.withBlock(scalar.withValue(edited));
            }));
            if (first != null && result != s && !result.getEntries().isEmpty() &&
                !result.getEntries().get(0).getId().equals(first.getId())) {
                return result.withEntries(ListUtils.mapFirst(result.getEntries(), e -> e.withPrefix(first.getPrefix()).withBlock(e.getBlock().withPrefix(first.getBlock().getPrefix()))));
            }
            return result;
        }

        private Yaml.Scalar editScalar(Yaml.Scalar scalar, String setting, ExecutionContext ctx) {
            boolean[] found = new boolean[1];
            String edited = options.edit(scalar.getValue(), getCursor().firstEnclosingOrThrow(Yaml.Documents.class), setting, ctx, found);
            if (!found[0]) {
                return scalar;
            }
            if (!options.remove) {
                return SearchResult.found(scalar);
            }
            if (edited.equals(scalar.getValue()) || isBlank(edited) && scalar.getStyle() == Yaml.Scalar.Style.PLAIN) {
                return scalar;
            }
            return scalar.withValue(edited);
        }
    }

    private static class DockerEditor extends DockerIsoVisitor<ExecutionContext> {
        private final JvmOptionsVisitor options;

        DockerEditor(JvmOptionsVisitor options) {
            this.options = options;
        }

        @Override
        public Docker.Env.EnvPair visitEnvPair(Docker.Env.EnvPair pair, ExecutionContext ctx) {
            Docker.Env.EnvPair p = super.visitEnvPair(pair, ctx);
            if (!ENV_NAME.matcher(p.getKey().getText()).matches()) {
                return p;
            }
            boolean[] found = new boolean[1];
            Docker.File file = getCursor().firstEnclosingOrThrow(Docker.File.class);
            List<Docker.ArgumentContent> contents = p.getValue().getContents();
            Supplier<String> scope = () -> literalTexts(contents);
            List<Docker.ArgumentContent> edited = ListUtils.map(contents, c -> {
                if (!(c instanceof Docker.Literal)) {
                    return c;
                }
                Docker.Literal lit = (Docker.Literal) c;
                String text = options.edit(lit.getText(), scope, file, "ENV " + p.getKey().getText(), ctx, found);
                return text.equals(lit.getText()) ? c : lit.withText(text);
            });
            if (!found[0]) {
                return p;
            }
            if (!options.remove) {
                return p.withValue(SearchResult.found(p.getValue()));
            }
            if (edited == contents) {
                return p;
            }
            return p.withValue(p.getValue().withContents(edited));
        }

        @Override
        public Docker.Cmd visitCmd(Docker.Cmd cmd, ExecutionContext ctx) {
            Docker.Cmd c = super.visitCmd(cmd, ctx);
            Docker.CommandForm form = editCommand(c.getCommand(), "CMD", ctx);
            return form == c.getCommand() ? c : c.withCommand(form);
        }

        @Override
        public Docker.Entrypoint visitEntrypoint(Docker.Entrypoint entrypoint, ExecutionContext ctx) {
            Docker.Entrypoint e = super.visitEntrypoint(entrypoint, ctx);
            Docker.CommandForm form = editCommand(e.getCommand(), "ENTRYPOINT", ctx);
            return form == e.getCommand() ? e : e.withCommand(form);
        }

        private Docker.CommandForm editCommand(Docker.CommandForm form, String setting, ExecutionContext ctx) {
            Docker.File file = getCursor().firstEnclosingOrThrow(Docker.File.class);
            if (form instanceof Docker.ShellForm) {
                Docker.Literal arg = ((Docker.ShellForm) form).getArgument();
                boolean[] found = new boolean[1];
                String edited = options.edit(arg.getText(), file, setting, ctx, found);
                if (!found[0]) {
                    return form;
                }
                if (!options.remove) {
                    return SearchResult.found(form);
                }
                return edited.equals(arg.getText()) ? form : ((Docker.ShellForm) form).withArgument(arg.withText(edited));
            }
            if (form instanceof Docker.ExecForm) {
                Docker.ExecForm exec = (Docker.ExecForm) form;
                Supplier<String> scope = () -> literalTexts(exec.getArguments());
                boolean[] any = new boolean[1];
                List<Docker.Literal> edited = ListUtils.map(exec.getArguments(), a -> {
                    boolean[] found = new boolean[1];
                    String text = options.edit(a.getText(), scope, file, setting, ctx, found);
                    any[0] |= found[0];
                    if (!options.remove || text.equals(a.getText())) {
                        return a;
                    }
                    return isBlank(text) ? null : a.withText(text);
                });
                if (!any[0]) {
                    return form;
                }
                return options.remove ? exec.withArguments(edited) : SearchResult.found(form);
            }
            return form;
        }

        private String literalTexts(List<? extends Docker> parts) {
            StringBuilder sb = new StringBuilder();
            for (Docker part : parts) {
                if (part instanceof Docker.Literal) {
                    sb.append(((Docker.Literal) part).getText()).append(' ');
                }
            }
            return sb.toString();
        }
    }

    private static class PlainTextEditor extends PlainTextVisitor<ExecutionContext> {
        private static final Pattern BLANK_OR_CONTINUATION = Pattern.compile("\\s*[\\\\^]?\\s*");
        private static final Pattern CONDITIONAL = Pattern.compile("(?i)\\s*(if|elif|case|while|until|\\[\\[?)\\b.*|.*(==|!=|=~|\\bgrep\\b|\\bfindstr\\b|\\bsed\\b|\\bawk\\b).*");
        private static final Pattern COMMENT_OR_ECHO = Pattern.compile("(?i)\\s*(#|//|::|rem\\b|echo\\b|printf\\b)");

        private final JvmOptionsVisitor options;

        PlainTextEditor(JvmOptionsVisitor options) {
            this.options = options;
        }

        @Override
        public PlainText visitText(PlainText text, ExecutionContext ctx) {
            if (options.catalog.scan(text.getText()).isEmpty()) {
                return text;
            }
            String name = fileName(text);
            boolean[] found = new boolean[1];
            StringBuilder out = new StringBuilder();
            for (String line : text.getText().split("(?<=\n)")) {
                String body = line.endsWith("\r\n") ? line.substring(0, line.length() - 2) : line.endsWith("\n") ? line.substring(0, line.length() - 1) : line;
                if (COMMENT_OR_ECHO.matcher(body).lookingAt() || CONDITIONAL.matcher(body).matches()) {
                    out.append(line);
                    continue;
                }
                String ending = line.substring(body.length());
                String edited = options.edit(body, text::getText, text, name, ctx, found);
                if (!body.equals(edited) && BLANK_OR_CONTINUATION.matcher(edited).matches()) {
                    continue;
                }
                out.append(edited).append(ending);
            }
            if (!found[0]) {
                return text;
            }
            return options.remove ? text.withText(out.toString()) : SearchResult.found(text);
        }
    }
}
