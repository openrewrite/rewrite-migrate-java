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
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.FindSourceFiles;
import org.openrewrite.Option;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.yaml.JsonPathMatcher;
import org.openrewrite.yaml.YamlIsoVisitor;
import org.openrewrite.yaml.tree.Yaml;

import static org.openrewrite.Tree.randomId;

@Value
@EqualsAndHashCode(callSuper = false)
public class UpgradeJavaKustomizeImages extends Recipe {

    private static final JsonPathMatcher IMAGES = new JsonPathMatcher("$.images[*]");

    @Option(displayName = "Java version",
            description = "The Java version to upgrade to.",
            example = "25")
    Integer version;

    String displayName = "Upgrade Java container images in Kustomize image transformers";
    String description = "Upgrade the `newTag` of the `images` transformers in `kustomization.yaml`, " +
            "`kustomization.yml` and `Kustomization` files that resolve to a Java image, as by " +
            "`UpgradeDockerImageVersion`. Where a deprecated `openjdk` image moves to " +
            "`eclipse-temurin`, `newName` is set to it, keeping the `name` that matches the image in the resources. " +
            "A `digest` is dropped when its image is upgraded, as it would otherwise keep pinning the old image. " +
            "Images that are not Java images, and transformers without a `newTag`, are left untouched.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new FindSourceFiles("**/kustomization.yaml;**/kustomization.yml;**/Kustomization"), new YamlIsoVisitor<ExecutionContext>() {
            // A dropped last entry holds the comment trailing the line before it, which goes to whatever follows
            private @Nullable String droppedLastPrefix;

            @Override
            public Yaml.Documents visitDocuments(Yaml.Documents documents, ExecutionContext ctx) {
                Yaml.Documents d = super.visitDocuments(documents, ctx);
                droppedLastPrefix = null;
                return d;
            }

            @Override
            public @Nullable Yaml preVisit(Yaml tree, ExecutionContext ctx) {
                if (droppedLastPrefix == null) {
                    return tree;
                }
                String dropped = droppedLastPrefix;
                droppedLastPrefix = null;
                return tree.withPrefix(prefixAfterDropped(dropped, tree.getPrefix()));
            }

