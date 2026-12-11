package de.kimmlingen.dddlens.adapter.out.api.ref;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * Resolves the location of a referenced document against the location of the referring one: a file
 * ({@code file:}), an entry of a jar ({@code jar:file:…!/entry}) or an address ({@code http:}, {@code https:}).
 */
public final class Locations {

    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]+:");
    private static final String JAR_SEPARATOR = "!/";

    private Locations() {
    }

    /**
     * Resolves a reference to a document.
     *
     * @param base      absolute location of the referring document; {@code null} if unknown
     * @param reference the document part of a reference, absolute or relative, e.g. {@code ../schemas/a.yaml}
     * @return the absolute location; {@code null} if it cannot be told, e.g. a relative reference without base or a
     *         path that leaves the jar
     */
    public static String resolve(final String base, final String reference) {
        if (reference == null || reference.isBlank()) {
            return base;
        }
        if (SCHEME.matcher(reference).find()) {
            return reference;
        }
        if (base == null) {
            return null;
        }
        try {
            if (base.startsWith("jar:")) {
                final int separator = base.indexOf(JAR_SEPARATOR);
                if (separator < 0) {
                    return null;
                }
                final String entry = URI.create("entry:/" + base.substring(separator + JAR_SEPARATOR.length()))
                    .resolve(reference).getPath();
                if (entry == null || entry.startsWith("/..")) {
                    return null;
                }
                return base.substring(0, separator + JAR_SEPARATOR.length()) + entry.substring(1);
            }
            return URI.create(base).resolve(reference).toString();
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }
}
