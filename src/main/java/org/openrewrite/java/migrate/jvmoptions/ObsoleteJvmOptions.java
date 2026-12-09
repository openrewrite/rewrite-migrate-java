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

import lombok.Value;
import org.jspecify.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Catalog of JVM options that stopped working, together with a tokenizer that finds them in the text of an
 * option string and removes the ones that are no-ops at a target Java version.
 */
public final class ObsoleteJvmOptions {

    private static final int[] TESTED = {8, 11, 17, 21, 25};
    private static final String SEPARATORS = "\\s\"',;)\\]<>^\\\\";
    private static final Pattern DYNAMIC = Pattern.compile("[${}%@`]");
    private static final Pattern GUARD = Pattern.compile("IgnoreUnrecognizedVMOptions|-Xgcpolicy|-Xshareclasses|-Xjit\\b|openj9|semeru", Pattern.CASE_INSENSITIVE);

    private static final Map<String, Option> XX = new HashMap<>();
    private static final Map<String, Option> LAUNCHER = new HashMap<>();
    private static final Pattern TOKEN;

    @Value
    public static class Option {
        String kind;
        String name;
        int obsoleteIn;
        int expiredIn;
        String[] statuses;
        int removeAt;
        String replacement;

        /**
         * @return {@code fatal} when the JVM refuses to start, {@code warning} when it ignores the option with a
         * warning, otherwise an empty string.
         */
        public String statusAt(int target) {
            String result = "";
            if (expiredIn > 0 && target >= expiredIn) {
                result = "fatal";
            } else if (obsoleteIn > 0 && target >= obsoleteIn) {
                result = "warning";
            }
            int index = 0;
            for (int i = 0; i < TESTED.length; i++) {
                if (TESTED[i] <= target) {
                    index = i;
                }
            }
            String measured = statuses[index];
            if ("fatal".equals(measured)) {
                return "fatal";
            }
            if ("warning-ignored".equals(measured) && result.isEmpty()) {
                return "warning";
            }
            return result;
        }

        public boolean isRemovableAt(int target) {
            return removeAt > 0 && target >= removeAt;
        }
    }

    @Value
    public static class Occurrence {
        Option option;
        int start;
        int end;
        String text;
        boolean literal;
    }

    static {
        try (InputStream in = ObsoleteJvmOptions.class.getResourceAsStream("obsolete-jvm-options.csv")) {
            if (in == null) {
                throw new IllegalStateException("obsolete-jvm-options.csv is missing");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            reader.readLine();
            String line;
            while ((line = reader.readLine()) != null) {
                String[] c = line.split(",", -1);
                String replacement = c.length > 11 ? String.join(",", Arrays.copyOfRange(c, 11, c.length)).replaceAll("^\"|\"$", "") : "";
                Option o = new Option(c[0], c[1], num(c[3]), num(c[4]), Arrays.copyOfRange(c, 5, 10), num(c[10]), replacement);
                ("XX".equals(o.getKind()) ? XX : LAUNCHER).put(o.getName(), o);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String launchers = LAUNCHER.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed())
                .map(Pattern::quote).collect(Collectors.joining("|"));
        TOKEN = Pattern.compile("(?<![^\\s\"'=,\\[(])(?:-XX:([+-]?)(\\w+)|(" + launchers + "))(?:[=:]([^" + SEPARATORS + "]*))?");
    }

    private ObsoleteJvmOptions() {
    }

    private static int num(String s) {
        return s.isEmpty() ? 0 : Integer.parseInt(s);
    }

    /**
     * @return whether the text states that its options are meant for several JVMs, so that unknown ones are tolerated
     * on purpose, or for an OpenJ9 runtime.
     */
    public static boolean isGuarded(String text) {
        return GUARD.matcher(text).find();
    }

    public static List<Occurrence> scan(String text, boolean startsAtBoundary) {
        List<Occurrence> found = new ArrayList<>();
        Matcher m = TOKEN.matcher(text);
        while (m.find()) {
            if (m.start() == 0 && !startsAtBoundary) {
                continue;
            }
            Option option = m.group(3) != null ? LAUNCHER.get(m.group(3)) : XX.get(m.group(2));
            if (option == null) {
                continue;
            }
            if (m.end() < text.length() && !isSeparator(text.charAt(m.end()))) {
                continue;
            }
            String token = m.group();
            found.add(new Occurrence(option, m.start(), m.end(), token, !DYNAMIC.matcher(token).find()));
        }
        return found;
    }

    public static List<Occurrence> scan(String text) {
        return scan(text, true);
    }

    /**
     * Removes the literal occurrences that are no-ops at the target, with one adjacent space each.
     */
    public static String remove(String text, int target, boolean startsAtBoundary) {
        if (isGuarded(text)) {
            return text;
        }
        List<Occurrence> found = scan(text, startsAtBoundary);
        StringBuilder sb = new StringBuilder(text);
        for (int i = found.size() - 1; i >= 0; i--) {
            Occurrence o = found.get(i);
            if (!o.isLiteral() || !o.getOption().isRemovableAt(target)) {
                continue;
            }
            int start = o.getStart();
            int end = o.getEnd();
            if (end < sb.length() && isBlank(sb.charAt(end))) {
                end++;
            } else if (start > 0 && isBlank(sb.charAt(start - 1))) {
                start--;
            }
            sb.delete(start, end);
        }
        return sb.toString();
    }

    private static boolean isSeparator(char c) {
        return Character.isWhitespace(c) || "\"',;)]<>^\\".indexOf(c) >= 0;
    }

    public static boolean isBlank(char c) {
        return c == ' ' || c == '\t';
    }

    public static @Nullable Option lookup(String name) {
        Option o = XX.get(name);
        return o != null ? o : LAUNCHER.get(name);
    }
}
