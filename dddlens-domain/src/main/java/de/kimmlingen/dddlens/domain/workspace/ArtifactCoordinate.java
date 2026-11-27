package de.kimmlingen.dddlens.domain.workspace;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Maven coordinates of an artifact, {@code groupId:artifactId[:version]}. Without a version the version of the
 * application applies.
 *
 * @param groupId    group id
 * @param artifactId artifact id
 * @param version    version; {@code null} if the version of the application applies
 */
public record ArtifactCoordinate(String groupId, String artifactId, String version) {

    private static final Pattern PART = Pattern.compile("[A-Za-z0-9_.-]+");

    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9_.+-]+");

    /**
     * Validates the parts.
     *
     * @param groupId    group id; letters, digits, {@code . _ -}
     * @param artifactId artifact id; letters, digits, {@code . _ -}
     * @param version    version or {@code null}; a blank version counts as missing
     */
    public ArtifactCoordinate {
        groupId = requirePart(groupId, "groupId");
        artifactId = requirePart(artifactId, "artifactId");
        if (version != null && version.isBlank()) {
            version = null;
        }
        if (version != null && !VERSION.matcher(version).matches()) {
            throw new IllegalArgumentException("invalid version '" + version + "'");
        }
    }

    /**
     * Parses {@code groupId:artifactId} or {@code groupId:artifactId:version}. Type and classifier are not
     * supported.
     *
     * @param text the coordinates
     * @return the coordinates
     * @throws IllegalArgumentException for any other form
     */
    public static ArtifactCoordinate parse(final String text) {
        Objects.requireNonNull(text, "text");
        final String[] parts = text.trim().split(":", -1);
        if (parts.length < 2 || parts.length > 3) {
            throw new IllegalArgumentException("'" + text + "' is no coordinate groupId:artifactId[:version]");
        }
        return new ArtifactCoordinate(parts[0], parts[1], parts.length == 3 ? parts[2] : null);
    }

    /**
     * Returns these coordinates with a version, keeping an own version.
     *
     * @param defaultVersion version to use if these coordinates have none; may be {@code null}
     * @return coordinates with the own or the default version
     */
    public ArtifactCoordinate withDefaultVersion(final String defaultVersion) {
        return version != null ? this : new ArtifactCoordinate(groupId, artifactId, defaultVersion);
    }

    /**
     * Whether a version is known.
     *
     * @return {@code true} with a version
     */
    public boolean hasVersion() {
        return version != null;
    }

    /**
     * Group and artifact id without version, used to detect the same artifact.
     *
     * @return {@code groupId:artifactId}
     */
    public String key() {
        return groupId + ":" + artifactId;
    }

    /**
     * Returns the coordinates as written in a workspace file.
     *
     * @return {@code groupId:artifactId[:version]}
     */
    @Override
    public String toString() {
        return version == null ? key() : key() + ":" + version;
    }

    private static String requirePart(final String value, final String name) {
        if (value == null || !PART.matcher(value).matches()) {
            throw new IllegalArgumentException("invalid " + name + " '" + value + "'");
        }
        return value;
    }
}
