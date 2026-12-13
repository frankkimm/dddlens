package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemDiagramPort;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes the component diagram, the context map and one diagram per contract channel of the system, each as
 * nomnoml, PlantUML and HTML page that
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
        return write(system, settings, SourceCopies.NONE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> write(final SystemModel system, final SystemSettings settings, final SourceCopies copies) {
        final SystemTexts texts = SystemTexts.of(settings);
        final SystemDiagrams diagrams = new SystemDiagrams(system, texts);
        final Path directory = settings.output();
        final List<Path> written = new ArrayList<>();
        // the boxes of the frontends lead to their overviews
        final Map<String, String> frontends = new LinkedHashMap<>();
        system.frontends().stream().filter(AnalysedFrontend::read).forEach(frontend -> frontends.put(frontend.name(),
            FrontendDiagrams.overviewName(frontend.name())));
        written.addAll(write(directory, COMPONENTS, diagrams.componentsNomnoml(), diagrams.componentsPlantUml(),
            texts.get("components"), texts, settings.formats(), frontends));
        written.addAll(write(directory, CONTEXT_MAP, diagrams.contextMapNomnoml(), diagrams.contextMapPlantUml(),
            texts.get("contextMap"), texts, settings.formats(), frontends));
        for (final FrontendDiagrams.Texts frontend : frontendDiagrams(system)) {
            written.addAll(write(directory, frontend.name(), frontend.nomnomlText(), frontend.plantUmlText(),
                frontend.title(), texts, settings.formats(), frontend.links()));
        }
        for (final FrontendDiagrams.Texts channel : new ContractChannelDiagrams(system, texts).diagrams()) {
            written.addAll(write(directory, channel.name(), channel.nomnomlText(), channel.plantUmlText(),
                channel.title(), texts, settings.formats(), channel.links()));
        }
        ProcessMapDiagram.of(system, texts).ifPresent(map -> written.addAll(write(directory, map.name(),
            map.nomnomlText(), map.plantUmlText(), map.title(), texts, settings.formats(), map.links())));
        for (final FrontendDiagrams.Texts tree : new DeploymentDiagrams(system, texts, copies).diagrams()) {
            written.addAll(write(directory, tree.name(), tree.nomnomlText(), tree.plantUmlText(), tree.title(),
                texts, settings.formats(), tree.links()));
        }
        // the diagram pages load their scripts from next to the overview page
        if (settings.formats() == null || settings.formats().contains("html")) {
            written.addAll(HtmlPages.writeAssets(directory));
        }
        return written.stream().sorted().toList();
    }

    /** The diagrams of the frontends: one overview per frontend, one diagram per route. */
    private static List<FrontendDiagrams.Texts> frontendDiagrams(final SystemModel system) {
        final FrontendDiagrams diagrams = new FrontendDiagrams();
        return system.frontends().stream().flatMap(frontend -> diagrams.diagrams(frontend).stream()).toList();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<DiagramText> texts(final SystemModel system, final SystemSettings settings) {
        return texts(system, settings, SourceCopies.NONE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<DiagramText> texts(final SystemModel system, final SystemSettings settings,
            final SourceCopies copies) {
        final SystemDiagrams diagrams = new SystemDiagrams(system, SystemTexts.of(settings));
        final List<DiagramText> all = new ArrayList<>(List.of(new DiagramText(COMPONENTS,
            SystemTexts.of(settings).get("components"), "", "", diagrams.componentsNomnoml(),
            diagrams.componentsPlantUml()), new DiagramText(CONTEXT_MAP, SystemTexts.of(settings).get("contextMap"),
                "", "", diagrams.contextMapNomnoml(), diagrams.contextMapPlantUml())));
        frontendDiagrams(system).forEach(frontend -> all.add(new DiagramText(frontend.name(), frontend.title(), "",
            "", frontend.nomnomlText(), frontend.plantUmlText())));
        new ContractChannelDiagrams(system, SystemTexts.of(settings)).diagrams().forEach(channel -> all.add(
            new DiagramText(channel.name(), channel.title(), "", "", channel.nomnomlText(), channel.plantUmlText())));
        ProcessMapDiagram.of(system, SystemTexts.of(settings)).ifPresent(map -> all.add(new DiagramText(map.name(),
            map.title(), "", "", map.nomnomlText(), map.plantUmlText())));
        new DeploymentDiagrams(system, SystemTexts.of(settings), copies).diagrams().forEach(tree -> all.add(
            new DiagramText(tree.name(), tree.title(), "", "", tree.nomnomlText(), tree.plantUmlText())));
        return all;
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

    /**
     * Writes a diagram in the formats asked for; the page links the PlantUML form, if written, and leads from the
     * boxes named in the links to the pages of other diagrams of the system, if written, or into the sources.
     */
    private static List<Path> write(final Path directory, final String name, final String nomnoml,
            final String plantUml, final String title, final SystemTexts texts, final List<String> formats,
            final Map<String, String> links) {
        final List<Path> written = new ArrayList<>();
        if (formats == null || formats.contains("nomnoml")) {
            written.add(text(directory.resolve(name + ".nomnoml"), nomnoml));
        }
        final boolean withPlantUml = formats == null || formats.contains("plantuml");
        if (withPlantUml) {
            written.add(text(directory.resolve(name + ".puml"), plantUml));
        }
        if (formats == null || formats.contains("html")) {
            final Map<String, String> pages = new LinkedHashMap<>();
            // a link into the sources is a whole address; others name the page of another diagram
            links.forEach((box, target) -> pages.put(box, target.contains(":/") ? target : target + ".html"));
            written.add(text(directory.resolve(name + ".html"), HtmlPages.page(nomnoml, title, "index.html",
                texts.get("back"), texts.get("loading"), texts.get("failed"), texts.language(),
                withPlantUml ? name + ".puml" : null, pages)));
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
