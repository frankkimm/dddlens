package de.kimmlingen.dddlens.adapter.out.maven.renderer;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageIsolation;
import de.kimmlingen.dddlens.domain.diagram.ImageLayout;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/**
 * Job of a renderer in a JVM of its own, exchanged through files in a folder: {@code job.properties} with the
 * renderer and the settings, {@code in-<n>.txt} with the texts, {@code out-<n>.svg} or {@code out-<n>.error} with the
 * results.
 *
 * @param renderer name of the renderer
 * @param requests texts to render
 * @param settings settings of the images
 */
record RendererJob(String renderer, List<ImageRequest> requests, ImageSettings settings) {

    private static final String JOB = "job.properties";

    private static final String VERSION = "version.";

    /** System property and key of the job with the path of the Graphviz program {@code dot}. */
    private static final String GRAPHVIZ_DOT = "dddlens.graphviz.dot";

    /**
     * Writes the job into a folder.
     *
     * @param folder the folder
     * @throws IOException if a file cannot be written
     */
    void write(final Path folder) throws IOException {
        final Properties properties = new Properties();
        properties.setProperty("renderer", renderer);
        properties.setProperty("count", String.valueOf(requests.size()));
        properties.setProperty("layout", settings.layout().name());
        properties.setProperty("background", settings.background().name());
        properties.setProperty("timeout", String.valueOf(settings.timeout().toMillis()));
        properties.setProperty("sources", String.join(",", settings.sources().stream().map(Enum::name).toList()));
        settings.versions().forEach((library, version) -> properties.setProperty(VERSION + library, version));
        // the program dot set for this computer, so that a renderer process started before a change uses the new one
        final String dot = System.getProperty(GRAPHVIZ_DOT);
        if (dot != null && !dot.isBlank()) {
            properties.setProperty(GRAPHVIZ_DOT, dot);
        }
        for (int i = 0; i < requests.size(); i++) {
            properties.setProperty("id." + i, requests.get(i).diagramId());
            Files.writeString(folder.resolve("in-" + i + ".txt"), requests.get(i).text(), StandardCharsets.UTF_8);
        }
        try (Writer out = Files.newBufferedWriter(folder.resolve(JOB), StandardCharsets.UTF_8)) {
            properties.store(out, null);
        }
    }

    /**
     * Reads a job from a folder.
     *
     * @param folder the folder
     * @return the job
     * @throws IOException if a file cannot be read
     */
    static RendererJob read(final Path folder) throws IOException {
        final Properties properties = new Properties();
        try (Reader in = Files.newBufferedReader(folder.resolve(JOB), StandardCharsets.UTF_8)) {
            properties.load(in);
        }
        final String dot = properties.getProperty(GRAPHVIZ_DOT);
        if (dot == null) {
            System.clearProperty(GRAPHVIZ_DOT);
        } else {
            System.setProperty(GRAPHVIZ_DOT, dot);
        }
        final List<ImageRequest> requests = new ArrayList<>();
        final int count = Integer.parseInt(properties.getProperty("count"));
        for (int i = 0; i < count; i++) {
            requests.add(new ImageRequest(properties.getProperty("id." + i),
                Files.readString(folder.resolve("in-" + i + ".txt"), StandardCharsets.UTF_8)));
        }
        final Set<ImageSource> sources = EnumSet.noneOf(ImageSource.class);
        for (final String source : properties.getProperty("sources", "").split(",")) {
            if (!source.isBlank()) {
                sources.add(ImageSource.valueOf(source));
            }
        }
        final TreeMap<String, String> versions = new TreeMap<>();
        properties.stringPropertyNames().stream().filter(key -> key.startsWith(VERSION))
            .forEach(key -> versions.put(key.substring(VERSION.length()), properties.getProperty(key)));
        return new RendererJob(properties.getProperty("renderer"), requests, new ImageSettings(sources,
            ImageLayout.valueOf(properties.getProperty("layout")),
            ImageBackground.valueOf(properties.getProperty("background")), versions,
            Duration.ofMillis(Long.parseLong(properties.getProperty("timeout"))), ImageIsolation.IN_PROCESS));
    }

    /**
     * Writes the results into the folder of the job.
     *
     * @param folder the folder
     * @param images results in the order of the requests
     * @throws IOException if a file cannot be written
     */
    static void writeResults(final Path folder, final List<RenderedImage> images) throws IOException {
        for (int i = 0; i < images.size(); i++) {
            final RenderedImage image = images.get(i);
            if (image.rendered()) {
                Files.writeString(folder.resolve("out-" + i + ".svg"), image.svg(), StandardCharsets.UTF_8);
            } else {
                Files.writeString(folder.resolve("out-" + i + ".error"), image.error(), StandardCharsets.UTF_8);
            }
        }
    }

    /**
     * Reads the results from the folder of the job; a request without result failed with the given reason.
     *
     * @param folder  the folder
     * @param missing reason for a request without result
     * @return one image per request
     * @throws IOException if a file cannot be read
     */
    List<RenderedImage> readResults(final Path folder, final String missing) throws IOException {
        final List<RenderedImage> images = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            final String id = requests.get(i).diagramId();
            final Path svg = folder.resolve("out-" + i + ".svg");
            final Path error = folder.resolve("out-" + i + ".error");
            if (Files.isRegularFile(svg)) {
                images.add(RenderedImage.of(id, Files.readString(svg, StandardCharsets.UTF_8)));
            } else if (Files.isRegularFile(error)) {
                images.add(RenderedImage.failed(id, Files.readString(error, StandardCharsets.UTF_8)));
            } else {
                images.add(RenderedImage.failed(id, missing));
            }
        }
        return images;
    }
}
