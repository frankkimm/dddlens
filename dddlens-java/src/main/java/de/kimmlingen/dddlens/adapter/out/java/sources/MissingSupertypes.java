package de.kimmlingen.dddlens.adapter.out.java.sources;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Missing types a class of the sources extends or implements directly. The Eclipse compiler leaves a supertype it
 * cannot resolve out of the class file, so only the source tells it: the clauses {@code extends} and
 * {@code implements} of the declarations of classes, interfaces, enums and records, nested ones included. Comments,
 * strings, type arguments and annotations in the head of a declaration are passed over; types declared inside a
 * method are left out.
 */
final class MissingSupertypes {

    private static final Set<String> DECLARATIONS = Set.of("class", "interface", "enum", "record");

    private MissingSupertypes() {
    }

    /**
     * Finds the missing direct supertypes of the types a source declares.
     *
     * @param text        the source
     * @param packageName the package of the source; empty for the default package
     * @param missing     names of the missing types as the compiler reports them: simple names, qualified names or
     *                    the packages of qualified names
     * @return the missing supertypes as written in the source, by binary name of the declaring type; empty if none
     */
    static SortedMap<String, SortedSet<String>> in(final String text, final String packageName,
            final Set<String> missing) {
        final SortedMap<String, SortedSet<String>> result = new TreeMap<>();
        if (missing.isEmpty()) {
            return result;
        }
        final List<String> tokens = tokens(text);
        final String prefix = packageName == null || packageName.isEmpty() ? "" : packageName + ".";
        // the binary names of the enclosing member types, innermost first; empty for a block that is no type body,
        // e.g. a method
        final Deque<String> enclosing = new ArrayDeque<>();
        int i = 0;
        while (i < tokens.size()) {
            final String token = tokens.get(i);
            if ("{".equals(token)) {
                enclosing.push("");
                i++;
            } else if ("}".equals(token)) {
                if (!enclosing.isEmpty()) {
                    enclosing.pop();
                }
                i++;
            } else if (declaration(tokens, i)) {
                final String name = tokens.get(i + 1);
                final List<String> supertypes = new ArrayList<>();
                final int body = head(tokens, i + 2, supertypes);
                final boolean member = enclosing.stream().noneMatch(String::isEmpty);
                final String outer = enclosing.isEmpty() ? prefix : enclosing.peek() + "$";
                final String binary = member ? outer + name : "";
                if (member) {
                    supertypes.stream().filter(supertype -> missing(supertype, missing))
                        .forEach(supertype -> result.computeIfAbsent(binary, key -> new TreeSet<>()).add(supertype));
                }
                if (body < tokens.size() && "{".equals(tokens.get(body))) {
                    enclosing.push(binary);
                }
                i = body + 1;
            } else {
                i++;
            }
        }
        return result;
    }

    /** Whether a declaration of a type starts at the token: a keyword followed by the name of the type. */
    private static boolean declaration(final List<String> tokens, final int at) {
        final String token = tokens.get(at);
        if (!DECLARATIONS.contains(token) || at + 1 >= tokens.size() || !identifier(tokens.get(at + 1))) {
            return false;
        }
        if (at > 0 && ".".equals(tokens.get(at - 1))) {
            // Order.class
            return false;
        }
        // record is a keyword only in front of its components or type parameters
        return !"record".equals(token) || at + 2 < tokens.size() && ("(".equals(tokens.get(at + 2))
            || "<".equals(tokens.get(at + 2)));
    }

    /**
     * Reads the head of a declaration up to its body and collects the types after {@code extends} and
     * {@code implements}.
     *
     * @return the index of the opening brace of the body, of a semicolon that ends a head without body, or the
     *         number of tokens
     */
    private static int head(final List<String> tokens, final int from, final List<String> supertypes) {
        int angles = 0;
        int parentheses = 0;
        boolean collecting = false;
        int j = from;
        while (j < tokens.size()) {
            final String token = tokens.get(j);
            if (angles == 0 && parentheses == 0 && ("{".equals(token) || ";".equals(token))) {
                return j;
            }
            switch (token) {
                case "<" -> angles++;
                case ">" -> angles = Math.max(0, angles - 1);
                case "(" -> parentheses++;
                case ")" -> parentheses = Math.max(0, parentheses - 1);
                default -> {
                    if (angles == 0 && parentheses == 0) {
                        if ("extends".equals(token) || "implements".equals(token)) {
                            collecting = true;
                        } else if ("permits".equals(token)) {
                            collecting = false;
                        } else if ("@".equals(token)) {
                            j = annotation(tokens, j) - 1;
                        } else if (collecting && identifier(token)) {
                            final StringBuilder name = new StringBuilder(token);
                            while (j + 2 < tokens.size() && ".".equals(tokens.get(j + 1))
                                && identifier(tokens.get(j + 2))) {
                                name.append('.').append(tokens.get(j + 2));
                                j += 2;
                            }
                            supertypes.add(name.toString());
                        }
                    }
                }
            }
            j++;
        }
        return tokens.size();
    }

    /** Passes over an annotation with its arguments; returns the index after it. */
    private static int annotation(final List<String> tokens, final int at) {
        int j = at + 1;
        while (j < tokens.size() && (identifier(tokens.get(j)) || ".".equals(tokens.get(j)))) {
            j++;
        }
        if (j < tokens.size() && "(".equals(tokens.get(j))) {
            int depth = 0;
            do {
                if ("(".equals(tokens.get(j))) {
                    depth++;
                } else if (")".equals(tokens.get(j))) {
                    depth--;
                }
                j++;
            } while (j < tokens.size() && depth > 0);
        }
        return j;
    }

    /** Whether a supertype as written is one of the missing types. */
    private static boolean missing(final String supertype, final Set<String> missing) {
        final String simple = supertype.substring(supertype.lastIndexOf('.') + 1);
        return missing.contains(supertype) || missing.contains(simple)
            || missing.stream().anyMatch(name -> supertype.startsWith(name + "."));
    }

    private static boolean identifier(final String token) {
        return !token.isEmpty() && Character.isJavaIdentifierStart(token.charAt(0));
    }

    /** The identifiers and single symbols of the code outside comments, strings and character literals. */
    private static List<String> tokens(final String text) {
        final List<String> tokens = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            final int skipped = MissingAnnotations.skip(text, i);
            if (skipped != i) {
                i = skipped;
                continue;
            }
            final char c = text.charAt(i);
            if (Character.isJavaIdentifierStart(c)) {
                int end = i + 1;
                while (end < text.length() && Character.isJavaIdentifierPart(text.charAt(end))) {
                    end++;
                }
                tokens.add(text.substring(i, end));
                i = end;
            } else {
                if (!Character.isWhitespace(c)) {
                    tokens.add(String.valueOf(c));
                }
                i++;
            }
        }
        return tokens;
    }
}
