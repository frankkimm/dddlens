package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import com.marcnuri.helm.DependencyCommand;
import com.marcnuri.helm.TemplateCommand;
import com.marcnuri.helm.jni.HelmLib;
import com.marcnuri.helm.jni.NativeLibrary;
import de.kimmlingen.dddlens.spi.deployment.ChartRequest;
import de.kimmlingen.dddlens.spi.deployment.DependencyBuild;
import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Renders with helm-java and fetches the dependencies of charts. Its native part is looked up only among the service providers of the class path; the
 * library's own fallback, which downloads it, is never used.
 */
class HelmLibrary {

    private HelmLib loaded;
    private boolean looked;

    /**
     * Tells whether the native part for this computer is on the class path.
     *
     * @return {@code true} if it can be loaded
     */
    synchronized boolean available() {
        if (!looked) {
            looked = true;
            try {
                final NativeLibrary library = NativeLibrary.serviceProviderLibrary(HelmLibrary.class
                    .getClassLoader());
                loaded = library == null ? null : library.load();
            } catch (final RuntimeException | LinkageError e) {
                loaded = null;
            }
        }
        return loaded != null;
    }

    /**
     * Renders a chart on a thread of its own within the time limit of the request.
     *
     * @param request the chart, values, name and namespace
     * @return the manifests or why there are none
     */
    RenderResult render(final ChartRequest request) {
        final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "dddlens-helm");
            thread.setDaemon(true);
            return thread;
        });
        try {
            final Future<String> rendered = executor.submit(() -> command(request).call());
            return RenderResult.rendered(rendered.get(request.timeout().toMillis(), TimeUnit.MILLISECONDS));
        } catch (final TimeoutException e) {
            return RenderResult.failed(RenderResult.Failure.TIMEOUT, "rendering took longer than "
                + request.timeout().toSeconds() + " s");
        } catch (final ExecutionException e) {
            final Throwable cause = e.getCause() == null ? e : e.getCause();
            return RenderResult.failed(RenderResult.Failure.FAILED, cause.getMessage() == null
                ? cause.getClass().getSimpleName() : cause.getMessage().strip());
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return RenderResult.failed(RenderResult.Failure.TIMEOUT, "interrupted");
        } finally {
            executor.shutdownNow();
        }
    }

    /**
     * Fetches the dependencies of a chart into its folder {@code charts/} on a thread of its own within the time
     * limit, with the configuration of Helm of the user.
     *
     * @param chart   the folder of the chart
     * @param timeout the time limit
     * @return whether the dependencies are in place, or why not
     */
    DependencyBuild buildDependencies(final Path chart, final Duration timeout) {
        final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "dddlens-helm-dependencies");
            thread.setDaemon(true);
            return thread;
        });
        try {
            executor.submit(() -> new DependencyCommand(loaded, chart).build().call())
                .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return DependencyBuild.built();
        } catch (final TimeoutException e) {
            return new DependencyBuild(DependencyBuild.Outcome.TIMEOUT, "fetching took longer than "
                + timeout.toSeconds() + " s");
        } catch (final ExecutionException e) {
            final Throwable cause = e.getCause() == null ? e : e.getCause();
            return DependencyBuild.failed(cause.getMessage() == null ? cause.getClass().getSimpleName()
                : cause.getMessage());
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return new DependencyBuild(DependencyBuild.Outcome.TIMEOUT, "interrupted");
        } finally {
            executor.shutdownNow();
        }
    }

    private TemplateCommand command(final ChartRequest request) {
        TemplateCommand command = new TemplateCommand(loaded, request.chart()).withName(request.release())
            .withNamespace(request.namespace());
        for (final Path values : request.values()) {
            command = command.withValuesFile(values);
        }
        return command;
    }

    /**
     * Names the platform as the artifacts of the native part do.
     *
     * @return e.g. {@code linux-amd64}
     */
    static String platform() {
        final String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        final String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        return (os.startsWith("windows") ? "windows" : os.startsWith("mac") ? "darwin" : "linux") + "-"
            + (arch.contains("aarch64") || arch.contains("arm64") ? "arm64" : "amd64");
    }
}
