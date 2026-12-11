package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.Objects;

/**
 * Where the classes of a run come from and why, for reports and exports.
 *
 * @param kind       basis
 * @param reason     why this basis was chosen, e.g. {@code module shop-domain has no compiled classes}; may be
 *                   {@code null} for the earlier ways
 * @param sources    what compiling the sources showed; only with {@link BasisKind#SOURCES}
 * @param repository origin of a fetched repository, or {@code null}
 */
public record InputBasis(BasisKind kind, String reason, SourceReport sources, RepositoryOrigin repository) {

    /** Artifacts from the repository, as before. */
    public static final InputBasis REPOSITORY = new InputBasis(BasisKind.CLASSES_REPOSITORY, null, null, null);

    /** Output directories of the running Maven build, as before. */
    public static final InputBasis BUILD = new InputBasis(BasisKind.CLASSES_BUILD, null, null, null);

    /**
     * Checks that a source report comes only with sources.
     *
     * @param kind       basis; required
     * @param reason     reason or {@code null}; blank counts as missing
     * @param sources    report; required with {@link BasisKind#SOURCES}, otherwise {@code null}
     * @param repository repository or {@code null}
     */
    public InputBasis {
        Objects.requireNonNull(kind, "kind");
        reason = reason == null || reason.isBlank() ? null : reason.strip();
        if ((kind == BasisKind.SOURCES) != (sources != null)) {
            throw new IllegalArgumentException("a source report belongs to the basis SOURCES only");
        }
    }

    /**
     * Whether reports and exports name the basis: always for the new ways and for a fetched repository.
     *
     * @return {@code true} if named
     */
    public boolean named() {
        return kind.named() || repository != null;
    }
}
