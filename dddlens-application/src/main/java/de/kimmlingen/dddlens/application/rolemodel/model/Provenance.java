package de.kimmlingen.dddlens.application.rolemodel.model;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Versions a run documents: the analysed application and dddlens.
 *
 * @param applicationName    name of the application, {@code null} if unknown
 * @param applicationVersion version of the application, {@code null} if unknown
 * @param dddlensVersion     version of dddlens, {@code null} if unknown
 * @param revisionCommit     commit of the project if it is a Git repository of its own or was fetched; {@code null}
 *                           otherwise
 * @param revisionDirty      the project had uncommitted changes
 * @param sourceRepository   address of the project's repository, for links into its sources; {@code null} if unknown
 * @param sourceDirectory    folder of the repository's copy the project was read from, for links to local files;
 *                           {@code null} if unknown
 */
public record Provenance(String applicationName, String applicationVersion, String dddlensVersion,
        String revisionCommit, boolean revisionDirty, String sourceRepository, Path sourceDirectory) {

    /** Nothing known. */
    public static final Provenance UNKNOWN = new Provenance(null, null, null);

    /**
     * Normalises blank values.
     *
     * @param applicationName    name; blank becomes {@code null}
     * @param applicationVersion version; blank becomes {@code null}
     * @param dddlensVersion     version of dddlens; blank becomes {@code null}
     * @param revisionCommit     commit; blank becomes {@code null}
     * @param revisionDirty      only with a commit
     * @param sourceRepository   address; blank becomes {@code null}
     * @param sourceDirectory    folder or {@code null}
     */
    public Provenance {
        sourceRepository = blankToNull(sourceRepository);
        applicationName = blankToNull(applicationName);
        applicationVersion = blankToNull(applicationVersion);
        dddlensVersion = blankToNull(dddlensVersion);
        revisionCommit = blankToNull(revisionCommit);
        revisionDirty = revisionDirty && revisionCommit != null;
    }

    /**
     * Creates the versions without a revision of the project.
     *
     * @param applicationName    name; blank becomes {@code null}
     * @param applicationVersion version; blank becomes {@code null}
     * @param dddlensVersion     version of dddlens; blank becomes {@code null}
     */
    public Provenance(final String applicationName, final String applicationVersion, final String dddlensVersion) {
        this(applicationName, applicationVersion, dddlensVersion, null, false);
    }

    /**
     * Creates the versions without the origin of the sources.
     *
     * @param applicationName    name; blank becomes {@code null}
     * @param applicationVersion version; blank becomes {@code null}
     * @param dddlensVersion     version of dddlens; blank becomes {@code null}
     * @param revisionCommit     commit; blank becomes {@code null}
     * @param revisionDirty      only with a commit
     */
    public Provenance(final String applicationName, final String applicationVersion, final String dddlensVersion,
            final String revisionCommit, final boolean revisionDirty) {
        this(applicationName, applicationVersion, dddlensVersion, revisionCommit, revisionDirty, null, null);
    }

    /**
     * Returns these versions with the revision of the project.
     *
     * @param commit commit of the project
     * @param dirty  the project had uncommitted changes
     * @return the provenance
     */
    public Provenance withRevision(final String commit, final boolean dirty) {
        return new Provenance(applicationName, applicationVersion, dddlensVersion, commit, dirty, sourceRepository,
            sourceDirectory);
    }

    /**
     * Returns these versions with the origin of the sources, for links into them.
     *
     * @param repository address of the repository; {@code null} if unknown
     * @param directory  folder of the copy the project was read from; {@code null} if unknown
     * @return the provenance
     */
    public Provenance withSources(final String repository, final Path directory) {
        return new Provenance(applicationName, applicationVersion, dddlensVersion, revisionCommit, revisionDirty,
            repository, directory);
    }

    /**
     * Returns these versions with the version of dddlens.
     *
     * @param version version of dddlens
     * @return the provenance
     */
    public Provenance withDddlensVersion(final String version) {
        return new Provenance(applicationName, applicationVersion, version, revisionCommit, revisionDirty,
            sourceRepository, sourceDirectory);
    }

    /**
     * Returns the footer of a diagram, e.g. {@code order-service 1.2.0 · dddlens 0.2.0}.
     *
     * @param project {@code true} to name the application with its version
     * @param dddlens {@code true} to name the version of dddlens
     * @return the footer; empty if none of the chosen parts is known. The application is named only with a version.
     */
    public String footer(final boolean project, final boolean dddlens) {
        final List<String> parts = new ArrayList<>();
        if (project && applicationVersion != null) {
            parts.add(applicationName == null ? applicationVersion : applicationName + " " + applicationVersion);
        }
        if (dddlens && dddlensVersion != null) {
            parts.add("dddlens " + dddlensVersion);
        }
        return String.join(" · ", parts);
    }

    private static String blankToNull(final String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
