package de.kimmlingen.dddlens.adapter.out.renderer.plantuml;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageLayout;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.sourceforge.plantuml.FileFormat;
import net.sourceforge.plantuml.FileFormatOption;
import net.sourceforge.plantuml.SourceStringReader;
import net.sourceforge.plantuml.core.DiagramDescription;

/**
 * Renders PlantUML texts to SVG. The layout engine is Graphviz as WebAssembly (the same on every system), Smetana
 * (the Java port of Graphviz in PlantUML) or the Graphviz program installed on the machine. With WebAssembly a large
 * diagram is laid out by the installed Graphviz if there is one: WebAssembly runs without JIT in a plain JVM and takes
 * minutes there. Background and layout are
 * set only in the text that is rendered; the images carry neither their source nor the version of PlantUML. Texts are
 * measured with a font that comes with the renderer, so that the images are the same on every operating system.
 */
public class PlantUmlImageRenderAdapter implements ImageRenderPort {

    /** Value of {@code GRAPHVIZ_DOT} that makes PlantUML use {@link ch.braincell.viz.VizJS}. */
    static final String VIZJS = "vizjs";

    /**
     * {@inheritDoc}.
     */
    @Override
    public String name() {
        return "plantuml";
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageSource source() {
        return ImageSource.PLANTUML;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<RenderedImage> render(final List<ImageRequest> requests, final ImageSettings settings) {
        System.setProperty("java.awt.headless", "true");
        BundledFont.register();
        if (settings.layout() == ImageLayout.GRAPHVIZ_LOCAL) {
            final Path dot = LocalGraphviz.dot().orElseThrow(() -> new IllegalStateException(
                "layout graphviz-local needs the Graphviz program dot, on the path or where its installer puts it; "
                    + "use the layout graphviz, which needs no installation"));
            System.setProperty("GRAPHVIZ_DOT", dot.toString());
        }
        final List<RenderedImage> images = new ArrayList<>();
        final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "dddlens-plantuml");
            thread.setDaemon(true);
            return thread;
        });
        try {
            for (final ImageRequest request : requests) {
                if (settings.layout() == ImageLayout.GRAPHVIZ) {
                    // the engine is chosen per image: PlantUML reads it for every diagram
                    System.setProperty("GRAPHVIZ_DOT", engine(request.text(), LocalGraphviz.dot()));
                }
                images.add(render(executor, request, settings));
            }
        } finally {
            executor.shutdownNow();
        }
        return images;
    }

    private static RenderedImage render(final ExecutorService executor, final ImageRequest request,
            final ImageSettings settings) {
        final String text = prepare(request.text(), settings);
        final Future<RenderedImage> result = executor.submit(() -> {
            final ByteArrayOutputStream svg = new ByteArrayOutputStream();
            final DiagramDescription description = new SourceStringReader(text).outputImage(svg,
                new FileFormatOption(FileFormat.SVG));
            if (description == null || description.getDescription().contains("Error")) {
                return RenderedImage.failed(request.diagramId(), "PlantUML cannot read the text"
                    + (description == null ? "" : ": " + description.getDescription()));
            }
            return RenderedImage.of(request.diagramId(), SvgNormalizer.normalize(svg.toString(StandardCharsets.UTF_8)));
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

    /**
     * Inserts background and layout after the start of the diagram; the text file stays as it is.
     *
     * @param text     PlantUML text
     * @param settings settings of the image
     * @return the text to render
     */
    static String prepare(final String text, final ImageSettings settings) {
        final StringBuilder additions = new StringBuilder();
        additions.append("skinparam defaultFontName \"").append(BundledFont.NAME).append("\"\n");
        // The letter in the circle of a class is drawn as a path from a font of its own, monospaced by default.
        additions.append("skinparam circledCharacterFontName \"").append(BundledFont.NAME).append("\"\n");
        additions.append("skinparam backgroundColor ")
            .append(settings.background() == ImageBackground.WHITE ? "#FFFFFF" : "transparent").append('\n');
        if (settings.layout() == ImageLayout.SMETANA) {
            additions.append("!pragma layout smetana\n");
        }
        final int start = text.indexOf('\n', Math.max(0, text.indexOf("@start")));
        return start < 0 ? text : text.substring(0, start + 1) + additions + text.substring(start + 1);
    }

    /**
     * The layout engine for one image with the layout {@code graphviz}: WebAssembly, for a large diagram the installed
     * Graphviz if there is one.
     *
     * @param text the PlantUML text
     * @param dot  the installed Graphviz, if any
     * @return the value of {@code GRAPHVIZ_DOT}
     */
    static String engine(final String text, final Optional<Path> dot) {
        return LocalGraphviz.large(text) && dot.isPresent() ? dot.get().toString() : VIZJS;
    }
}
