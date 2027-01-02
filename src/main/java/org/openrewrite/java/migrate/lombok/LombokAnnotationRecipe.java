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
package org.openrewrite.java.migrate.lombok;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.text.PlainTextParser;

import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNull;
import static org.openrewrite.java.migrate.lombok.LombokConfig.*;

/**
 * Replaces code with an annotation that has Lombok generate the same code. A {@code lombok.config} can have Lombok
 * generate something else, so source files that such a configuration applies to are left alone. So are those that
 * declare or inherit a type with the simple name of the annotation, which would then mean that type.
 */
public abstract class LombokAnnotationRecipe extends ScanningRecipe<LombokAnnotationRecipe.Accumulator> {

    /**
     * The visitor that replaces the code, for the source files where Lombok generates the same.
     */
    protected abstract TreeVisitor<?, ExecutionContext> getAnnotatingVisitor();

    /**
     * Whether Lombok generates with these settings what the annotation is to replace.
     */
    protected abstract boolean isSupported(Settings settings);

    /**
     * The simple names of the Lombok types that the visitor can write.
     */
    protected abstract Set<String> getWrittenTypeNames();

    public static class Accumulator {
        /**
         * Every file that Lombok could read, or that one could {@code import}. The lines are {@code null} where the
         * file is not parsed as text, as there is no telling then what it declares.
         */
        private final Map<Path, @Nullable List<LombokConfig.Line>> configs = new HashMap<>();

        /**
         * The member types of the sources and their classpaths that have the simple name of a written type.
         */
        private final Set<String> memberTypes = new HashSet<>();
        private final Set<UUID> sourceSets = new HashSet<>();
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                SourceFile sourceFile = (SourceFile) requireNonNull(tree);
                if (isConfig(sourceFile)) {
                    acc.configs.put(sourceFile.getSourcePath(), parse(PlainTextParser.convert(sourceFile).getText()));
                } else if (sourceFile.getSourcePath().endsWith(LOMBOK_CONFIG)) {
                    acc.configs.put(sourceFile.getSourcePath(), null);
                } else if (sourceFile instanceof JavaSourceFile) {
                    sourceFile.getMarkers().findFirst(JavaSourceSet.class)
                            .filter(sourceSet -> acc.sourceSets.add(sourceSet.getId()))
                            .ifPresent(sourceSet -> sourceSet.getClasspath().forEach(this::addMemberType));
                    addMemberTypes(((JavaSourceFile) sourceFile).getClasses());
                }
                return sourceFile;
            }

            private void addMemberTypes(List<? extends Statement> statements) {
                for (Statement statement : statements) {
                    if (statement instanceof J.ClassDeclaration) {
                        J.ClassDeclaration classDecl = (J.ClassDeclaration) statement;
                        if (classDecl.getType() != null && !classDecl.hasModifier(J.Modifier.Type.Private)) {
                            addMemberType(classDecl.getType());
                        }
                        addMemberTypes(classDecl.getBody().getStatements());
                    }
                }
            }

