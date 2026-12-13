package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.deployment.ChartRequest;
import de.kimmlingen.dddlens.spi.deployment.DependencyBuild;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Renders charts like {@code helm template} and, when asked, fetches their dependencies like {@code helm dependency
 * build}. Rendering: first with the library helm-java, if its native part for this computer
 * is on the class path, otherwise with an installed {@code helm} – the one named in the request or found on the
 * path. Never downloads anything: dependencies of a chart that are not in its folder {@code charts/} are left out
 * and named in the result. A folder without {@code Chart.yaml} holds plain manifests, as Argo CD reads a
 * source of kind directory: they are read as they are, each with the file it comes from.
 */
public final class HelmExtension implements DeploymentExtension {

    private final HelmLibrary library;
    private final HelmProcess process;

    /** Creates the extension with the library of the class path and the programs of this computer. */
    public HelmExtension() {
        this(new HelmLibrary(), new HelmProcess());
    }

    /**
     * Creates the extension with given ways of rendering.
     *
     * @param library the library
     * @param process the installed program
     */
    HelmExtension(final HelmLibrary library, final HelmProcess process) {
        this.library = library;
        this.process = process;
    }

    /** {@inheritDoc}. */
    @Override
    public Extension describe() {
        return Extension.builtIn("helm", ExtensionKind.DEPLOYMENT);
    }

    /** {@inheritDoc}. */
    @Override
    public RenderResult render(final ChartRequest request) {
        if (PlainManifests.applies(request.chart())) {
            return PlainManifests.read(request.chart());
        }
        final List<RenderResult.Dependency> missing = ChartDependencies.missing(request.chart());
        if (missing.isEmpty()) {
            return renderAsIs(request);
        }
        // Helm refuses a chart whose dependencies are not at hand: render a copy without them and name them
        Path folder = null;
        try {
            folder = Files.createTempDirectory("dddlens-chart");
            final Path copy = ChartDependencies.copyWithout(request.chart(), missing, folder);
            final RenderResult rendered = renderAsIs(new ChartRequest(copy, request.values(), request.release(),
                request.namespace(), request.timeout(), request.tool()));
            // a message of Helm names the chart, not the temporary copy
            return new RenderResult(rendered.manifests(), rendered.failure(), rendered.message()
                .replace(copy.toString(), request.chart().toString()), missing);
        } catch (final IOException | UncheckedIOException e) {
            return RenderResult.failed(RenderResult.Failure.FAILED, "the chart could not be copied without its "
                + "missing dependencies: " + e.getMessage()).withOmitted(missing);
        } finally {
            ChartDependencies.delete(folder);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public DependencyBuild buildDependencies(final Path chart, final Duration timeout) {
        if (PlainManifests.applies(chart) || ChartDependencies.missing(chart).isEmpty()) {
            return DependencyBuild.built();
        }
        if (library.available()) {
            return library.buildDependencies(chart, timeout);
        }
        return process.find().map(program -> process.buildDependencies(program, chart, timeout))
            .orElseGet(() -> new DependencyBuild(DependencyBuild.Outcome.NOT_AVAILABLE, "neither the native part of "
                + "helm-java for " + HelmLibrary.platform() + " nor a program helm is available"));
    }

    private RenderResult renderAsIs(final ChartRequest request) {
        if (request.tool() == null && library.available()) {
            return library.render(request);
        }
        final Optional<Path> program = request.tool() != null ? Optional.of(request.tool()) : process.find();
        if (program.isPresent()) {
            return process.render(program.get(), request);
        }
        return RenderResult.failed(RenderResult.Failure.NOT_AVAILABLE, "neither the native part of helm-java for "
            + HelmLibrary.platform() + " nor a program helm is available; install helm or add "
            + "com.marcnuri.helm-java:" + HelmLibrary.platform() + " to the local Maven repository");
    }
}
