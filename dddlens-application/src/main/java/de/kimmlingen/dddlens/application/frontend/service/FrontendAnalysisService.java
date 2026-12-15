package de.kimmlingen.dddlens.application.frontend.service;

import de.kimmlingen.dddlens.application.frontend.port.out.ApiDescriptionPort;
import de.kimmlingen.dddlens.application.frontend.port.out.ApiTextPort;
import de.kimmlingen.dddlens.application.frontend.port.out.FrontendSourcePort;
import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.workspace.port.out.RepositoryCheckoutPort;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiMatchingService;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.GeneratedEndpoints;
import de.kimmlingen.dddlens.domain.api.SpecificationOwners;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.system.ApplicationInput;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.Frontend;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads the frontends of a workspace and matches their calls with the specifications and the endpoints of the
 * analysed applications: the readers of the languages read the project, the descriptions of interfaces are loaded
 * from files, artifacts or addresses, and the domain assigns them and matches.
 */
public class FrontendAnalysisService {

    private final List<FrontendSourcePort> readers;
    private final List<ApiDescriptionPort> descriptions;
    private final ApiTextPort texts;
    /** How long fetching the repository of a frontend may take. */
    private static final Duration FETCH_TIMEOUT = Duration.ofMinutes(10);

    private final ArtifactResolutionPort artifacts;
    private final RepositoryCheckoutPort checkouts;
    private final ApiMatchingService matching = new ApiMatchingService();

    /**
     * Creates the service.
     *
     * @param readers      the readers of frontend languages, asked in order
     * @param descriptions the readers of descriptions of interfaces, asked in order
     * @param texts        reads the texts of descriptions
     * @param artifacts    resolves artifacts with descriptions; may be {@code null}, then artifacts are a problem
     */
    public FrontendAnalysisService(final List<? extends FrontendSourcePort> readers,
            final List<? extends ApiDescriptionPort> descriptions, final ApiTextPort texts,
            final ArtifactResolutionPort artifacts) {
        this.readers = List.copyOf(Objects.requireNonNull(readers, "readers"));
        this.descriptions = List.copyOf(Objects.requireNonNull(descriptions, "descriptions"));
        this.texts = Objects.requireNonNull(texts, "texts");
        this.artifacts = artifacts;
        this.checkouts = null;
    }

    /**
     * Creates the service that also fetches frontends from their repositories.
     *
     * @param readers      the readers of frontend languages, asked in order
     * @param descriptions the readers of descriptions of interfaces, asked in order
     * @param texts        reads the texts of descriptions
     * @param artifacts    resolves artifacts with descriptions; may be {@code null}, then artifacts are a problem
     * @param checkouts    fetches a repository at a fixed state; may be {@code null}, then such frontends are a problem
     */
    public FrontendAnalysisService(final List<? extends FrontendSourcePort> readers,
            final List<? extends ApiDescriptionPort> descriptions, final ApiTextPort texts,
            final ArtifactResolutionPort artifacts, final RepositoryCheckoutPort checkouts) {
        this.readers = List.copyOf(Objects.requireNonNull(readers, "readers"));
        this.descriptions = List.copyOf(Objects.requireNonNull(descriptions, "descriptions"));
        this.texts = Objects.requireNonNull(texts, "texts");
        this.artifacts = artifacts;
        this.checkouts = checkouts;
    }

    /**
     * Reads and matches all frontends of a workspace.
     *
     * @param workspace  the workspace
     * @param inputs     the analysed applications
     * @param repository where artifacts are resolved
     * @return one entry per frontend, in the order of the workspace
     */
    public List<AnalysedFrontend> analyse(final Workspace workspace, final Collection<ApplicationInput> inputs,
            final RepositorySettings repository) {
        final Map<String, List<ApiEndpoint>> endpoints = new LinkedHashMap<>();
        inputs.forEach(input -> endpoints.put(input.name(), httpEndpoints(input)));
        final List<AnalysedFrontend> result = new ArrayList<>();
        for (final Frontend entry : workspace.frontends()) {
            if (entry.repository() == null) {
                result.add(analyse(workspace.directory(), entry, endpoints, repository));
                continue;
            }
            // a frontend from a repository is read in the copy of the fixed state, like an application
            try {
                if (checkouts == null) {
                    throw new IllegalStateException("repositories cannot be fetched in this run");
                }
                final CheckedOutRepository copy = checkouts.checkout(entry.repository(), workspace.checkouts(), true,
                    FETCH_TIMEOUT);
                result.add(analyse(workspace.directory(), entry.in(copy.directory().resolve(entry.directory())
                    .normalize()), endpoints, repository));
            } catch (final RuntimeException e) {
                result.add(new AnalysedFrontend(entry.name(), null, Map.of(), null, List.of("fetching "
                    + entry.repository().url() + " failed: " + e.getMessage())));
            }
        }
        return result;
    }

