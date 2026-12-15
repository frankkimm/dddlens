package de.kimmlingen.dddlens.domain.api;

import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Normal form of paths, so that a path of a call, of a specification and of an endpoint can be compared: a leading
 * slash, no trailing one, no doubled slashes, every placeholder as {@code {}}.
 */
public final class ApiPaths {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$?\\{[^}/]*}|:[A-Za-z_][A-Za-z0-9_]*|<[^>/]*>");

    private ApiPaths() {
    }

    /**
     * Normalises a path.
     *
     * @param path a path, with or without scheme and host; a query is dropped
     * @return the normal form, at least {@code /}
     */
    public static String normalise(final String path) {
        String rest = path.strip();
        final int scheme = rest.indexOf("://");
        if (scheme >= 0) {
            final int slash = rest.indexOf('/', scheme + 3);
            rest = slash < 0 ? "/" : rest.substring(slash);
        }
        final int query = rest.indexOf('?');
        if (query >= 0) {
            rest = rest.substring(0, query);
        }
        final String joined = String.join("/", Arrays.stream(rest.split("/")).filter(part -> !part.isEmpty())
            .toList());
        return "/" + joined;
    }

    /**
     * The path with every placeholder as {@code {}}, for comparing.
     *
     * @param path a normalised path
     * @return the shape of the path
     */
    public static String shape(final String path) {
        return PLACEHOLDER.matcher(path).replaceAll("{}");
    }

    /**
     * Tells whether two paths have the same shape once normalised, whatever the names of their placeholders.
     *
     * @param one   a path
     * @param other another path
     * @return whether both have the same shape; {@code false} if one is {@code null}
     */
    public static boolean samePath(final String one, final String other) {
        return one != null && other != null && shape(normalise(one)).equals(shape(normalise(other)));
    }

    /**
     * Tells whether two operations written as {@code METHOD /path} are the same endpoint. The methods are equal apart
     * from case; the paths are equal after normalising, whatever the names of their placeholders
     * ({@code {oeId}} and {@code {id}}), or one path ends with the other one, so that a prefix of the application or
     * of a gateway in front of it does not matter. The root path alone matches only itself.
     *
     * @param one   an operation, {@code METHOD /path}
     * @param other another operation, {@code METHOD /path}
     * @return whether both name the same endpoint
     */
    public static boolean sameOperation(final String one, final String other) {
        if (one == null || other == null) {
            return false;
        }
        final String[] first = split(one);
        final String[] second = split(other);
        if (!first[0].equalsIgnoreCase(second[0])) {
            return false;
        }
        final String a = shape(normalise(first[1]));
        final String b = shape(normalise(second[1]));
        if (a.equals(b)) {
            return true;
        }
        final String shorter = a.length() < b.length() ? a : b;
        final String longer = a.length() < b.length() ? b : a;
        return !"/".equals(shorter) && longer.endsWith(shorter);
    }

    /** Splits {@code METHOD /path} into method and path; without a method the method is empty. */
    private static String[] split(final String operation) {
        final String text = operation.strip();
        final int space = text.indexOf(' ');
        return space < 0 ? new String[] {"", text} : new String[] {text.substring(0, space), text.substring(space + 1)
            .strip()};
    }
}
