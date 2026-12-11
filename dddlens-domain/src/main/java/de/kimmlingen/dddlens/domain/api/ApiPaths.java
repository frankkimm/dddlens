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
}