    /**
     * Reads and matches one frontend.
     *
     * @param base       the directory relative paths of descriptions are resolved against
     * @param entry      the frontend in the workspace
     * @param read       the endpoints per application as read from the code
     * @param repository where artifacts are resolved
     * @return the frontend with its match
     */
    public AnalysedFrontend analyse(final Path base, final Frontend entry,
            final Map<String, List<ApiEndpoint>> read, final RepositorySettings repository) {
        final List<String> problems = new ArrayList<>();
        final List<ApiSpecification> specifications = new ArrayList<>();
        for (final ApiSource source : entry.apis()) {
            specification(base, source, repository, problems).ifPresent(specifications::add);
        }
        // endpoints of interfaces generated by the build, read from the sources, get method and path from the specs
        final Map<String, List<ApiEndpoint>> endpoints = GeneratedEndpoints.complete(read, specifications);
        final Map<String, List<ApiSpecification>> owners = SpecificationOwners.assign(specifications, endpoints,
            entry.prefixes());
        final Optional<FrontendApplication> frontend = read(entry);
        if (frontend.isEmpty()) {
            problems.add("no reader knows the project in " + entry.directory());
            return new AnalysedFrontend(entry.name(), null, owners, null, problems);
        }
        return new AnalysedFrontend(entry.name(), frontend.get(), owners, matching.match(frontend.get(),
            entry.prefixes(), owners, endpoints), problems);
    }

    private Optional<FrontendApplication> read(final Frontend entry) {
        for (final FrontendSourcePort reader : readers) {
            final Optional<FrontendApplication> frontend = reader.read(entry.name(), entry.directory(),
                entry.httpWrappers());
            if (frontend.isPresent()) {
                return frontend;
            }
        }
        return Optional.empty();
    }

    /**
     * Reads the descriptions of interfaces the workspace lists for its applications, with the documents they refer
     * to. A description that cannot be read stands with a finding and without channels and operations.
     *
     * @param workspace  the workspace
     * @param repository where artifacts are resolved
     * @return the descriptions by application; applications without descriptions are left out
     */
    public Map<String, List<ApiSpecification>> contracts(final Workspace workspace,
            final RepositorySettings repository) {
        return contracts(workspace, repository, application -> workspace.contracts(application).apis());
    }

    /**
     * Reads the descriptions of HTTP operations the workspace lists as used by its applications
     * ({@code consumesApis}), with the documents they refer to. A description that cannot be read stands with a
     * finding and without operations.
     *
     * @param workspace  the workspace
     * @param repository where artifacts are resolved
     * @return the descriptions by application; applications without such descriptions are left out
     */
    public Map<String, List<ApiSpecification>> consumedContracts(final Workspace workspace,
            final RepositorySettings repository) {
        return contracts(workspace, repository, application -> workspace.contracts(application).consumesApis());
    }

    /**
     * Reads one description of interfaces named relative to a file, e.g. the definition of an interface entry of the
     * catalogue.
     *
     * @param base       the directory a relative location is resolved against
     * @param source     the description
     * @param repository where artifacts are resolved
     * @return the description; empty if it cannot be read
     */
    public Optional<ApiSpecification> description(final Path base, final ApiSource source,
            final RepositorySettings repository) {
        return specification(base, source, repository, new ArrayList<>());
    }

    /**
     * Reads a description of interfaces given as text, e.g. written into an entry of the catalogue.
     *
     * @param location where the text is written, as the description names its source
     * @param text     the description
     * @return the description; empty if no reader knows it
     */
    public Optional<ApiSpecification> description(final String location, final String text) {
        return read(new ApiSource(ApiSource.Kind.FILE, location), location, text);
    }

