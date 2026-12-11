package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Renders the diagrams of a run to SVG images, once per selected text form: PlantUML images as
 * {@code <id>.plantuml.svg}, nomnoml images as {@code <id>.svg}. Sequence diagrams exist in PlantUML only.
 *
 * <p>
 * A renderer is provided on demand and kept for the following runs of the same dddlens. A renderer that cannot be
 * provided gives one finding, a diagram that cannot be rendered one finding of its own; all other outputs are written.
 * Images of switched-off forms and of failed diagrams are removed, so that no image of an earlier run stays behind.
 * </p>
 */
public class ImageRenderingService {

    /** Libraries of the renderers whose versions can be replaced, by name in the configuration. */
    private static final Map<String, String> LIBRARIES = Map.of(
        "plantuml", "net.sourceforge.plantuml:plantuml-mit",
        "graphviz", "org.mvnpm.at.viz-js:viz");

    /** Line appended to a nomnoml text for a white background, as the render scripts did. */
    static final String WHITE_NOMNOML = "\n#background: #ffffff\n";

    private final RendererProvisionPort provision;
    private final String version;
    private final Map<String, ImageRenderPort> renderers = new HashMap<>();

    /** Set while a run renders no images and keeps those of earlier runs. */
    private static final ScopedValue<Boolean> KEPT = ScopedValue.newInstance();

    /**
     * Images of a run: the files to write, the findings, the files to remove and, in a run without images, the
     * images of earlier runs that stay.
     *
     * @param images   image files, named by their path below the output directory
     * @param findings findings of rendering
     * @param obsolete paths of images below the output directory that must not stay
     * @param kept     paths of images below the output directory that are not rendered anew but stay as they are,
     *                 if an earlier run wrote them
     */
    public record ImageOutcome(List<Document> images, List<Finding> findings, Set<String> obsolete,
            Set<String> kept) {

        /**
         * Copies the collections.
         *
         * @param images   images
         * @param findings findings
         * @param obsolete files to remove
         * @param kept     files that stay
         */
        public ImageOutcome {
            images = List.copyOf(images);
            findings = List.copyOf(findings);
            obsolete = Set.copyOf(obsolete);
            kept = Set.copyOf(kept);
        }

        /**
         * Images of a run that renders all of them.
         *
         * @param images   images
         * @param findings findings
         * @param obsolete files to remove
         */
        public ImageOutcome(final List<Document> images, final List<Finding> findings, final Set<String> obsolete) {
            this(images, findings, obsolete, Set.of());
        }

        /**
         * Names the images a page or an export may show: the rendered ones and the kept ones that exist.
         *
         * @param directory the output directory the paths are below
         * @return paths below the output directory
         */
        public Set<String> shown(final Path directory) {
            final Set<String> shown = new TreeSet<>();
            images.forEach(image -> shown.add(image.fileName()));
            kept.stream().filter(name -> Files.isRegularFile(directory.resolve(name))).forEach(shown::add);
            return shown;
        }
    }

    /**
     * Runs work that renders no images: the images of earlier runs stay as they are and are shown where they exist.
     *
     * @param work the work
     * @param <T>  type of the result
     * @return the result of the work
     */
    public static <T> T withoutImages(final Supplier<T> work) {
        return ScopedValue.where(KEPT, Boolean.TRUE).call(work::get);
    }

    /**
     * Creates the service.
     *
     * @param provision provision of the renderers
     * @param version   version of dddlens, the version of the renderer artifacts
     */
    public ImageRenderingService(final RendererProvisionPort provision, final String version) {
        this.provision = Objects.requireNonNull(provision, "provision");
        this.version = Objects.requireNonNull(version, "version");
    }

    /**
     * Returns the version of dddlens whose renderers are used.
     *
     * @return the version, {@code null} if unknown
     */
    public String version() {
        return version;
    }

    /**
     * Renders the images of the diagrams of an application.
     *
     * @param diagrams completed diagrams
     * @param formats  formats of the output; images only with {@code svg}
     * @param settings settings of the images
     * @param folder   folder of a diagram below the output directory, empty for none
     * @return images, findings and files to remove
     */
    public ImageOutcome render(final List<Diagram> diagrams, final List<String> formats, final ImageSettings settings,
            final Function<Diagram, String> folder) {
        return renderTexts(diagrams.stream().map(diagram -> new DiagramText(diagram.spec().id(), diagram.spec().title(),
            null, folder.apply(diagram), diagram.sequence() == null ? diagram.nomnoml() : "", diagram.plantUml())).toList(), formats, settings);
    }

