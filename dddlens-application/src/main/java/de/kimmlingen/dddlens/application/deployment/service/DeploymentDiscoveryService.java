package de.kimmlingen.dddlens.application.deployment.service;

import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentAnalysisPort;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentSourcesPort;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.deployment.DeploymentProposal;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Finds in the projects of the applications what the entry {@code deployments.sources} of the workspace file should
 * name: the folders with definitions of deliveries, as the loaded extensions read them, or else the charts. A workspace
 * that names deliveries already gets no proposal.
 */
public class DeploymentDiscoveryService {

    /** The state of a local project: the one it has checked out. */
    public static final String CHECKED_OUT = "HEAD";

    private final DeploymentSourcesPort sources;
    private final DeploymentAnalysisPort analysis;
    private final DeploymentProposal proposal = new DeploymentProposal();

    /**
     * Creates the service.
     *
     * @param sources  reading the files of a folder
     * @param analysis the extensions for deliveries, which recognise the files of definitions
     */
    public DeploymentDiscoveryService(final DeploymentSourcesPort sources, final DeploymentAnalysisPort analysis) {
        this.sources = Objects.requireNonNull(sources, "sources");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
    }

    /**
     * Proposes the sources of deliveries for the projects of a workspace, one per repository.
     *
     * @param workspace the workspace; its repositories must have been fetched
     * @return the proposed sources; empty if the workspace names deliveries or no project holds any
     */
    public List<DeploymentSettings.Source> propose(final Workspace workspace) {
        if (workspace.deployment().enabled()) {
            return List.of();
        }
        final Map<String, Path> folders = new LinkedHashMap<>();
        final Map<String, String> refs = new LinkedHashMap<>();
        for (final Application application : workspace.applications()) {
            final RepositorySource repository = application.project().repository();
            if (repository != null && workspace.checkouts() != null) {
                folders.putIfAbsent(repository.url(), workspace.checkouts().resolve(repository.checkoutPath()));
                refs.putIfAbsent(repository.url(), repository.commit() != null ? repository.commit()
                    : repository.tag());
            } else if (application.project().directory() != null) {
                final Path directory = application.project().directory().toAbsolutePath().normalize();
                final String location = workspace.directory().toAbsolutePath().normalize().relativize(directory)
                    .toString().replace('\\', '/');
                folders.putIfAbsent(location.isEmpty() ? "." : location, directory);
                refs.putIfAbsent(location.isEmpty() ? "." : location, CHECKED_OUT);
            }
        }
        final List<DeploymentSettings.Source> proposed = new ArrayList<>();
        folders.forEach((repository, folder) -> propose(repository, refs.get(repository), folder).ifPresent(
            proposed::add));
        return proposed;
    }

    /**
     * Proposes the source of deliveries of one folder.
     *
     * @param repository the address or path the workspace file names
     * @param ref        the state; {@code null} for the default branch
     * @param folder     the folder to read
     * @return the source; empty if it holds neither definitions nor charts
     */
    public Optional<DeploymentSettings.Source> propose(final String repository, final String ref,
            final Path folder) {
        if (folder == null || !Files.isDirectory(folder)) {
            return Optional.empty();
        }
        final List<DefinitionFiles.File> files = sources.files(folder, List.of());
        // without an extension for deliveries no file is a definition, the charts are still proposed; the templates of
        // a chart are no definitions until rendered and are not even YAML
        final List<DefinitionFiles.File> candidates = files.stream()
            .filter(file -> !file.path().matches("(.*/)?templates/.*")).toList();
        final Set<String> definitions = analysis.available() ? analysis.definitions(new DefinitionFiles(
            repository, ref == null ? "" : ref, candidates)).stream().map(definition -> definition.origin().file())
            .collect(Collectors.toSet()) : Set.of();
        return proposal.propose(repository, ref, files, definitions);
    }
}
