package de.kimmlingen.dddlens.adapter.out.yaml.deployment;

import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentAnalysisPort;
import de.kimmlingen.dddlens.domain.deployment.ChartRequest;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.RenderResult;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.spi.deployment.ConceptFact;
import de.kimmlingen.dddlens.spi.deployment.DefinitionFact;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import de.kimmlingen.dddlens.spi.deployment.DeploymentFiles;
import de.kimmlingen.dddlens.spi.deployment.IconFact;
import de.kimmlingen.dddlens.spi.deployment.ResourceDocument;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Understands deliveries with the extensions for deliveries of the run, in the order of their identifiers: the first
 * extension that reads, renders or interprets something wins.
 */
public final class DeploymentExtensionsAdapter implements DeploymentAnalysisPort {

    private final List<DeploymentExtension> extensions;
    private final String unavailable;
    private final ManifestDocuments manifests = new ManifestDocuments();

    /**
     * Creates the adapter.
     *
     * @param extensions the extensions for deliveries
     */
    public DeploymentExtensionsAdapter(final List<DeploymentExtension> extensions) {
        this(extensions, "");
    }

    /**
     * Creates the adapter with the reason why the module with the extensions for deliveries could not be loaded.
     *
     * @param extensions  the extensions for deliveries
     * @param unavailable why the module could not be loaded; empty or {@code null} if it was loaded or not needed
     */
    public DeploymentExtensionsAdapter(final List<DeploymentExtension> extensions, final String unavailable) {
        this.extensions = extensions.stream().sorted(Comparator.comparing(extension -> extension
            .describe().id())).toList();
        this.unavailable = unavailable == null ? "" : unavailable;
    }

    /** {@inheritDoc}. */
    @Override
    public boolean available() {
        return !extensions.isEmpty();
    }

    /** {@inheritDoc}. */
    @Override
    public String unavailable() {
        return extensions.isEmpty() ? unavailable : "";
    }

    /** {@inheritDoc}. */
    @Override
    public List<DeliveryDefinition> definitions(final DefinitionFiles files) {
        final DeploymentFiles input = new DeploymentFiles(files.repository(), files.ref(), files.files().stream()
            .map(file -> new DeploymentFiles.File(file.path(), file.text())).toList());
        final List<DeliveryDefinition> result = new ArrayList<>();
        for (final DeploymentExtension extension : extensions) {
            for (final DefinitionFact fact : within(extension, () -> extension.definitions(input))) {
                result.add(new DeliveryDefinition(fact.name(), fact.kind(), fact.sources(), fact.namespace(),
                    fact.cluster(), fact.releaseName(), new DeliveryDefinition.Origin(files.repository(),
                        files.ref(), fact.file(), fact.line()), null));
            }
        }
        return result;
    }

    /** {@inheritDoc}. */
    @Override
    public RenderResult render(final ChartRequest request) {
        final de.kimmlingen.dddlens.spi.deployment.ChartRequest input = new de.kimmlingen.dddlens.spi.deployment
            .ChartRequest(request.chart(), request.values(), request.release(), request.namespace(),
                request.timeout(), request.tool());
        de.kimmlingen.dddlens.spi.deployment.RenderResult last = de.kimmlingen.dddlens.spi.deployment.RenderResult
            .NOT_AVAILABLE;
        for (final DeploymentExtension extension : extensions) {
            final de.kimmlingen.dddlens.spi.deployment.RenderResult rendered = within(extension,
                () -> extension.render(input));
            if (rendered.successful()) {
                return RenderResult.rendered(resources(rendered.manifests())).withOmitted(omitted(rendered));
            }
            if (rendered.failure() != de.kimmlingen.dddlens.spi.deployment.RenderResult.Failure.NOT_AVAILABLE
                || last.message().isEmpty()) {
                last = rendered;
            }
            if (rendered.failure() != de.kimmlingen.dddlens.spi.deployment.RenderResult.Failure.NOT_AVAILABLE) {
                break;
            }
        }
        return RenderResult.failed(RenderResult.Failure.valueOf(last.failure().name()), last.message().isBlank()
            && last.failure() == de.kimmlingen.dddlens.spi.deployment.RenderResult.Failure.NOT_AVAILABLE
                ? "no tool to render charts is available on this computer" : last.message()).withOmitted(omitted(last));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public DependencyBuild buildDependencies(final Path chart, final Duration timeout) {
        de.kimmlingen.dddlens.spi.deployment.DependencyBuild last = de.kimmlingen.dddlens.spi.deployment
            .DependencyBuild.NOT_AVAILABLE;
        for (final DeploymentExtension extension : extensions) {
            last = within(extension, () -> extension.buildDependencies(chart, timeout));
            if (last.outcome() != de.kimmlingen.dddlens.spi.deployment.DependencyBuild.Outcome.NOT_AVAILABLE) {
                break;
            }
        }
        return new DependencyBuild(DependencyBuild.Outcome.valueOf(last.outcome().name()), last.message());
    }

    /** The dependencies an extension left out, as the domain names them. */
    private static List<RenderResult.Dependency> omitted(
            final de.kimmlingen.dddlens.spi.deployment.RenderResult result) {
        return result.omitted().stream().map(dependency -> new RenderResult.Dependency(dependency.name(),
            dependency.version(), dependency.repository())).toList();
    }

    /** {@inheritDoc}. */
    @Override
    public Map<String, ResourceIcon> icons() {
        final Map<String, ResourceIcon> result = new TreeMap<>();
        for (final DeploymentExtension extension : extensions) {
            for (final IconFact icon : within(extension, extension::icons)) {
                result.putIfAbsent(icon.kind(), new ResourceIcon(icon.kind(), icon.origin(), icon.svg(),
                    icon.svgSmall(), icon.sprite()));
            }
        }
        return result;
    }

    private List<Resource> resources(final String text) {
        final List<Resource> result = new ArrayList<>();
        for (final ManifestDocuments.Document document : manifests.read(text)) {
            final Object kind = document.content().get("kind");
            if (!(kind instanceof String name) || name.isBlank()) {
                continue;
            }
            final ResourceDocument resource = new ResourceDocument(text(document.content().get("apiVersion")), name,
                text(ResourceDocument.at(document.content(), "metadata", "name")),
                text(ResourceDocument.at(document.content(), "metadata", "namespace")), document.content(),
                document.template());
            final Optional<ConceptFact> concept = interpret(resource);
            final Map<String, String> labels = new LinkedHashMap<>();
            if (ResourceDocument.at(document.content(), "metadata", "labels") instanceof Map<?, ?> map) {
                map.forEach((key, value) -> labels.put(String.valueOf(key), String.valueOf(value)));
            }
            result.add(new Resource(name, resource.apiGroup(), resource.name(), resource.namespace(), labels,
                concept.map(ConceptFact::references).orElse(List.of()), document.template(),
                concept.map(ConceptFact::concept).orElse(null), null, 0, manifests.masked(document)));
        }
        return result;
    }

    private Optional<ConceptFact> interpret(final ResourceDocument document) {
        for (final DeploymentExtension extension : extensions) {
            final Optional<ConceptFact> concept = within(extension, () -> extension.interpret(document));
            if (concept.isPresent()) {
                return concept;
            }
        }
        return Optional.empty();
    }

    /**
     * Calls an extension with its own class loader as the context class loader, so that libraries it brings, which
     * look up their parts that way, find them also when the extension was loaded on demand.
     */
    private static <T> T within(final DeploymentExtension extension, final Supplier<T> call) {
        final Thread thread = Thread.currentThread();
        final ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(extension.getClass().getClassLoader());
        try {
            return call.get();
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static String text(final Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
