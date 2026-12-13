package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import de.kimmlingen.dddlens.application.workspace.model.DddlensHome;
import de.kimmlingen.dddlens.spi.deployment.ChartRequest;
import de.kimmlingen.dddlens.spi.deployment.DependencyBuild;
import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Renders with an installed {@code helm template} and fetches dependencies with {@code helm dependency build}.
 */
class HelmProcess {

    private final Map<String, String> environment;
    private final String os;

    /** Uses the environment of this process. */
    HelmProcess() {
        this(System.getenv(), System.getProperty("os.name", ""));
    }

    /**
     * Uses a given environment.
     *
     * @param environment the variables, of which {@code PATH} is searched
     * @param os          name of the operating system
     */
    HelmProcess(final Map<String, String> environment, final String os) {
        this.environment = environment;
        this.os = os.toLowerCase(Locale.ROOT);
    }

    /**
     * Looks for {@code helm} on the path.
     *
     * @return the program, if found
     */
    Optional<Path> find() {
        final String name = os.startsWith("windows") ? "helm.exe" : "helm";
        final String path = environment.getOrDefault("PATH", environment.getOrDefault("Path", ""));
        for (final String folder : path.split(File.pathSeparator)) {
            if (folder.isBlank()) {
                continue;
            }
            final Path candidate = Path.of(folder.strip()).resolve(name);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * Runs {@code helm template} within the time limit of the request.
     *
     * @param program the program
     * @param request the chart, values, name and namespace
     * @return the manifests or why there are none
     */
    RenderResult render(final Path program, final ChartRequest request) {
        final List<String> command = new ArrayList<>(List.of(program.toString(), "template", request.release(),
            request.chart().toString(), "--namespace", request.namespace()));
        request.values().forEach(values -> {
            command.add("--values");
            command.add(values.toString());
        });
        final Process process;
        try {
            process = new ProcessBuilder(command).start();
        } catch (final IOException e) {
            return RenderResult.failed(RenderResult.Failure.NOT_AVAILABLE, "cannot start " + program + ": "
                + e.getMessage());
        }
        final CompletableFuture<String> out = CompletableFuture.supplyAsync(() -> read(process.getInputStream()));
        final CompletableFuture<String> err = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
        try {
            if (!process.waitFor(request.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return RenderResult.failed(RenderResult.Failure.TIMEOUT, "rendering took longer than "
                    + request.timeout().toSeconds() + " s");
            }
            return process.exitValue() == 0 ? RenderResult.rendered(out.join())
                : RenderResult.failed(RenderResult.Failure.FAILED, err.join().strip());
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return RenderResult.failed(RenderResult.Failure.TIMEOUT, "interrupted");
        }
    }

    /**
     * Lets Helm keep its downloads in {@code cache/helm} of the central folder of dddlens, unless the environment
     * names a cache of Helm, so that charts fetched once are not fetched again after a restart.
     *
     * @param environment the environment of the process of Helm
     */
    static void cached(final Map<String, String> environment) {
        environment.putIfAbsent("HELM_CACHE_HOME", DddlensHome.current().cache("helm").toString());
    }

    /**
     * Runs {@code helm dependency build} within the time limit, with the configuration of Helm of the user.
     *
     * @param program the program
     * @param chart   the folder of the chart
     * @param timeout the time limit
     * @return whether the dependencies are in place, or why not
     */
    DependencyBuild buildDependencies(final Path program, final Path chart, final Duration timeout) {
        final Process process;
        try {
            final ProcessBuilder builder = new ProcessBuilder(program.toString(), "dependency", "build",
                chart.toString());
            cached(builder.environment());
            process = builder.start();
        } catch (final IOException e) {
            return new DependencyBuild(DependencyBuild.Outcome.NOT_AVAILABLE, "cannot start " + program + ": "
                + e.getMessage());
        }
        final CompletableFuture<String> out = CompletableFuture.supplyAsync(() -> read(process.getInputStream()));
        final CompletableFuture<String> err = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return new DependencyBuild(DependencyBuild.Outcome.TIMEOUT, "fetching took longer than "
                    + timeout.toSeconds() + " s");
            }
            out.join();
            return process.exitValue() == 0 ? DependencyBuild.built() : DependencyBuild.failed(err.join());
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new DependencyBuild(DependencyBuild.Outcome.TIMEOUT, "interrupted");
        }
    }

    private static String read(final InputStream stream) {
        try (stream) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException e) {
            return "";
        }
    }
}
