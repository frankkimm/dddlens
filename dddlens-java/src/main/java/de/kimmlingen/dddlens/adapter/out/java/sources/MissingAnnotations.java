package de.kimmlingen.dddlens.adapter.out.java.sources;

import java.util.Set;
import java.util.TreeSet;

/**
 * Annotations of types that are missing from the class path. The Eclipse compiler drops the body of a method whose
 * annotation it cannot resolve, although the annotation, often one of documentation or of a library outside the
 * project, says nothing about what the method calls. Blanking such annotations out of a copy of the source keeps the
 * bodies; lines and columns stay where they were.
 */
final class MissingAnnotations {

    private MissingAnnotations() {
    }

    /**
     * Tells which of the missing types a source uses as annotation.
     *
     * @param text    the source
     * @param missing simple or qualified names of the missing types
     * @return the simple names used as annotation, sorted; empty if none
     */
    static Set<String> used(final String text, final Set<String> missing) {
        final Set<String> names = simpleNames(missing);
        final Set<String> used = new TreeSet<>();
        scan(text, names, (start, end, name) -> used.add(name));
        return used;
    }

    /**
     * Replaces the annotations of the given types, with their arguments, by blanks; line breaks stay.
     *
     * @param text  the source
     * @param names simple or qualified names of the annotation types
     * @return the source without these annotations
     */
    static String strip(final String text, final Set<String> names) {
        final char[] result = text.toCharArray();
        scan(text, simpleNames(names), (start, end, name) -> {
            for (int i = start; i < end; i++) {
                if (result[i] != '\n' && result[i] != '\r') {
                    result[i] = ' ';
                }
            }
        });
        return new String(result);
    }

    private static Set<String> simpleNames(final Set<String> names) {
        final Set<String> result = new TreeSet<>();
        names.forEach(name -> result.add(name.substring(name.lastIndexOf('.') + 1)));
        return result;
    }

    /** Receives the range of an annotation found. */
    private interface Found {
        void at(int start, int end, String name);
    }

    /**
     * Walks through the code outside comments, strings and character literals and reports the annotations. An
     * annotation inside the arguments of another one is its value, as in {@code x = @Y}, and stays: removing it would
     * leave the other one without its value. A reported annotation is passed over with its arguments.
     */
    private static void scan(final String text, final Set<String> names, final Found found) {
        int insideUntil = -1;
        int i = 0;
        while (i < text.length()) {
            final int skipped = skip(text, i);
            if (skipped != i) {
                i = skipped;
                continue;
            }
            final char c = text.charAt(i);
            if (c == '@' && (i == 0 || !Character.isJavaIdentifierPart(text.charAt(i - 1)))) {
                int end = i + 1;
                while (end < text.length()
                    && (Character.isJavaIdentifierPart(text.charAt(end)) || text.charAt(end) == '.')) {
                    end++;
                }
                final String qualified = text.substring(i + 1, end);
                final String name = qualified.substring(qualified.lastIndexOf('.') + 1);
                final int afterArguments = arguments(text, end);
                if (i < insideUntil) {
                    i = end;
                } else if (names.contains(name)) {
                    found.at(i, afterArguments, name);
                    i = afterArguments;
                } else {
                    insideUntil = afterArguments;
                    i = end;
                }
                continue;
            }
            i++;
        }
    }

    /** The end of the arguments in parentheses after the name, or the end of the name without arguments. */
    private static int arguments(final String text, final int afterName) {
        int i = afterName;
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        if (i >= text.length() || text.charAt(i) != '(') {
            return afterName;
        }
        int depth = 0;
        while (i < text.length()) {
            final int skipped = skip(text, i);
            if (skipped != i) {
                i = skipped;
                continue;
            }
            final char c = text.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
                if (depth == 0) {
                    return i + 1;
                }
            }
            i++;
        }
        return text.length();
    }

    /**
     * Skips a comment, a string, a text block or a character literal starting at the position.
     *
     * @param text the source
     * @param at   the position
     * @return the position after it; {@code at} if none starts there
     */
    static int skip(final String text, final int at) {
        if (text.startsWith("//", at)) {
            final int end = text.indexOf('\n', at);
            return end < 0 ? text.length() : end;
        }
        if (text.startsWith("/*", at)) {
            final int end = text.indexOf("*/", at + 2);
            return end < 0 ? text.length() : end + 2;
        }
        if (text.startsWith("\"\"\"", at)) {
            int i = at + 3;
            while (i < text.length() && !text.startsWith("\"\"\"", i)) {
                i += text.charAt(i) == '\\' ? 2 : 1;
            }
            return Math.min(text.length(), i + 3);
        }
        final char c = text.charAt(at);
        if (c == '"' || c == '\'') {
            int i = at + 1;
            while (i < text.length() && text.charAt(i) != c && text.charAt(i) != '\n') {
                i += text.charAt(i) == '\\' ? 2 : 1;
            }
            return Math.min(text.length(), i + 1);
        }
        return at;
    }
}
