package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.Objects;

/**
 * An extension a run found, as reports, exports and {@code --version} show it.
 *
 * @param id      identifier, e.g. {@code java-kafka}
 * @param kind    kind in lower case with hyphens, e.g. {@code technology}
 * @param version version of the extension
 * @param origin  where it comes from
 * @param source  Maven coordinate or jar of an extension of the user; empty for one shipped with dddlens
 * @param enabled {@code false} if the user switched it off
 */
public record ExtensionInfo(String id, String kind, String version, ExtensionOrigin origin, String source,
        boolean enabled) {

    /**
     * Checks the values.
     *
     * @param id      identifier; not {@code null}
     * @param kind    kind; not {@code null}
     * @param version version; {@code null} becomes empty
     * @param origin  origin; not {@code null}
     * @param source  source; {@code null} becomes empty
     * @param enabled whether it is switched on
     */
    public ExtensionInfo {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(origin, "origin");
        version = version == null ? "" : version;
        source = source == null ? "" : source;
    }
}