            @Override
            public Yaml.Sequence.Entry visitSequenceEntry(Yaml.Sequence.Entry entry, ExecutionContext ctx) {
                Yaml.Sequence.Entry e = super.visitSequenceEntry(entry, ctx);
                if (!IMAGES.matches(getCursor()) || !(e.getBlock() instanceof Yaml.Mapping)) {
                    return e;
                }
                Yaml.Mapping image = (Yaml.Mapping) e.getBlock();
                Yaml.Mapping upgraded = upgraded(image);
                if (upgraded == image) {
                    return e;
                }
                Yaml.Mapping.Entry last = image.getEntries().get(image.getEntries().size() - 1);
                if ("digest".equals(last.getKey().getValue())) {
                    droppedLastPrefix = last.getPrefix();
                }
                return e.withBlock(upgraded);
            }
        });
    }

    private Yaml.Mapping upgraded(Yaml.Mapping image) {
        Yaml.Mapping.Entry name = entry(image, "name");
        Yaml.Mapping.Entry newName = entry(image, "newName");
        Yaml.Mapping.Entry newTag = entry(image, "newTag");
        if (name == null || newTag == null || image.getOpeningBracePrefix() != null ||
            !isPlainScalar(name) || !isPlainScalar(newTag) || (newName != null && !isPlainScalar(newName))) {
            return image;
        }
        String imageName = ((Yaml.Scalar) (newName == null ? name : newName).getValue()).getValue();
        String tag = ((Yaml.Scalar) newTag.getValue()).getValue();
        String upgraded = JavaImageReference.upgrade(imageName + ':' + tag, version);
        String[] nameAndTag = upgraded == null ? null : JavaImageReference.splitReference(upgraded);
        if (nameAndTag == null) {
            return image;
        }

        boolean addNewName = newName == null && !nameAndTag[0].equals(imageName);
        // The first entry of a sequence item follows the `- ` on its line, so a later one gives the indentation
        String secondPrefix = image.getEntries().get(1).getPrefix();
        String indentation = secondPrefix.substring(lineBreak(secondPrefix, secondPrefix.lastIndexOf('\n')));
        List<Yaml.Mapping.Entry> entries = new ArrayList<>(image.getEntries().size() + 1);
        String droppedPrefix = null;
        int added = -1;
        for (Yaml.Mapping.Entry original : image.getEntries()) {
            if ("digest".equals(original.getKey().getValue())) {
                droppedPrefix = original.getPrefix();
                continue;
            }
            Yaml.Mapping.Entry e = original;
            if (original == newTag) {
                e = e.withValue(((Yaml.Scalar) e.getValue()).withValue(nameAndTag[1]));
            } else if (original == newName) {
                e = e.withValue(((Yaml.Scalar) e.getValue()).withValue(nameAndTag[0]));
            }
            if (droppedPrefix != null) {
                e = e.withPrefix(prefixAfterDropped(droppedPrefix, e.getPrefix()));
                droppedPrefix = null;
            }
            entries.add(e);
            if (original == name && addNewName) {
                entries.add(newNameEntry(name, indentation, nameAndTag[0]));
                added = entries.size() - 1;
            }
        }
        if (added > 0 && added + 1 < entries.size()) {
            // A comment trailing the `name` line is held in the prefix of the entry that follows it
            Yaml.Mapping.Entry following = entries.get(added + 1);
            String prefix = following.getPrefix();
            int lineBreak = firstLineBreak(prefix);
            if (lineBreak > 0) {
                entries.set(added, entries.get(added).withPrefix(prefix.substring(0, lineBreak) + indentation));
                entries.set(added + 1, following.withPrefix(prefix.substring(lineBreak)));
            }
        }
        return image.withEntries(entries);
    }

    /// The comment trailing the line before a dropped entry stays on that line, while the comment trailing the
    /// dropped entry itself goes with it. A dropped first entry hands its place after the `- ` to the next.
    private static String prefixAfterDropped(String droppedPrefix, String nextPrefix) {
        int droppedLineBreak = firstLineBreak(droppedPrefix);
        if (droppedLineBreak == -1) {
            return droppedPrefix;
        }
        int nextLineBreak = firstLineBreak(nextPrefix);
        return droppedPrefix.substring(0, droppedLineBreak) +
               (nextLineBreak == -1 ? nextPrefix : nextPrefix.substring(nextLineBreak));
    }

    private static int firstLineBreak(String prefix) {
        return lineBreak(prefix, prefix.indexOf('\n'));
    }

    private static int lineBreak(String prefix, int newline) {
        return newline > 0 && prefix.charAt(newline - 1) == '\r' ? newline - 1 : newline;
    }

    private static Yaml.Mapping.Entry newNameEntry(Yaml.Mapping.Entry name, String prefix, String newName) {
        Yaml.Scalar nameValue = (Yaml.Scalar) name.getValue();
        return name.withId(randomId())
                .withPrefix(prefix)
                .withKey(((Yaml.Scalar) name.getKey()).withId(randomId()).withValue("newName"))
                .withValue(nameValue.withId(randomId()).withAnchor(null).withValue(newName));
    }

    private static Yaml.Mapping.@Nullable Entry entry(Yaml.Mapping mapping, String key) {
        for (Yaml.Mapping.Entry entry : mapping.getEntries()) {
            if (key.equals(entry.getKey().getValue())) {
                return entry;
            }
        }
        return null;
    }

    /// An alias can not be read here, and an anchored value may be shared with an image that is not a Java image.
    private static boolean isPlainScalar(Yaml.Mapping.Entry entry) {
        return entry.getKey() instanceof Yaml.Scalar && entry.getValue() instanceof Yaml.Scalar &&
               ((Yaml.Scalar) entry.getValue()).getAnchor() == null;
    }
}
