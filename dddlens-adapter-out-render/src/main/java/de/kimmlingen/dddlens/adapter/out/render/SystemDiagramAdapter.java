package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.DiagramText;
import de.kimmlingen.dddlens.application.port.out.SystemDiagramPort;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Writes the component diagram and the context map of the system, each as nomnoml, PlantUML and HTML page that
 * renders the nomnoml text in the browser. All files use UTF-8 and line feeds.
 */
public class SystemDiagramAdapter implements SystemDiagramPort {

    /** Base name of the component diagram. */
    public static final String COMPONENTS = "system-components";

    /** Base name of the context map. */
    public static final String CONTEXT_MAP = "system-context-map";

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> write(final SystemModel system, final SystemSettings settings) {
        final SystemTexts texts = SystemTexts.of(settings);
        final SystemDiagrams diagrams = new SystemDiagrams(system, texts);
        final Path directory = settings.output();
        final List<Path> written = new ArrayList<>();
        written.addAll(write(directory, COMPONENTS, diagrams.componentsNomnoml(), diagrams.componentsPlantUml(),
            texts.get("components"), texts, settings.formats()));
        written.addAll(write(directory, CONTEXT_MAP, diagrams.contextMapNomnoml(), diagrams.contextMapPlantUml(),
            texts.get("contextMap"), texts, settings.formats()));
        return written.stream().sorted().toList();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<DiagramText> texts(final SystemModel system, final SystemSettings settings) {
        final SystemDiagrams diagrams = new SystemDiagrams(system, SystemTexts.of(settings));
        return List.of(new DiagramText(COMPONENTS, SystemTexts.of(settings).get("components"), "", "", diagrams.componentsNomnoml(), diagrams.componentsPlantUml()),
            new DiagramText(CONTEXT_MAP, SystemTexts.of(settings).get("contextMap"), "", "", diagrams.contextMapNomnoml(), diagrams.contextMapPlantUml()));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> writeImages(final List<Document> images, final Set<String> obsolete,
            final SystemSettings settings) {
        final List<Path> written = new ArrayList<>();
        images.forEach(image -> written.add(text(settings.output().resolve(image.fileName()), image.content())));
        for (final String name : obsolete) {
            try {
                Files.deleteIfExists(settings.output().resolve(name));
            } catch (final IOException e) {
                throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot delete " + name, e);
            }
        }
        return written;
    }

    private static List<Path> write(final Path directory, final String name, final String nomnoml,
            final String plantUml, final String title, final SystemTexts texts, final List<String> formats) {
        final List<Path> written = new ArrayList<>();
        if (formats == null || formats.contains("nomnoml")) {
            written.add(text(directory.resolve(name + ".nomnoml"), nomnoml));
        }
        if (formats == null || formats.contains("plantuml")) {
            written.add(text(directory.resolve(name + ".puml"), plantUml));
        }
        if (formats == null || formats.contains("html")) {
            written.add(text(directory.resolve(name + ".html"), HtmlPages.page(nomnoml, title, "index.html",
                texts.get("back"), texts.get("loading"), texts.get("failed"), texts.language())));
        }
        return written;
    }

    /**
     * Writes a text file with line feeds and a final line feed.
     *
     * @param file    the file
     * @param content its content
     * @return the file
     */
    static Path text(final Path file, final String content) {
        try {
            Files.createDirectories(file.getParent());
            final String normalized = content.replace("\r\n", "\n");
            Files.writeString(file, normalized.endsWith("\n") ? normalized : normalized + "\n",
                StandardCharsets.UTF_8);
            return file;
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + file, e);
        }
    }
}
