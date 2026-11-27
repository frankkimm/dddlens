package de.kimmlingen.dddlens.application.model;

import java.nio.file.Path;
import java.util.List;

/**
 * Class input of a run.
 *
 * @param analysisEntries class directories and archives whose types are analysed
 * @param classpath       further class directories and archives needed to resolve types (dependencies)
 * @param provenance      name and version of the analysed application, for footer and model export
 * @param basis           where the classes come from, for reports and exports
 */
public record AnalysisInput(List<Path> analysisEntries, List<Path> classpath, Provenance provenance,
        InputBasis basis) {

    /**
     * Copies the lists.
     *
     * @param analysisEntries analysed entries; {@code null} becomes empty
     * @param classpath       dependencies; {@code null} becomes empty
     * @param provenance      name and version; {@code null} becomes unknown
     * @param basis           basis; {@code null} becomes {@link InputBasis#REPOSITORY}
     */
    public AnalysisInput {
        analysisEntries = analysisEntries == null ? List.of() : List.copyOf(analysisEntries);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
        provenance = provenance == null ? Provenance.UNKNOWN : provenance;
        basis = basis == null ? InputBasis.REPOSITORY : basis;
    }

    /**
     * Creates an input whose classes come from artifacts, as before.
     *
     * @param analysisEntries analysed entries
     * @param classpath       dependencies
     * @param provenance      name and version
     */
    public AnalysisInput(final List<Path> analysisEntries, final List<Path> classpath, final Provenance provenance) {
        this(analysisEntries, classpath, provenance, null);
    }

    /**
     * Creates an input without name and version of the application.
     *
     * @param analysisEntries analysed entries
     * @param classpath       dependencies
     */
    public AnalysisInput(final List<Path> analysisEntries, final List<Path> classpath) {
        this(analysisEntries, classpath, null);
    }

    /**
     * Returns this input with the name and version of the application.
     *
     * @param name    name of the application
     * @param version version of the application
     * @return the input
     */
    public AnalysisInput withApplication(final String name, final String version) {
        return new AnalysisInput(analysisEntries, classpath,
            new Provenance(name, version, provenance.dddlensVersion(), provenance.revisionCommit(),
                provenance.revisionDirty()), basis);
    }

    /**
     * Returns this input with another basis.
     *
     * @param newBasis basis of the classes
     * @return the input
     */
    public AnalysisInput withBasis(final InputBasis newBasis) {
        return new AnalysisInput(analysisEntries, classpath, provenance, newBasis);
    }

    /**
     * Returns this input with the revision of the project it was read from.
     *
     * @param commit commit of the project
     * @param dirty  the project had uncommitted changes
     * @return the input
     */
    public AnalysisInput withRevision(final String commit, final boolean dirty) {
        return new AnalysisInput(analysisEntries, classpath, provenance.withRevision(commit, dirty), basis);
    }
}
