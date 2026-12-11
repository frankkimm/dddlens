package de.kimmlingen.dddlens.application.rolemodel.model;

import de.kimmlingen.dddlens.domain.model.CodeFacts;
import java.nio.file.Path;
import java.util.List;

/**
 * Class input of a run.
 *
 * @param analysisEntries class directories and archives whose types are analysed
 * @param classpath       further class directories and archives needed to resolve types (dependencies)
 * @param provenance      name and version of the analysed application, for footer and model export
 * @param basis           where the classes come from, for reports and exports
 * @param code            key figures of the code of the analysed modules, collected while reading the project;
 *                        {@code null} if no sources were read, e.g. for archives
 */
public record AnalysisInput(List<Path> analysisEntries, List<Path> classpath, Provenance provenance,
        InputBasis basis, CodeFacts code) {

    /**
     * Copies the lists.
     *
     * @param analysisEntries analysed entries; {@code null} becomes empty
     * @param classpath       dependencies; {@code null} becomes empty
     * @param provenance      name and version; {@code null} becomes unknown
     * @param basis           basis; {@code null} becomes {@link InputBasis#REPOSITORY}
     * @param code            figures or {@code null}
     */
    public AnalysisInput {
        analysisEntries = analysisEntries == null ? List.of() : List.copyOf(analysisEntries);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
        provenance = provenance == null ? Provenance.UNKNOWN : provenance;
        basis = basis == null ? InputBasis.REPOSITORY : basis;
    }

    /**
     * Creates an input whose code figures are unknown.
     *
     * @param analysisEntries analysed entries
     * @param classpath       dependencies
     * @param provenance      name and version
     * @param basis           basis
     */
    public AnalysisInput(final List<Path> analysisEntries, final List<Path> classpath, final Provenance provenance,
            final InputBasis basis) {
        this(analysisEntries, classpath, provenance, basis, null);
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
                provenance.revisionDirty()), basis, code);
    }

    /**
     * Returns this input with another basis.
     *
     * @param newBasis basis of the classes
     * @return the input
     */
    public AnalysisInput withBasis(final InputBasis newBasis) {
        return new AnalysisInput(analysisEntries, classpath, provenance, newBasis, code);
    }

    /**
     * Returns this input with the revision of the project it was read from.
     *
     * @param commit commit of the project
     * @param dirty  the project had uncommitted changes
     * @return the input
     */
    public AnalysisInput withRevision(final String commit, final boolean dirty) {
        return new AnalysisInput(analysisEntries, classpath, provenance.withRevision(commit, dirty), basis, code);
    }

    /**
     * Returns this input with the key figures of the code it was read from.
     *
     * @param newCode the figures; {@code null} if unknown
     * @return the input
     */
    public AnalysisInput withCode(final CodeFacts newCode) {
        return new AnalysisInput(analysisEntries, classpath, provenance, basis, newCode);
    }
}
