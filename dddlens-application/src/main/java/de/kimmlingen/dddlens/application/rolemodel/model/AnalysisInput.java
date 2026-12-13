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
 * @param processSources  further sources of process models, e.g. named by the workspace
 */
public record AnalysisInput(List<Path> analysisEntries, List<Path> classpath, Provenance provenance,
        InputBasis basis, CodeFacts code, List<ProcessModelSource> processSources) {

    /**
     * Copies the lists.
     *
     * @param analysisEntries analysed entries; {@code null} becomes empty
     * @param classpath       dependencies; {@code null} becomes empty
     * @param provenance      name and version; {@code null} becomes unknown
     * @param basis           basis; {@code null} becomes {@link InputBasis#REPOSITORY}
     * @param code            figures or {@code null}
     * @param processSources  sources of process models; {@code null} becomes empty
     */
    public AnalysisInput {
        processSources = processSources == null ? List.of() : List.copyOf(processSources);
        analysisEntries = analysisEntries == null ? List.of() : List.copyOf(analysisEntries);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
        provenance = provenance == null ? Provenance.UNKNOWN : provenance;
        basis = basis == null ? InputBasis.REPOSITORY : basis;
    }

    /**
     * Creates an input without further sources of process models.
     *
     * @param analysisEntries analysed entries
     * @param classpath       dependencies
     * @param provenance      name and version
     * @param basis           basis
     * @param code            figures or {@code null}
     */
    public AnalysisInput(final List<Path> analysisEntries, final List<Path> classpath, final Provenance provenance,
            final InputBasis basis, final CodeFacts code) {
        this(analysisEntries, classpath, provenance, basis, code, null);
    }

    /**
     * Returns this input with further sources of process models.
     *
     * @param sources the sources
     * @return the input
     */
    public AnalysisInput withProcessSources(final List<ProcessModelSource> sources) {
        return new AnalysisInput(analysisEntries, classpath, provenance, basis, code, sources);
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
                provenance.revisionDirty(), provenance.sourceRepository(), provenance.sourceDirectory()), basis,
            code, processSources);
    }

    /**
     * Returns this input with another basis.
     *
     * @param newBasis basis of the classes
     * @return the input
     */
    public AnalysisInput withBasis(final InputBasis newBasis) {
        return new AnalysisInput(analysisEntries, classpath, provenance, newBasis, code, processSources);
    }

    /**
     * Returns this input with the revision of the project it was read from.
     *
     * @param commit commit of the project
     * @param dirty  the project had uncommitted changes
     * @return the input
     */
    public AnalysisInput withRevision(final String commit, final boolean dirty) {
        return new AnalysisInput(analysisEntries, classpath, provenance.withRevision(commit, dirty), basis, code,
            processSources);
    }

    /**
     * Returns this input with the origin of its sources, for links into them.
     *
     * @param repository address of the repository; {@code null} if unknown
     * @param directory  folder of the copy the project was read from; {@code null} if unknown
     * @return the input
     */
    public AnalysisInput withSources(final String repository, final Path directory) {
        return new AnalysisInput(analysisEntries, classpath, provenance.withSources(repository, directory), basis,
            code, processSources);
    }

    /**
     * Returns this input with the key figures of the code it was read from.
     *
     * @param newCode the figures; {@code null} if unknown
     * @return the input
     */
    public AnalysisInput withCode(final CodeFacts newCode) {
        return new AnalysisInput(analysisEntries, classpath, provenance, basis, newCode, processSources);
    }
}
