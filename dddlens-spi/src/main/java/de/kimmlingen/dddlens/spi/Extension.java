package de.kimmlingen.dddlens.spi;

import java.util.Objects;

/**
 * Description of an extension.
 *
 * @param id         unique identifier, e.g. {@code java}, {@code java-kafka}, {@code page-html}
 * @param kind       kind of the extension
 * @param version    version of the extension
 * @param spiVersion version of the extension points it was built for, see {@link SpiVersion}
 * @param language   identifier of the language a technology belongs to, e.g. {@code java}; {@code null} for other
 *                   kinds
 */
public record Extension(String id, ExtensionKind kind, String version, String spiVersion, String language) {

    /**
     * Checks the description.
     *
     * @param id         identifier; not blank
     * @param kind       kind; not {@code null}
     * @param version    version; {@code null} becomes empty
     * @param spiVersion version of the extension points; not blank
     * @param language   language of a technology; required for {@link ExtensionKind#TECHNOLOGY}
     */
    public Extension {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("an extension needs an identifier");
        }
        Objects.requireNonNull(kind, "kind");
        version = version == null ? "" : version;
        if (spiVersion == null || spiVersion.isBlank()) {
            throw new IllegalArgumentException("extension " + id + " names no version of the extension points");
        }
        if (kind == ExtensionKind.TECHNOLOGY && (language == null || language.isBlank())) {
            throw new IllegalArgumentException("technology " + id + " names no language");
        }
    }

    /**
     * Describes an extension shipped with dddlens, built for the current version of the extension points; its
     * version is that of dddlens, filled in when it is loaded.
     *
     * @param id   identifier
     * @param kind kind
     * @return the description
     */
    public static Extension builtIn(final String id, final ExtensionKind kind) {
        return new Extension(id, kind, "", SpiVersion.CURRENT, null);
    }

    /**
     * Describes a technology shipped with dddlens, built for the current version of the extension points.
     *
     * @param id       identifier
     * @param language language of the technology
     * @return the description
     */
    public static Extension builtInTechnology(final String id, final String language) {
        return new Extension(id, ExtensionKind.TECHNOLOGY, "", SpiVersion.CURRENT, language);
    }

    /**
     * Returns the description with another version.
     *
     * @param newVersion the version
     * @return the description
     */
    public Extension withVersion(final String newVersion) {
        return new Extension(id, kind, newVersion, spiVersion, language);
    }
}