            private void addMemberType(JavaType.FullyQualified type) {
                String name = type.getFullyQualifiedName();
                int owner = name.lastIndexOf('$');
                if (owner > 0 && getWrittenTypeNames().contains(name.substring(owner + 1))) {
                    acc.memberTypes.add(name);
                }
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return Preconditions.check(new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof JavaSourceFile) {
                    Settings settings = Settings.of((JavaSourceFile) tree, acc.configs);
                    if (settings != null && isSupported(settings) && !hidesWrittenTypeName(tree, acc.memberTypes)) {
                        return SearchResult.found(tree);
                    }
                }
                return tree;
            }
        }, getAnnotatingVisitor());
    }

    private boolean hidesWrittenTypeName(Tree sourceFile, Set<String> memberTypes) {
        return new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, AtomicBoolean found) {
                if (getWrittenTypeNames().contains(classDecl.getSimpleName())) {
                    found.set(true);
                } else if (classDecl.getType() != null) {
                    checkSupertypes(classDecl.getType(), found);
                }
                return super.visitClassDeclaration(classDecl, found);
            }

            @Override
            public J.TypeParameter visitTypeParameter(J.TypeParameter typeParameter, AtomicBoolean found) {
                if (typeParameter.getName() instanceof J.Identifier &&
                        getWrittenTypeNames().contains(((J.Identifier) typeParameter.getName()).getSimpleName())) {
                    found.set(true);
                }
                return super.visitTypeParameter(typeParameter, found);
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, AtomicBoolean found) {
                if (newClass.getBody() != null) {
                    checkMemberTypes(TypeUtils.asFullyQualified(newClass.getType()), found);
                }
                return super.visitNewClass(newClass, found);
            }

            private void checkSupertypes(JavaType.FullyQualified type, AtomicBoolean found) {
                checkMemberTypes(type.getSupertype(), found);
                type.getInterfaces().forEach(i -> checkMemberTypes(i, found));
            }

            private void checkMemberTypes(JavaType.@Nullable FullyQualified type, AtomicBoolean found) {
                if (type != null && !found.get()) {
                    String owner = type.getFullyQualifiedName();
                    if (getWrittenTypeNames().stream().anyMatch(name -> memberTypes.contains(owner + '$' + name))) {
                        found.set(true);
                    } else {
                        checkSupertypes(type, found);
                    }
                }
            }
        }.reduce(sourceFile, new AtomicBoolean()).get();
    }

    /**
     * What the {@code lombok.config} files that apply to a source file declare.
     */
    public static final class Settings {
        private final JavaSourceFile sourceFile;

        /**
         * The line that has the last word on a key comes first.
         */
        private final List<LombokConfig.Line> lines;

        private Settings(JavaSourceFile sourceFile, List<LombokConfig.Line> lines) {
            this.sourceFile = sourceFile;
            this.lines = lines;
        }

        /**
         * Lombok starts in the directory of the source file and goes up until a file says to stop. The nearest file
         * has the last word, and a file has it over those it imports. {@code null} when one of them can't be read.
         */
        private static @Nullable Settings of(JavaSourceFile sourceFile, Map<Path, @Nullable List<LombokConfig.Line>> configs) {
            if (configs.isEmpty()) {
                return new Settings(sourceFile, emptyList());
            }
            List<LombokConfig.Line> lines = new ArrayList<>();
            Path directory = sourceFile.getSourcePath().getParent();
            while (true) {
                Path config = directory == null ? Paths.get(LOMBOK_CONFIG) : directory.resolve(LOMBOK_CONFIG);
                int start = lines.size();
                if (configs.containsKey(config) && !read(config, configs, lines, new HashSet<>())) {
                    return null;
                }
                if (directory == null || new Settings(sourceFile, lines.subList(start, lines.size())).isTrue(STOP_BUBBLING)) {
                    return new Settings(sourceFile, lines);
                }
                directory = directory.getParent();
            }
        }

        /**
         * Adds the lines of a file and then those of its imports, the last one first. Returns {@code false} when one
         * of these files is not among the sources.
         */
        private static boolean read(Path config, Map<Path, @Nullable List<LombokConfig.Line>> configs,
                                    List<LombokConfig.Line> lines, Set<Path> read) {
            if (!read.add(config)) {
                return true;
            }
            List<LombokConfig.Line> declared = configs.get(config);
            if (declared == null) {
                return false;
            }
            Deque<LombokConfig.Line> imports = new ArrayDeque<>();
            boolean readsImports = true;
            List<LombokConfig.Line> settings = new ArrayList<>();
            for (LombokConfig.Line line : declared) {
                if (line.normalizedKey != null) {
                    settings.add(0, line);
                    readsImports = false; // Lombok skips an import below a setting
                } else if (line.kind == Kind.IMPORT && readsImports) {
                    imports.push(line);
                }
            }
            lines.addAll(settings);
            for (LombokConfig.Line line : imports) {
                Path imported = resolveImport(config, line);
                if (imported == null || !read(imported, configs, lines, read)) {
                    return false;
                }
            }
            return true;
        }

        /**
         * The value as it is written, or {@code null} where the key has none.
         */
        public @Nullable String get(String key) {
            String normalizedKey = normalizeKey(key);
            for (LombokConfig.Line line : lines) {
                if (!normalizedKey.equals(line.normalizedKey)) {
                    continue;
                }
                if (line.kind == Kind.CLEAR) {
                    return null;
                }
                if (line.kind == Kind.ASSIGN || line.kind == Kind.ADD && !requireNonNull(line.value).isEmpty()) {
                    return line.value;
                }
            }
            return null;
        }

        /**
         * Lombok takes any other value than {@code true} for {@code false}.
         */
        public boolean isTrue(String key) {
            return "true".equalsIgnoreCase(get(key));
        }

        /**
         * Whether a key that takes one of a few values has this one. Lombok skips a line with any other value, so the
         * next one applies.
         */
        private boolean isOneOf(String key, String value, String... otherValues) {
            String normalizedKey = normalizeKey(key);
            for (LombokConfig.Line line : lines) {
                if (normalizedKey.equals(line.normalizedKey)) {
                    if (value.equalsIgnoreCase(line.value)) {
                        return true;
                    }
                    if (line.kind == Kind.CLEAR || Arrays.asList(otherValues).contains(normalizeValue(line.value))) {
                        return false;
                    }
                }
            }
            return false;
        }

        /**
         * Lombok reads {@code basic} and {@code BASIC}, but not {@code Basic}.
         */
        private static @Nullable String normalizeValue(@Nullable String value) {
            return value != null && value.equals(value.toUpperCase(Locale.ROOT)) ? value.toLowerCase(Locale.ROOT) : value;
        }

        /**
         * Whether Lombok refuses to compile one of these features.
         */
        public boolean isForbidden(String... features) {
            return Arrays.stream(features).anyMatch(feature ->
                    isOneOf("lombok." + feature + ".flagUsage", "error", "warning", "allow"));
        }

        /**
         * Whether the source file uses an annotation that Lombok copies from a field to its getter. Where the getter has
         * it too, the annotation would be there twice.
         */
        boolean copiesUsedAnnotation() {
            String key = normalizeKey("lombok.copyableAnnotations");
            Set<String> copied = new HashSet<>();
            for (int i = lines.size() - 1; i >= 0; i--) {
                LombokConfig.Line line = lines.get(i);
                if (key.equals(line.normalizedKey)) {
                    if (line.kind == Kind.CLEAR) {
                        copied.clear();
                    } else if (line.kind == Kind.REMOVE) {
                        copied.remove(line.value);
                    } else {
                        copied.add(requireNonNull(line.value));
                    }
                }
            }
            return !copied.isEmpty() && sourceFile.getTypesInUse().getTypesInUse().stream()
                    .filter(JavaType.FullyQualified.class::isInstance)
                    .map(JavaType.FullyQualified.class::cast)
                    .anyMatch(type -> copied.contains(type.getClassName()) ||
                            copied.contains(type.getFullyQualifiedName().replace('$', '.')));
        }

        /**
         * Whether accessors have the names and modifiers that Lombok gives them by default.
         */
        boolean hasDefaultAccessors() {
            return !isTrue("lombok.accessors.fluent") &&
                    !isTrue("lombok.accessors.makeFinal") &&
                    !isTrue("lombok.getter.noIsPrefix") &&
                    !isOneOf("lombok.accessors.capitalization", "beanspec", "basic") &&
                    get("lombok.accessors.prefix") == null;
        }
    }
}
