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

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

import static java.util.stream.Collectors.joining;

/**
 * Catalog of JVM options that stopped working, together with a tokenizer that finds them in the text of an
 * option string and removes the ones that are no-ops at a target Java version.
 */
public final class ObsoleteJvmOptions {

    private static final int[] TESTED = {8, 11, 17, 21, 25};
    private static final String SEPARATORS = "\\s\"',;)\\]<>^\\\\";
    private static final Pattern DYNAMIC = Pattern.compile("[${}%@`]");
    private static final Pattern GUARD = Pattern.compile("IgnoreUnrecognizedVMOptions|-Xgcpolicy|-Xshareclasses|-Xjit\\b|openj9|semeru", Pattern.CASE_INSENSITIVE);

    private final Map<String, Option> xx;
    private final Map<String, Option> launcher;
    private final Pattern token;

    @Value
    public static class Option {
        String name;
        int obsoleteIn;
        int expiredIn;
        String[] statuses;
        int removeAt;
        String replacement;

        /**
         * @return {@code fatal} when the JVM refuses to start, {@code warning} when it ignores the option with a
         * warning, otherwise an empty string, also when the option is newer than {@code target}.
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
            if (isIntroducedAfter(index)) {
                return "";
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

        /**
         * A JVM also refuses to start with an option that only a later version knows, such as `--illegal-access` on
         * Java 8. That option is not obsolete.
         */
        private boolean isIntroducedAfter(int index) {
            for (int i = 0; i < statuses.length; i++) {
                if (!"fatal".equals(statuses[i])) {
                    return i > index;
                }
            }
            return false;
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

    private ObsoleteJvmOptions(Map<String, Option> xx, Map<String, Option> launcher) {
        this.xx = xx;
        this.launcher = launcher;
        String launchers = launcher.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed())
                .map(Pattern::quote).collect(joining("|"));
        this.token = Pattern.compile("(?<![^\\s\"'=,\\[(])(?:-XX:([+-]?)(\\w+)|(" + launchers + "))(?:[=:]([^" + SEPARATORS + "]*))?(?=[" + SEPARATORS + "]|$)");
    }

    public static ObsoleteJvmOptions load() {
        try (InputStream in = ObsoleteJvmOptions.class.getResourceAsStream("obsolete-jvm-options.csv")) {
            if (in == null) {
                throw new IllegalStateException("obsolete-jvm-options.csv is missing");
            }
            Map<String, Option> xx = new HashMap<>();
            Map<String, Option> launcher = new HashMap<>();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            reader.readLine();
            String line;
            while ((line = reader.readLine()) != null) {
                String[] c = line.split(",", -1);
                String replacement = c.length > 10 ? String.join(",", Arrays.copyOfRange(c, 10, c.length)).replaceAll("^\"|\"$", "") : "";
                Option o = new Option(c[1], num(c[2]), num(c[3]), Arrays.copyOfRange(c, 4, 9), num(c[9]), replacement);
                ("XX".equals(c[0]) ? xx : launcher).put(o.getName(), o);
            }
            return new ObsoleteJvmOptions(xx, launcher);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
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

    public List<Occurrence> scan(String text) {
        List<Occurrence> found = new ArrayList<>();
        Matcher m = token.matcher(text);
        while (m.find()) {
            Option option = m.group(3) != null ? launcher.get(m.group(3)) : xx.get(m.group(2));
            if (option == null) {
                continue;
            }
            String token = m.group();
            found.add(new Occurrence(option, m.start(), m.end(), token, !DYNAMIC.matcher(token).find()));
        }
        return found;
    }

    /**
     * Removes the literal occurrences that are no-ops at the target, together with quotes that only wrap the
     * occurrence and one adjacent space or comma, so that no empty argument or list element is left behind.
     */
    public String remove(String text, List<Occurrence> found, int target) {
        StringBuilder sb = new StringBuilder(text);
        for (int i = found.size() - 1; i >= 0; i--) {
            Occurrence o = found.get(i);
            if (!o.isLiteral() || !o.getOption().isRemovableAt(target)) {
                continue;
            }
            int start = o.getStart();
            int end = o.getEnd();
            if (start > 0 && end < sb.length() && isQuote(sb.charAt(start - 1)) && sb.charAt(end) == sb.charAt(start - 1) &&
                (start > 1 || end + 1 < sb.length())) {
                start--;
                end++;
            }
            if (end < sb.length() && isBlank(sb.charAt(end))) {
                end++;
            } else if (start > 0 && isBlank(sb.charAt(start - 1))) {
                start--;
            } else if (end < sb.length() && sb.charAt(end) == ',') {
                end++;
            } else if (start > 0 && sb.charAt(start - 1) == ',') {
                start--;
            }
            sb.delete(start, end);
        }
        return sb.toString();
    }

    private static boolean isQuote(char c) {
        return c == '"' || c == '\'';
    }

    private static boolean isBlank(char c) {
        return c == ' ' || c == '\t';
    }
}
