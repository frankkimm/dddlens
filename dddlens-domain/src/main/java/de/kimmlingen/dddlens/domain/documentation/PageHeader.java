package de.kimmlingen.dddlens.domain.documentation;

import java.util.Objects;

/**
 * Where a page comes from, for its marking line and its overview.
 *
 * @param subject          the application or workspace
 * @param version          its version; {@code null} if unknown
 * @param revision         the revision of its sources, e.g. a commit; {@code null} if unknown
 * @param generatorVersion the version of dddlens
 */
public record PageHeader(String subject, String version, String revision, String generatorVersion) {

    /**
     * Validates the components.
     *
     * @param subject          subject; required
     * @param version          version or {@code null}
     * @param revision         revision or {@code null}
     * @param generatorVersion version of dddlens or {@code null}
     */
    public PageHeader {
        Objects.requireNonNull(subject, "subject");
    }

    /**
     * Returns the source as named in the marking line, e.g. {@code order-service 1.0.0 (5f3e9a1)}.
     *
     * @return the source
     */
    public String source() {
        return subject + (version == null || version.isBlank() ? "" : " " + version)
            + (revision == null || revision.isBlank() ? "" : " (" + revision + ")");
    }
}
