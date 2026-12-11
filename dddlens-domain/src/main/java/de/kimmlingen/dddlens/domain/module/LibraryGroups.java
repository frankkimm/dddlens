package de.kimmlingen.dddlens.domain.module;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tells the group of a library from its coordinate: a table of prefixes of {@code groupId} or
 * {@code groupId:artifactId}; the longest matching prefix wins. The prefixes come from the technologies of the run
 * ({@link TechnologyHints}) and from the configuration; dddlens itself knows none.
 */
public final class LibraryGroups {

    private final Map<String, LibraryGroup> prefixes;

    /**
     * Creates the table from the configuration only.
     *
     * @param extra prefixes and their group; {@code null} for none
     */
    public LibraryGroups(final Map<String, LibraryGroup> extra) {
        this(null, extra);
    }

    /**
     * Creates the table from the technologies of the run and the configuration, which takes precedence.
     *
     * @param known prefixes the technologies name; {@code null} for none
     * @param extra prefixes of the configuration; {@code null} for none
     */
    public LibraryGroups(final Map<String, LibraryGroup> known, final Map<String, LibraryGroup> extra) {
        this.prefixes = new LinkedHashMap<>();
        if (known != null) {
            this.prefixes.putAll(known);
        }
        if (extra != null) {
            this.prefixes.putAll(extra);
        }
    }

    /**
     * Tells the group of a library.
     *
     * @param groupId    its group
     * @param artifactId its artifact
     * @return the group of the longest matching prefix, {@link LibraryGroup#OTHER} without one
     */
    public LibraryGroup group(final String groupId, final String artifactId) {
        final String coordinate = groupId + ":" + artifactId;
        String best = null;
        for (final String prefix : prefixes.keySet()) {
            if (matches(prefix, groupId, coordinate) && (best == null || prefix.length() > best.length())) {
                best = prefix;
            }
        }
        return best == null ? LibraryGroup.OTHER : prefixes.get(best);
    }

    /**
     * Tells whether a prefix matches a library: a group prefix matches the group and its subgroups, a prefix with
     * artifact the artifacts starting with it.
     */
    static boolean matches(final String prefix, final String groupId, final String coordinate) {
        if (prefix.contains(":")) {
            return coordinate.startsWith(prefix);
        }
        return groupId.equals(prefix) || groupId.startsWith(prefix + ".");
    }
}
