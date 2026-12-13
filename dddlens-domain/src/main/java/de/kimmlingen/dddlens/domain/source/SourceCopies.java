package de.kimmlingen.dddlens.domain.source;

import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * The local copies of the repositories a run fetched, by repository and state. A place in a file of such a repository
 * that brings no copy of its own gets the copy, so that a file of the copy named by its absolute path finds its place
 * in the repository. A link leads only into the web view of the hosting service, never to the folder of the copy.
 *
 * @param copies the folder of each copy, by {@link #key(String, String)}
 */
public record SourceCopies(Map<String, Path> copies) {

    /** No copies known. */
    public static final SourceCopies NONE = new SourceCopies(null);

    /**
     * Copies the folders.
     *
     * @param copies {@code null} becomes empty
     */
    public SourceCopies {
        copies = copies == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(copies));
    }

    /**
     * The key of a copy.
     *
     * @param repository address of the repository
     * @param state      branch, tag or commit as the places name it
     * @return the key
     */
    public static String key(final String repository, final String state) {
        return repository + "|" + (state == null ? "" : state);
    }

    /**
     * Returns the place with the copy of its repository at its state, if the place brings none of its own.
     *
     * @param place the place
     * @return the place with the copy; unchanged without a known copy
     */
    public SourceRef located(final SourceRef place) {
        if (place.kind() != SourceRef.Kind.FILE || place.repository() == null || place.copy() != null) {
            return place;
        }
        final Path copy = copies.get(key(place.repository(), place.commit()));
        return copy == null ? place : SourceRef.file(place.repository(), place.commit(), place.path(), place.line(),
            copy);
    }

    /**
     * Resolves the target of a link that carries a place in the sources: the web view of the hosting service at the
     * state of the copy; never the file of the copy itself.
     *
     * @param link the link, starting with {@link SourceRef#PREFIX}
     * @return the target; {@code null} if the link carries no place or none can be reached
     */
    public String target(final String link) {
        return SourceRef.parse(link).map(this::located).flatMap(SourceRef::target).orElse(null);
    }
}