    /**
     * Renders the images of written diagram texts.
     *
     * @param diagrams texts of the diagrams
     * @param formats  formats of the output; images only with {@code svg}
     * @param settings settings of the images
     * @return images, findings and files to remove
     */
    public ImageOutcome renderTexts(final List<DiagramText> diagrams, final List<String> formats,
            final ImageSettings settings) {
        final List<Document> images = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();
        final Set<String> obsolete = new TreeSet<>();
        final Set<String> kept = new TreeSet<>();
        final boolean enabled = formats != null && formats.contains("svg");
        final boolean keep = KEPT.orElse(Boolean.FALSE);
        final Map<ImageSource, Map<String, DiagramText>> diagramsBySource = new LinkedHashMap<>();
        final Map<ImageSource, List<ImageRequest>> requestsBySource = new LinkedHashMap<>();
        for (final ImageSource source : ImageSource.values()) {
            final Map<String, DiagramText> byId = new LinkedHashMap<>();
            final List<ImageRequest> requests = new ArrayList<>();
            for (final DiagramText diagram : diagrams) {
                final String text = text(diagram, source, settings);
                if (text != null) {
                    byId.put(diagram.id(), diagram);
                    requests.add(new ImageRequest(diagram.id(), text));
                }
            }
            if (!enabled || !settings.renders(source) || requests.isEmpty()) {
                diagrams.forEach(diagram -> obsolete.add(path(diagram, source)));
            } else if (keep) {
                byId.values().forEach(diagram -> kept.add(path(diagram, source)));
            } else {
                diagramsBySource.put(source, byId);
                requestsBySource.put(source, requests);
            }
        }
        final int total = requestsBySource.values().stream().mapToInt(List::size).sum();
        int done = 0;
        for (final Map.Entry<ImageSource, List<ImageRequest>> entry : requestsBySource.entrySet()) {
            final ImageSource source = entry.getKey();
            final Map<String, DiagramText> byId = diagramsBySource.get(source);
            final List<RenderedImage> rendered;
            try {
                rendered = render(source, entry.getValue(), settings, byId, done, total);
            } catch (final DddlensException | IllegalStateException e) {
                findings.add(Finding.of(FindingCategory.IMAGE_NOT_RENDERED, null, "renderer " + name(source),
                    e.getMessage()));
                byId.values().forEach(diagram -> obsolete.add(path(diagram, source)));
                done += entry.getValue().size();
                continue;
            }
            done += entry.getValue().size();
            for (final RenderedImage image : rendered) {
                final DiagramText diagram = byId.get(image.diagramId());
                if (diagram == null) {
                    continue;
                }
                if (image.rendered()) {
                    images.add(new Document(path(diagram, source), image.svg()));
                } else {
                    findings.add(Finding.of(FindingCategory.IMAGE_NOT_RENDERED, null, image.diagramId(),
                        image.error()));
                    obsolete.add(path(diagram, source));
                }
            }
        }
        if (total > 0) {
            WorkProgress.current().worked(total, total, null);
        }
        images.forEach(image -> obsolete.remove(image.fileName()));
        obsolete.removeAll(kept);
        return new ImageOutcome(images, findings, obsolete, kept);
    }

    /**
     * Renders the images of one text form: all at once, or one after the other while somebody follows the progress,
     * which then hears of each image before it is rendered.
     */
    private List<RenderedImage> render(final ImageSource source, final List<ImageRequest> requests,
            final ImageSettings settings, final Map<String, DiagramText> byId, final int before, final int total) {
        final ImageRenderPort renderer = renderer(source, settings);
        if (!WorkProgress.listened()) {
            return renderer.render(requests, settings);
        }
        final WorkProgress progress = WorkProgress.current();
        final List<RenderedImage> rendered = new ArrayList<>();
        int done = before;
        for (final ImageRequest request : requests) {
            final DiagramText diagram = byId.get(request.diagramId());
            progress.worked(done, total, diagram == null || diagram.title() == null || diagram.title().isBlank()
                ? request.diagramId() : diagram.title());
            rendered.addAll(renderer.render(List.of(request), settings));
            done++;
        }
        return rendered;
    }

    /** Text of a diagram in a form, prepared for rendering; {@code null} if the diagram has no such text. */
    private static String text(final DiagramText diagram, final ImageSource source, final ImageSettings settings) {
        final String text = source == ImageSource.PLANTUML ? diagram.plantUml() : diagram.nomnoml();
        if (text.isEmpty()) {
            return null;
        }
        return source == ImageSource.NOMNOML && settings.background() == ImageBackground.WHITE
            ? text + WHITE_NOMNOML : text;
    }

    private ImageRenderPort renderer(final ImageSource source, final ImageSettings settings) {
        final List<String> managed = new ArrayList<>();
        settings.versions().forEach((library, libraryVersion) -> {
            // Both replaceable libraries belong to the PlantUML renderer; nomnoml comes inside its renderer.
            if (source == ImageSource.PLANTUML && LIBRARIES.containsKey(library)) {
                managed.add(LIBRARIES.get(library) + ":" + libraryVersion);
            }
        });
        final RendererCoordinates coordinates = new RendererCoordinates(name(source), version, managed);
        return renderers.computeIfAbsent(coordinates + " " + coordinates.managedVersions() + " " + settings.isolation(),
            key -> provision.provide(coordinates, settings));
    }

    private static String name(final ImageSource source) {
        return source.fileName();
    }

    private static String path(final DiagramText diagram, final ImageSource source) {
        return diagram.path(source.imageSuffix());
    }
}
