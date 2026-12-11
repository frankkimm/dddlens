package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.diagrams.model.PageTexts;
import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramPagePort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImagesPagePort;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.diagram.PageSettings;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Puts together the diagram page of an application or of the system: one image of every diagram in the form chosen
 * for the page, sequence diagrams always from PlantUML. With HTML output there is also an images page for the
 * browser that shows the same images and switches to the images of the other text form.
 */
public class DiagramPageService {

    private static final List<String> DEFAULT_FORMATS = List.of("nomnoml", "plantuml", "html");

    private final DiagramPagePort port;

    private final ImagesPagePort imagesPort;

    /**
     * Creates the service without images page.
     *
     * @param port writes the page
     */
    public DiagramPageService(final DiagramPagePort port) {
        this(port, null);
    }

    /**
     * Creates the service.
     *
     * @param port       writes the page
     * @param imagesPort writes the images page for the browser; {@code null} for none
     */
    public DiagramPageService(final DiagramPagePort port, final ImagesPagePort imagesPort) {
        this.port = Objects.requireNonNull(port, "port");
        this.imagesPort = imagesPort;
    }

    /**
     * Returns the diagram page, if it is written at all.
     *
     * @param diagrams texts of the diagrams in the order of the page
     * @param formats  formats of the output, {@code null} for the default formats
     * @param page     settings of the page
     * @param images   paths of the images rendered in this run
     * @param title    title of the page
     * @param subtitle line below the title, empty for none
     * @param labels   labels in the language of the output
     * @return the page; empty if it is switched off or images are not rendered
     */
    public Optional<Document> page(final List<DiagramText> diagrams, final List<String> formats,
            final PageSettings page, final Set<String> images, final String title, final String subtitle,
            final Labels labels) {
        final List<String> written = formats == null ? DEFAULT_FORMATS : formats;
        if (!page.enabled() || !written.contains("svg") || diagrams.isEmpty()) {
            return Optional.empty();
        }
        final List<PageEntry> entries = diagrams.stream().map(diagram -> entry(diagram, written, page, images))
            .toList();
        return Optional.of(port.page(page.name(), title, subtitle, labels.get("page.missing"), entries));
    }

    /**
     * Returns the overview page for the browser, if images are rendered and HTML is written: the images of the
     * diagram page, each switchable to the image of the other text form when that was rendered as well, with links
     * to the texts and to the pages drawing the diagrams in the browser.
     *
     * @param diagrams texts of the diagrams in the order of the page
     * @param formats  formats of the output, {@code null} for the default formats
     * @param page     settings of the diagram page; its text form is shown first
     * @param images   paths of the images rendered in this run
     * @param title    title of the page
     * @param subtitle line below the title, empty for none
     * @param links    links shown below the title, text to relative path, in order
     * @param labels   labels in the language of the output
     * @return the page named {@value DiagramNaming#INDEX}; empty without port, HTML output or images
     */
    public Optional<Document> indexPage(final List<DiagramText> diagrams, final List<String> formats,
            final PageSettings page, final Set<String> images, final String title, final String subtitle,
            final Map<String, String> links, final Labels labels) {
        final List<String> written = formats == null ? DEFAULT_FORMATS : formats;
        if (imagesPort == null || !written.contains("html") || !written.contains("svg") || diagrams.isEmpty()) {
            return Optional.empty();
        }
        final List<PageEntry> entries = diagrams.stream()
            .map(diagram -> browserEntry(entry(diagram, written, page, images), diagram, written, page, images))
            .toList();
        return Optional.of(imagesPort.page(DiagramNaming.INDEX, title, subtitle, new PageTexts(
            labels.language(), labels.get("page.missing"), labels.get("page.rendering"),
            labels.get("page.interactive"), links), entries));
    }

    private static PageEntry entry(final DiagramText diagram, final List<String> formats, final PageSettings page,
            final Set<String> images) {
        // Sequence diagrams have no nomnoml text, their image always comes from PlantUML.
        final ImageSource source = diagram.nomnoml().isEmpty() ? ImageSource.PLANTUML : page.source();
        final String image = diagram.path(source.imageSuffix());
        final boolean plantUml = source == ImageSource.PLANTUML;
        final String text = formats.contains(source.fileName())
            ? diagram.path(plantUml ? ".puml" : ".nomnoml") : null;
        return new PageEntry(diagram.section(), diagram.title(), images.contains(image) ? image : null, text,
            label(source));
    }

    private static PageEntry browserEntry(final PageEntry entry, final DiagramText diagram,
            final List<String> formats, final PageSettings page, final Set<String> images) {
        if (diagram.nomnoml().isEmpty()) {
            return entry;
        }
        final ImageSource other = page.source() == ImageSource.PLANTUML ? ImageSource.NOMNOML : ImageSource.PLANTUML;
        final String image = diagram.path(other.imageSuffix());
        final boolean alternative = entry.image() != null && images.contains(image);
        return new PageEntry(entry.section(), entry.title(), entry.image(), entry.source(), entry.sourceLabel(),
            alternative ? image : null, alternative ? label(other) : null,
            formats.contains("html") ? diagram.path(".html") : null);
    }

    private static String label(final ImageSource source) {
        return source == ImageSource.PLANTUML ? "PlantUML" : "nomnoml";
    }
}
