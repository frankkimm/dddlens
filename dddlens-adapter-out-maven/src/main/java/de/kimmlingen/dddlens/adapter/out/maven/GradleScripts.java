package de.kimmlingen.dddlens.adapter.out.maven;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Reads the text of Gradle build scripts in Groovy or Kotlin without running them: comments, string literals, blocks
 * and arguments. It understands the structure of the text only, not its meaning.
 */
final class GradleScripts {

    private GradleScripts() {
    }

    /**
     * A block {@code name { body }} at the top level of a text.
     *
     * @param name name before the brace, e.g. {@code dependencies}; arguments in parentheses are left out, a leading
     *             receiver is kept, e.g. {@code tasks.withType(JavaCompile).configureEach} becomes
     *             {@code configureEach}
     * @param body text between the braces
     */
    record Block(String name, String body) {
    }

    /**
     * Removes line and block comments; string literals stay as they are, line breaks too.
     *
     * @param text script text
     * @return the text without comments
     */
    static String withoutComments(final String text) {
        final StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            final char c = text.charAt(index);
            if (c == '/' && text.startsWith("//", index)) {
                final int end = text.indexOf('\n', index);
                index = end < 0 ? text.length() : end;
            } else if (c == '/' && text.startsWith("/*", index)) {
                final int end = text.indexOf("*/", index + 2);
                final int stop = end < 0 ? text.length() : end + 2;
                text.substring(index, stop).chars().filter(ch -> ch == '\n').forEach(ch -> out.append('\n'));
                index = stop;
            } else if (c == '"' || c == '\'') {
                final int end = endOfString(text, index);
                out.append(text, index, end);
                index = end;
            } else {
                out.append(c);
                index++;
            }
        }
        return out.toString();
    }

    /**
     * Finds the end of a string literal in single, double or triple quotes.
     *
     * @param text  script text
     * @param start index of the opening quote
     * @return index after the closing quote; the end of the line for a literal that is not closed
     */
    static int endOfString(final String text, final int start) {
        final char quote = text.charAt(start);
        final String triple = String.valueOf(quote).repeat(3);
        if (text.startsWith(triple, start)) {
            final int end = text.indexOf(triple, start + 3);
            return end < 0 ? text.length() : end + 3;
        }
        int index = start + 1;
        while (index < text.length()) {
            final char c = text.charAt(index);
            if (c == '\\') {
                index += 2;
            } else if (c == quote) {
                return index + 1;
            } else if (c == '\n') {
                return index;
            } else {
                index++;
            }
        }
        return text.length();
    }

    /**
     * Finds the blocks at the top level of a text, in order.
     *
     * @param text script text without comments
     * @return the blocks
     */
    static List<Block> blocks(final String text) {
        final List<Block> blocks = new ArrayList<>();
        int index = 0;
        while (index < text.length()) {
            final char c = text.charAt(index);
            if (c == '"' || c == '\'') {
                index = endOfString(text, index);
            } else if (c == '{') {
                final int end = closing(text, index, '{', '}');
                blocks.add(new Block(nameBefore(text, index), text.substring(index + 1, Math.min(end,
                    text.length()))));
                index = end + 1;
            } else {
                index++;
            }
        }
        return blocks;
    }

    /**
     * Joins the bodies of the top-level blocks of a name.
     *
     * @param text script text without comments
     * @param name name of the blocks
     * @return the bodies, separated by line breaks; empty if there is none
     */
    static String body(final String text, final String name) {
        final StringBuilder out = new StringBuilder();
        for (final Block block : blocks(text)) {
            if (block.name().equals(name)) {
                out.append(block.body()).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * Empties the bodies of all top-level blocks, so that only the statements at the top level remain.
     *
     * @param text script text without comments
     * @return the text with {@code {}} for each block
     */
    static String topLevel(final String text) {
        return without(text, null);
    }

    /**
     * Removes top-level blocks of some names with their bodies; the other blocks stay.
     *
     * @param text  script text without comments
     * @param names names of the blocks to remove; {@code null} empties every block instead
     * @return the text
     */
    static String without(final String text, final Set<String> names) {
        final StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            final char c = text.charAt(index);
            if (c == '"' || c == '\'') {
                final int end = endOfString(text, index);
                out.append(text, index, end);
                index = end;
            } else if (c == '{') {
                final int end = closing(text, index, '{', '}');
                if (names == null || names.contains(nameBefore(text, index))) {
                    out.append("{}");
                } else {
                    out.append(text, index, Math.min(end + 1, text.length()));
                }
                index = end + 1;
            } else {
                out.append(c);
                index++;
            }
        }
        return out.toString();
    }

    /**
     * Finds the closing bracket that matches an opening one; string literals are skipped.
     *
     * @param text  script text
     * @param open  index of the opening bracket
     * @param left  opening bracket
     * @param right closing bracket
     * @return index of the closing bracket; the length of the text if there is none
     */
    static int closing(final String text, final int open, final char left, final char right) {
        int depth = 0;
        int index = open;
        while (index < text.length()) {
            final char c = text.charAt(index);
            if (c == '"' || c == '\'') {
                index = endOfString(text, index);
                continue;
            }
            if (c == left) {
                depth++;
            } else if (c == right) {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
            index++;
        }
        return text.length();
    }

    /**
     * Reads the argument of a call after its name: the text in parentheses if they follow, otherwise the rest of the
     * line and the following lines as long as a line ends with a comma.
     *
     * @param text  script text
     * @param start index after the name
     * @return the argument; empty if there is none
     */
    static String argument(final String text, final int start) {
        int index = start;
        while (index < text.length() && (text.charAt(index) == ' ' || text.charAt(index) == '\t')) {
            index++;
        }
        if (index < text.length() && text.charAt(index) == '(') {
            final int end = closing(text, index, '(', ')');
            final String inner = text.substring(index + 1, Math.min(end, text.length()));
            // a call in parentheses that goes on, e.g. "platform(x)" without parentheses around it in Groovy
            final String rest = end < text.length() ? restOfLine(text, end + 1).strip() : "";
            return rest.isEmpty() || rest.startsWith("{") ? inner : text.substring(index, end + 1) + rest;
        }
        final StringBuilder out = new StringBuilder();
        String line = restOfLine(text, index);
        int next = index + line.length() + 1;
        out.append(line);
        while (line.strip().endsWith(",") && next < text.length()) {
            line = restOfLine(text, next);
            next += line.length() + 1;
            out.append('\n').append(line);
        }
        return out.toString().strip();
    }

    /**
     * Splits a text at commas outside of brackets and string literals.
     *
     * @param text the text
     * @return the trimmed parts, without empty ones
     */
    static List<String> splitTopLevel(final String text) {
        final List<String> parts = new ArrayList<>();
        int depth = 0;
        int from = 0;
        int index = 0;
        while (index < text.length()) {
            final char c = text.charAt(index);
            if (c == '"' || c == '\'') {
                index = endOfString(text, index);
                continue;
            }
            if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}') {
                depth--;
            } else if (c == ',' && depth == 0) {
                parts.add(text.substring(from, index));
                from = index + 1;
            }
            index++;
        }
        parts.add(text.substring(from));
        return parts.stream().map(String::strip).filter(part -> !part.isEmpty()).toList();
    }

    /**
     * Collects the contents of all string literals of a text.
     *
     * @param text the text
     * @return the contents without quotes, in order
     */
    static List<String> literals(final String text) {
        final List<String> literals = new ArrayList<>();
        int index = 0;
        while (index < text.length()) {
            final char c = text.charAt(index);
            if (c == '"' || c == '\'') {
                final int end = endOfString(text, index);
                literals.add(unquote(text.substring(index, end)));
                index = end;
            } else {
                index++;
            }
        }
        return literals;
    }

    /**
     * Removes the quotes of a string literal.
     *
     * @param literal literal with single, double or triple quotes
     * @return the content; the text itself if it is no literal
     */
    static String unquote(final String literal) {
        final String text = literal.strip();
        for (final String quote : List.of("\"\"\"", "'''", "\"", "'")) {
            if (text.length() >= 2 * quote.length() && text.startsWith(quote) && text.endsWith(quote)) {
                return text.substring(quote.length(), text.length() - quote.length());
            }
        }
        return text;
    }

    private static String restOfLine(final String text, final int start) {
        final int end = text.indexOf('\n', start);
        return text.substring(Math.min(start, text.length()), end < 0 ? text.length() : end);
    }

    /** The name before an opening brace: the identifier, skipping arguments in parentheses. */
    private static String nameBefore(final String text, final int brace) {
        int index = brace - 1;
        while (index >= 0 && Character.isWhitespace(text.charAt(index))) {
            index--;
        }
        if (index >= 0 && text.charAt(index) == ')') {
            int depth = 0;
            while (index >= 0) {
                final char c = text.charAt(index);
                if (c == ')') {
                    depth++;
                } else if (c == '(') {
                    depth--;
                    if (depth == 0) {
                        break;
                    }
                }
                index--;
            }
            index--;
            while (index >= 0 && Character.isWhitespace(text.charAt(index))) {
                index--;
            }
        }
        final int end = index + 1;
        while (index >= 0 && (Character.isJavaIdentifierPart(text.charAt(index)))) {
            index--;
        }
        return text.substring(index + 1, end);
    }
}
