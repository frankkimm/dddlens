package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.rolemodel.model.LombokUse;
import de.kimmlingen.dddlens.application.rolemodel.model.RepositoryOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.SkippedFile;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import java.util.List;
import java.util.SortedMap;
import java.util.SortedSet;

/**
 * Where the classes of a run came from, in the model and the analysis export. Written only for the classes of a
 * project directory, for sources and for fetched repositories; runs from the repository or the running build write
 * exactly what they wrote before.
 *
 * @param kind                   {@code classes-project}, {@code sources} or, with a fetched repository only,
 *                               {@code classes-repository}
 * @param reason                 why this basis was chosen; left out if there is none
 * @param filesRead              compiled Java files; only with sources
 * @param skippedFiles           files not compiled; only with sources
 * @param missingTypes           types found nowhere, with the types that refer to them; only with sources
 * @param uncompilableMethods    methods whose body could not be compiled; only with sources
 * @param unresolvedDependencies dependencies that could not be resolved; only with sources
 * @param lombok                 how Lombok took part; only with sources and Lombok on the class path
 * @param repository             fetched repository; left out otherwise
 */
@JsonPropertyOrder({"kind", "reason", "filesRead", "skippedFiles", "missingTypes", "uncompilableMethods",
    "unresolvedDependencies", "lombok", "repository"})
@JsonInclude(JsonInclude.Include.NON_NULL)
record BasisExport(String kind, String reason, Integer filesRead, List<SkippedExport> skippedFiles,
        SortedMap<String, SortedSet<String>> missingTypes, SortedSet<String> uncompilableMethods,
        List<String> unresolvedDependencies, LombokExport lombok, RepositoryExport repository) {

    /**
     * A file not compiled.
     *
     * @param path   path relative to the project directory
     * @param reason {@code other-language} or {@code syntax-error}
     */
    @JsonPropertyOrder({"path", "reason"})
    record SkippedExport(String path, String reason) {
    }

    /**
     * Lombok in the compilation.
     *
     * @param mode    {@code agent}, {@code delombok} or {@code unavailable}
     * @param version Lombok version of the project
     */
    @JsonPropertyOrder({"mode", "version"})
    record LombokExport(String mode, String version) {
    }

    /**
     * A fetched repository.
     *
     * @param url       address
     * @param requested requested state
     * @param commit    checked out commit
     */
    @JsonPropertyOrder({"url", "requested", "commit"})
    record RepositoryExport(String url, String requested, String commit) {
    }

    /**
     * Describes the basis of a run.
     *
     * @param basis the basis
     * @return the export, or {@code null} if the basis is not named
     */
    static BasisExport of(final InputBasis basis) {
        if (basis == null || !basis.named()) {
            return null;
        }
        final SourceReport sources = basis.sources();
        final RepositoryOrigin origin = basis.repository();
        final RepositoryExport repository = origin == null ? null
            : new RepositoryExport(origin.url(), origin.requested(), origin.commit());
        if (sources == null) {
            return new BasisExport(basis.kind().fileName(), basis.reason(), null, null, null, null, null, null,
                repository);
        }
        final LombokExport lombok = sources.lombok().mode() == LombokUse.Mode.NONE
            ? null : new LombokExport(sources.lombok().mode().fileName(), sources.lombok().version());
        return new BasisExport(basis.kind().fileName(), basis.reason(), sources.filesRead(),
            sources.skippedFiles().stream().map(file -> new SkippedExport(file.path(), reason(file))).toList(),
            sources.missingTypes(), sources.uncompilableMethods(), sources.unresolvedDependencies(), lombok,
            repository);
    }

    private static String reason(final SkippedFile file) {
        return file.reason().fileName();
    }
}