    private Map<String, List<ApiSpecification>> contracts(final Workspace workspace,
            final RepositorySettings repository, final java.util.function.Function<String, List<ApiSource>> sources) {
        final Map<String, List<ApiSpecification>> result = new LinkedHashMap<>();
        workspace.applications().forEach(application -> {
            final List<ApiSpecification> read = new ArrayList<>();
            for (final ApiSource source : sources.apply(application.name())) {
                final List<String> problems = new ArrayList<>();
                read.addAll(specifications(workspace.directory(), source, repository, problems));
                problems.forEach(problem -> read.add(new ApiSpecification(source.location(), source.location(),
                    null, null, null, List.of(Finding.of(FindingCategory.REFERENCE_UNRESOLVED, null,
                        workspace.file().getFileName().toString(), source.location(), problem)))));
            }
            if (!read.isEmpty()) {
                result.put(application.name(), read);
            }
        });
        return result;
    }

    private Optional<ApiSpecification> specification(final Path base, final ApiSource source,
            final RepositorySettings repository, final List<String> problems) {
        return specifications(base, source, repository, problems).stream().findFirst();
    }

    /**
     * Reads the descriptions of one source: a file or an address holds one, an artifact one per description entry.
     */
    private List<ApiSpecification> specifications(final Path base, final ApiSource source,
            final RepositorySettings repository, final List<String> problems) {
        final Map<String, Optional<String>> documents = new LinkedHashMap<>();
        switch (source.kind()) {
            case FILE -> {
                final Path file = base.resolve(source.location()).normalize();
                documents.put(file.toUri().toString(), texts.file(file));
            }
            case URL -> documents.put(source.location(), texts.address(source.location()));
            case ARTIFACT -> documents.putAll(archive(source.location(), repository, problems));
        }
        if (documents.isEmpty() || documents.values().stream().allMatch(Optional::isEmpty)) {
            problems.add("the description " + source.location() + " cannot be read");
            return List.of();
        }
        final List<ApiSpecification> result = new ArrayList<>();
        documents.forEach((location, text) -> text.ifPresent(content -> read(source, location, content)
            .ifPresentOrElse(result::add,
                () -> problems.add("no reader knows the description " + source.location()))));
        return result;
    }

    private Optional<ApiSpecification> read(final ApiSource source, final String location, final String text) {
        final ApiDescriptionPort.References references = new ApiDescriptionPort.References() {

            @Override
            public String location() {
                return location;
            }

            @Override
            public Optional<String> read(final String other) {
                return texts.location(other);
            }
        };
        for (final ApiDescriptionPort description : descriptions) {
            final Optional<ApiSpecification> specification = description.read(name(source.location()),
                source.location(), text, references);
            if (specification.isPresent()) {
                return specification;
            }
        }
        return Optional.empty();
    }

    /** The description entries of an artifact by their location; a reader without entries gives the first text. */
    private Map<String, Optional<String>> archive(final String coordinate, final RepositorySettings repository,
            final List<String> problems) {
        final Map<String, Optional<String>> result = new LinkedHashMap<>();
        if (artifacts == null) {
            return result;
        }
        try {
            final List<Path> entries = artifacts.resolve(List.of(ArtifactCoordinate.parse(coordinate)), List.of(),
                repository).analysisEntries();
            if (entries.isEmpty()) {
                return result;
            }
            final List<String> locations = texts.descriptions(entries.getFirst());
            if (locations.isEmpty()) {
                result.put(coordinate, texts.archive(entries.getFirst()));
            } else {
                locations.forEach(location -> result.put(location, texts.location(location)));
            }
            return result;
        } catch (final RuntimeException e) {
            problems.add("the artifact " + coordinate + " cannot be resolved: " + e.getMessage());
            return result;
        }
    }

    /** The HTTP endpoints an application offers; pages of a web user interface are left out. */
    private static List<ApiEndpoint> httpEndpoints(final ApplicationInput input) {
        final List<ApiEndpoint> result = new ArrayList<>();
        for (final OfferedInterface offered : input.offered()) {
            for (final Operation operation : offered.operations()) {
                if (operation.http() != null && !operation.http().page()) {
                    result.add(new ApiEndpoint(input.name(), operation.http().method(), operation.http().path(),
                        offered.adapter().qualifiedName(), operation.name(), offered.type().qualifiedName()));
                }
            }
        }
        return result;
    }

    /** A short name of a description: the file name without extension, or the artifact id. */
    private static String name(final String location) {
        final String[] coordinate = location.split(":");
        if (coordinate.length >= 3 && !location.contains("/")) {
            return coordinate[1];
        }
        final String file = location.substring(Math.max(location.lastIndexOf('/'), location.lastIndexOf('\\')) + 1);
        final int dot = file.lastIndexOf('.');
        return dot > 0 ? file.substring(0, dot) : file;
    }
}
