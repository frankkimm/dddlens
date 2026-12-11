package de.kimmlingen.dddlens.adapter.out.renderer.nomnoml;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;

/**
 * Renders nomnoml texts to SVG with the nomnoml library run by GraalJS. Text widths come from a fixed table of
 * nomnoml, so the images are the same on every system and equal those of {@code npx nomnoml}.
 */
public class NomnomlImageRenderAdapter implements ImageRenderPort {

    /** Version of nomnoml contained in this renderer. */
    static final String NOMNOML_VERSION = "1.7.0";

    private static final String GRAPHRE = "graphre-0.1.3.js";

    /**
     * {@inheritDoc}.
     */
    @Override
    public String name() {
        return "nomnoml";
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageSource source() {
        return ImageSource.NOMNOML;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<RenderedImage> render(final List<ImageRequest> requests, final ImageSettings settings) {
        final String version = settings.version("nomnoml");
        if (version != null && !NOMNOML_VERSION.equals(version)) {
            throw new IllegalStateException("this renderer contains nomnoml " + NOMNOML_VERSION + ", not " + version);
        }
        final List<RenderedImage> images = new ArrayList<>();
        final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "dddlens-nomnoml");
            thread.setDaemon(true);
            return thread;
        });
        // The context is used by one thread only: the one of the executor.
        final Context context = Context.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build();
        try {
            final Value nomnoml = executor.submit(() -> {
                context.eval(script(GRAPHRE));
                context.eval(script("nomnoml-" + NOMNOML_VERSION + ".js"));
                return context.getBindings("js").getMember("nomnoml");
            }).get();
            for (final ImageRequest request : requests) {
                images.add(render(executor, nomnoml, request, settings));
            }
        } catch (final ExecutionException e) {
            throw new IllegalStateException("nomnoml did not start: " + e.getCause(), e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        } finally {
            executor.shutdownNow();
            context.close(true);
        }
        return images;
    }

    private static RenderedImage render(final ExecutorService executor, final Value nomnoml,
            final ImageRequest request, final ImageSettings settings) {
        final Future<RenderedImage> result = executor.submit(() -> {
            try {
                final String svg = nomnoml.invokeMember("renderSvg", request.text()).asString();
                return RenderedImage.of(request.diagramId(), svg.replace("\r\n", "\n"));
            } catch (final PolyglotException e) {
                return RenderedImage.failed(request.diagramId(), "nomnoml cannot read the text: " + e.getMessage());
            }
        });
        try {
            return result.get(settings.timeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (final TimeoutException e) {
            result.cancel(true);
            return RenderedImage.failed(request.diagramId(), "time limit of " + settings.timeout().toSeconds()
                + " s exceeded");
        } catch (final ExecutionException e) {
            return RenderedImage.failed(request.diagramId(), String.valueOf(e.getCause()));
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return RenderedImage.failed(request.diagramId(), "interrupted");
        }
    }

    private static Source script(final String name) {
        try (InputStream in = NomnomlImageRenderAdapter.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing script " + name);
            }
            return Source.newBuilder("js", new String(in.readAllBytes(), StandardCharsets.UTF_8), name).build();
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
