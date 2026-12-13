package de.kimmlingen.dddlens.domain.deployment;

import java.util.Locale;
import java.util.Objects;

/**
 * Reference to a container image.
 *
 * @param registry   host of the registry; empty if none is written
 * @param repository path of the image in the registry, e.g. {@code shop/order}
 * @param tag        tag; {@code null} if none is written
 * @param digest     digest; {@code null} if none is written
 */
public record ImageRef(String registry, String repository, String tag, String digest) {

    /**
     * Validates.
     *
     * @param registry   {@code null} becomes empty
     * @param repository not blank
     * @param tag        tag or {@code null}
     * @param digest     digest or {@code null}
     */
    public ImageRef {
        registry = registry == null ? "" : registry;
        if (repository == null || repository.isBlank()) {
            throw new IllegalArgumentException("an image needs a repository");
        }
        tag = tag == null || tag.isBlank() ? null : tag;
        digest = digest == null || digest.isBlank() ? null : digest;
    }

    /**
     * Reads a reference as written in a manifest, e.g. {@code registry.example.com/shop/order:1.4.0}.
     *
     * @param text the reference
     * @return the image
     */
    public static ImageRef parse(final String text) {
        String rest = Objects.requireNonNull(text, "text").trim();
        String digest = null;
        final int at = rest.indexOf('@');
        if (at >= 0) {
            digest = rest.substring(at + 1);
            rest = rest.substring(0, at);
        }
        String tag = null;
        final int colon = rest.lastIndexOf(':');
        if (colon > rest.lastIndexOf('/')) {
            tag = rest.substring(colon + 1);
            rest = rest.substring(0, colon);
        }
        String registry = "";
        final int slash = rest.indexOf('/');
        if (slash > 0) {
            final String first = rest.substring(0, slash);
            if (first.contains(".") || first.contains(":") || "localhost".equals(first)) {
                registry = first;
                rest = rest.substring(slash + 1);
            }
        }
        return new ImageRef(registry, rest, tag, digest);
    }

    /**
     * The last part of the repository, e.g. {@code order} for {@code shop/order}.
     *
     * @return the name
     */
    public String name() {
        return repository.substring(repository.lastIndexOf('/') + 1);
    }

    /**
     * The repository with tag or digest, without registry, e.g. {@code shop/order:1.4.0}.
     *
     * @return the text
     */
    public String nameWithState() {
        return repository + (tag != null ? ":" + tag : "") + (digest != null ? "@" + digest : "");
    }

    /**
     * Whether the image names a fixed state: a digest, or a tag other than {@code latest}.
     *
     * @return {@code true} if fixed
     */
    public boolean fixed() {
        return digest != null || tag != null && !"latest".equals(tag.toLowerCase(Locale.ROOT));
    }

    /**
     * Whether a name denotes this image: the repository or its last part, ignoring case and treating {@code _} as
     * {@code -}.
     *
     * @param candidate name of an image, artifact or repository
     * @return {@code true} if it matches
     */
    public boolean matches(final String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        final String wanted = normal(candidate);
        return normal(repository).equals(wanted) || normal(name()).equals(wanted);
    }

    private static String normal(final String text) {
        return text.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
