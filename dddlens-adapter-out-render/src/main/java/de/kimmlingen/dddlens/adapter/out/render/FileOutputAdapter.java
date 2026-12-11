package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.OutputPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.output.Document;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Writes diagrams (nomnoml, PlantUML, HTML), the overview page and further documents such as the assignment
 * report, and removes obsolete files. All files use UTF-8 and line feeds; the overview lists the diagrams by section
 * in rendering order.
 */
public class FileOutputAdapter implements OutputPort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> write(final Path directory, final List<Diagram> diagrams, final List<Document> documents,
            final Set<String> obsoleteFiles, final RenderingEnvironment environment) {
        final DddlensConfiguration.OutputConfig output = environment.configuration().output();
        final DiagramNaming naming = DiagramNaming.of(output);
        final Labels labels = Labels.of(output.language());
        final List<String> formats = output.formats();
        final List<Path> written = new ArrayList<>();
        final Map<String, List<Map.Entry<String, String>>> sections = new LinkedHashMap<>();
        final Set<String> documentNames = documents.stream().map(Document::fileName).collect(Collectors.toSet());
        for (final Diagram diagram : diagrams) {
            final String folder = naming.folder(diagram.spec().kind());
            final Path dir = directory.resolve(folder);
            final String id = diagram.spec().id();
            if (formats.contains("nomnoml") && !diagram.nomnoml().isEmpty()) {
                written.add(write(dir.resolve(id + ".nomnoml"), diagram.nomnoml()));
            }
            if (formats.contains("plantuml") && !diagram.plantUml().isEmpty()) {
                written.add(write(dir.resolve(id + ".puml"), diagram.plantUml()));
            }
            // Without a page drawing it (sequence diagrams) the overview links the image, if there is one.
            final String image = folder + "/" + id + ".plantuml.svg";
            String link = documentNames.contains(image) ? image : folder + "/" + id + ".puml";
            if (formats.contains("html") && !diagram.nomnoml().isEmpty()) {
                written.add(write(dir.resolve(id + ".html"), page(diagram, diagrams, output, labels)));
                link = folder + "/" + id + ".html";
            }
            sections.computeIfAbsent(labels.get(DiagramNaming.sectionKey(diagram.spec().kind())), key -> new ArrayList<>())
                .add(Map.entry(link, diagram.spec().title()));
        }
        // An overview with the images comes as document; otherwise the overview lists the diagrams.
        if (formats.contains("html") && !diagrams.isEmpty() && !documentNames.contains(DiagramNaming.INDEX)) {
            final String title = output.title().isEmpty() ? "dddlens" : output.title();
            written.add(write(directory.resolve(DiagramNaming.INDEX), HtmlPages.index(title, sections,
                output.language(), documentNames.contains(output.page().name()) ? output.page().name() : null,
                labels.get("index.images"))));
        }
        for (final Document document : documents) {
            written.add(write(directory.resolve(document.fileName()), document.content()));
            if (formats.contains("html") && document.fileName().equals(naming.reportFile())
                && !naming.reportPageFile().equals(document.fileName())) {
                written.add(write(directory.resolve(naming.reportPageFile()), MarkdownHtml.page(document.content(),
                    output.language(), labels.get("index.back"))));
            }
        }
        obsoleteFiles.forEach(name -> delete(directory.resolve(name)));
        return written.stream().sorted().toList();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> writeDiagrams(final Path directory, final List<Diagram> diagrams,
            final RenderingEnvironment environment) {
        final DddlensConfiguration.OutputConfig output = environment.configuration().output();
        final DiagramNaming naming = DiagramNaming.of(output);
        final Labels labels = Labels.of(output.language());
        final List<String> formats = output.formats();
        final List<Path> written = new ArrayList<>();
        for (final Diagram diagram : diagrams) {
            final Path dir = directory.resolve(naming.folder(diagram.spec().kind()));
            final String id = diagram.spec().id();
            if (formats.contains("nomnoml") && !diagram.nomnoml().isEmpty()) {
                written.add(write(dir.resolve(id + ".nomnoml"), diagram.nomnoml()));
            }
            if (formats.contains("plantuml") && !diagram.plantUml().isEmpty()) {
                written.add(write(dir.resolve(id + ".puml"), diagram.plantUml()));
            }
            if (formats.contains("html") && !diagram.nomnoml().isEmpty()) {
                written.add(write(dir.resolve(id + ".html"), page(diagram, diagrams, output, labels)));
            }
        }
        return written.stream().sorted().toList();
    }

    /**
     * The page drawing a diagram; the overview of the areas leads from each box to the page of its area and links
     * its PlantUML form.
     */
    private static String page(final Diagram diagram, final List<Diagram> diagrams,
            final DddlensConfiguration.OutputConfig output, final Labels labels) {
        final Map<String, String> links = new LinkedHashMap<>();
        if (diagram.spec().kind() == DiagramKind.DOMAIN_AREAS) {
            diagrams.stream().filter(other -> other.spec().kind() == DiagramKind.DOMAIN_AREA)
                .forEach(area -> links.put(area.spec().id().substring(area.spec().id().indexOf('-') + 1),
                    area.spec().id() + ".html"));
        }
        return HtmlPages.page(diagram.nomnoml(), output.titleOf(diagram.spec().title()), "../index.html",
            labels.get("index.back"), labels.get("index.loading"), labels.get("index.failed"), output.language(),
            links.isEmpty() ? null : diagram.spec().id() + ".puml", links);
    }

    private static void delete(final Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot delete " + file, e);
        }
    }

    private static Path write(final Path file, final String content) {
        try {
            Files.createDirectories(file.getParent());
            final String normalized = content.replace("\r\n", "\n");
            TextFiles.write(file, normalized.endsWith("\n") ? normalized : normalized + "\n");
            return file;
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + file, e);
        }
    }
}
