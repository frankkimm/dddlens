package de.kimmlingen.dddlens.domain.module;

import java.util.Objects;

/**
 * A library a module depends on.
 *
 * @param groupId    group of the library
 * @param artifactId the library
 * @param scope      Maven scope, e.g. {@code compile}
 * @param group      its group
 */
public record ExternalDependency(String groupId, String artifactId, String scope, LibraryGroup group)
        implements Comparable<ExternalDependency> {

    /**
     * Validates the components.
     *
     * @param groupId    group; required
     * @param artifactId artifact; required
     * @param scope      scope; {@code null} becomes {@code compile}
     * @param group      group; {@code null} becomes {@link LibraryGroup#OTHER}
     */
    public ExternalDependency {
        Objects.requireNonNull(groupId, "groupId");
        Objects.requireNonNull(artifactId, "artifactId");
        scope = scope == null ? "compile" : scope;
        group = group == null ? LibraryGroup.OTHER : group;
    }

    /**
     * Returns the coordinate, e.g. {@code org.springframework:spring-context}.
     *
     * @return group and artifact
     */
    public String coordinate() {
        return groupId + ":" + artifactId;
    }

    @Override
    public int compareTo(final ExternalDependency other) {
        return coordinate().compareTo(other.coordinate());
    }
}
