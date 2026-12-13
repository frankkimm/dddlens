package de.kimmlingen.dddlens.domain.export;

import de.kimmlingen.dddlens.domain.model.CodeFacts;
import java.util.List;

/**
 * Application of a model export.
 *
 * @param basePackage     base package of the configuration
 * @param version         version of the application; {@code null} if unknown
 * @param scope           package patterns in scope
 * @param ignoredPackages package patterns left out
 * @param revisionCommit  commit the export was made from; {@code null} if the export does not name one
 * @param revisionDirty   {@code true} if the working copy had uncommitted changes
 * @param code            key figures of its code; {@code null} if the export names none
 * @param revisionRepository address of the repository of the documented project, for links into its sources;
 *                           {@code null} if the export names none
 */
public record ExportedApplication(String basePackage, String version, List<String> scope,
        List<String> ignoredPackages, String revisionCommit, boolean revisionDirty, CodeFacts code,
        String revisionRepository) {

    /**
     * Normalises the components.
     *
     * @param basePackage     base package; {@code null} becomes empty
     * @param version         version; blank becomes {@code null}
     * @param scope           patterns; {@code null} becomes empty
     * @param ignoredPackages patterns; {@code null} becomes empty
     * @param revisionCommit  commit; blank becomes {@code null}
     * @param revisionDirty   uncommitted changes
     * @param code            figures or {@code null}
     * @param revisionRepository address; blank becomes {@code null}
     */
    public ExportedApplication {
        basePackage = basePackage == null ? "" : basePackage;
        version = version == null || version.isBlank() ? null : version;
        scope = scope == null ? List.of() : List.copyOf(scope);
        ignoredPackages = ignoredPackages == null ? List.of() : List.copyOf(ignoredPackages);
        revisionCommit = revisionCommit == null || revisionCommit.isBlank() ? null : revisionCommit;
        revisionRepository = revisionRepository == null || revisionRepository.isBlank() ? null : revisionRepository;
    }

    /**
     * Creates an application whose export names no repository.
     *
     * @param basePackage     base package
     * @param version         version
     * @param scope           patterns
     * @param ignoredPackages patterns
     * @param revisionCommit  commit
     * @param revisionDirty   uncommitted changes
     * @param code            figures or {@code null}
     */
    public ExportedApplication(final String basePackage, final String version, final List<String> scope,
            final List<String> ignoredPackages, final String revisionCommit, final boolean revisionDirty,
            final CodeFacts code) {
        this(basePackage, version, scope, ignoredPackages, revisionCommit, revisionDirty, code, null);
    }

    /**
     * Creates an application whose export names no figures of its code.
     *
     * @param basePackage     base package
     * @param version         version
     * @param scope           patterns
     * @param ignoredPackages patterns
     * @param revisionCommit  commit
     * @param revisionDirty   uncommitted changes
     */
    public ExportedApplication(final String basePackage, final String version, final List<String> scope,
            final List<String> ignoredPackages, final String revisionCommit, final boolean revisionDirty) {
        this(basePackage, version, scope, ignoredPackages, revisionCommit, revisionDirty, null, null);
    }

    /**
     * Shortens a qualified name to the part below the base package, for reports.
     *
     * @param qualifiedName qualified name
     * @return the name relative to the base package, or unchanged if it is not below it
     */
    public String relative(final String qualifiedName) {
        if (qualifiedName == null || basePackage.isEmpty()) {
            return qualifiedName;
        }
        final String prefix = basePackage + ".";
        return qualifiedName.startsWith(prefix) ? qualifiedName.substring(prefix.length()) : qualifiedName;
    }
}
