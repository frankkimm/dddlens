package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramFiles;
import de.kimmlingen.dddlens.application.diagrams.port.out.DocumentationPagePort;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageContext;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageOutputPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageSources;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageWriteResult;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.documentation.ApplicationPageAssembler;
import de.kimmlingen.dddlens.domain.documentation.Block;
import de.kimmlingen.dddlens.domain.documentation.Cell;
import de.kimmlingen.dddlens.domain.documentation.ApplicationPageInput;
import de.kimmlingen.dddlens.domain.documentation.DocumentationFormat;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.documentation.EmbedMode;
import de.kimmlingen.dddlens.domain.documentation.Page;
import de.kimmlingen.dddlens.domain.documentation.PageHeader;
import de.kimmlingen.dddlens.domain.documentation.ProcessSection;
import de.kimmlingen.dddlens.domain.documentation.Section;
import de.kimmlingen.dddlens.domain.documentation.UnusedInterface;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * Writes the documentation pages of a run: builds them from the model, renders them in the set format with the
 * diagrams of the run and writes them into the target folder without touching foreign files.
 */
public class DocumentationPagesService {

    /** Identifier of the overview page of the system on the architecture page in the output folder. */
    public static final String SYSTEM_PAGE = "system";

    private final List<DocumentationPagePort> formats;

    private final PageOutputPort output;

    private final ApplicationPageAssembler applications = new ApplicationPageAssembler();

    private BiFunction<Path, String, Optional<Path>> sourceFiles = (directory, type) -> Optional.empty();

    /**
     * Creates the service.
     *
     * @param formats the formats, one port per format
     * @param output  writes into the target folder
     */
    public DocumentationPagesService(final List<DocumentationPagePort> formats, final PageOutputPort output) {
        this.formats = List.copyOf(formats);
        this.output = Objects.requireNonNull(output, "output");
    }

    /**
     * Sets how the source file of a type is found in a project folder, for links from the pages to the code.
     *
     * @param finder takes the project folder and a qualified name and finds the file
     * @return this service
     */
    public DocumentationPagesService withSourceFiles(final BiFunction<Path, String, Optional<Path>> finder) {
        this.sourceFiles = Objects.requireNonNull(finder, "finder");
        return this;
    }

    /**
     * Collects where the links of a page into the sources lead: the repository, commit and folder of the project, and
     * the files of the types the page links to.
     *
     * @param page       the page
     * @param provenance the origin of the documented project; {@code null} if unknown
     * @return the sources; {@link PageSources#NONE} without a known origin
     */
    public PageSources sources(final Page page, final Provenance provenance) {
        if (provenance == null || provenance.sourceDirectory() == null && provenance.sourceRepository() == null) {
            return PageSources.NONE;
        }
        final Map<String, Path> types = new LinkedHashMap<>();
        if (provenance.sourceDirectory() != null) {
            for (final String link : links(page)) {
                SourceRef.parse(link).filter(place -> place.kind() == SourceRef.Kind.TYPE)
                    .map(place -> PageSources.outermost(place.path())).filter(name -> !types.containsKey(name))
                    .ifPresent(name -> sourceFiles.apply(provenance.sourceDirectory(), name).ifPresent(file -> types
                        .put(name, file.toAbsolutePath().normalize())));
            }
        }
        return new PageSources(provenance.sourceRepository(), provenance.revisionCommit(),
            provenance.sourceDirectory(), types);
    }

    /** All links of the cells of a page. */
    private static List<String> links(final Page page) {
        final List<String> links = new ArrayList<>();
        final Deque<Section> open = new ArrayDeque<>(page.sections());
        while (!open.isEmpty()) {
            final Section section = open.pop();
            open.addAll(section.subsections());
            final List<Block> blocks = new ArrayList<>();
            section.blocks().forEach(block -> blocks.addAll(block instanceof Block.Group group ? group.blocks()
                : List.of(block)));
            for (final Block block : blocks) {
                final List<Cell> cells = switch (block) {
                    case Block.Table table -> table.rows().stream().flatMap(List::stream).toList();
                    case Block.Steps steps -> steps.steps().stream().flatMap(List::stream).toList();
                    case Block.BulletList list -> list.items();
                    default -> List.of();
                };
                cells.stream().map(Cell::link).filter(Objects::nonNull).forEach(links::add);
            }
        }
        return links;
    }

    /**
     * Builds the architecture page of an application.
     *
     * @param model      the model with its configuration
     * @param generated  what the run of the application wrote
     * @param provenance name and version of the application and of dddlens
     * @param unused     interfaces without a known consumer; {@code null} outside of a workspace
     * @param settings   the settings of the pages
     * @return the page
     */
    public Page applicationPage(final BuiltModel model, final GeneratedOutput generated, final Provenance provenance,
            final List<UnusedInterface> unused, final DocumentationSettings settings) {
        return applicationPage(model, generated, provenance, unused, settings, null);
    }

    /**
     * Builds the architecture page of an application that belongs to a system with an overview page.
     *
     * @param model      the model with its configuration
     * @param generated  what the run of the application wrote
     * @param provenance name and version of the application and of dddlens
     * @param unused     interfaces without a known consumer; {@code null} outside of a workspace
     * @param settings   the settings of the pages
     * @param systemPage identifier of the overview page of the system; {@code null} when none was written
     * @return the page
     */
    public Page applicationPage(final BuiltModel model, final GeneratedOutput generated, final Provenance provenance,
            final List<UnusedInterface> unused, final DocumentationSettings settings, final String systemPage) {
        final DddlensConfiguration configuration = model.configuration();
        final String name = provenance.applicationName() != null ? provenance.applicationName()
            : !configuration.output().title().isEmpty() ? configuration.output().title() : "application";
        final PageHeader header = new PageHeader(name, provenance.applicationVersion(), null,
            provenance.dddlensVersion());
        final List<UseCaseView> views = configuration.diagrams().useCases().enabled() ? generated.useCaseViews()
            : null;
        return applications.assemble(new ApplicationPageInput(model.model().withFindings(generated.findings()),
            header, configuration.basePackage(), generated.diagrams(), views, unused, settings.sections(),
            views == null ? null : RenderingEnvironment.handovers(configuration, views, model.model()).paths())
                .withSystemPage(systemPage));
    }

    /**
     * Renders a page in the set format, with links to the diagrams of a run relative to the target folder.
     *
     * @param page            the page
     * @param settings        the settings of the pages
     * @param outputLanguage  language of the other outputs, used when the pages set none
     * @param target          the target folder
     * @param outputDirectory the output folder of the run that wrote the diagrams; {@code null} without diagrams
     * @param generated       what that run wrote; {@code null} without diagrams
     * @param naming          the file names of that run; {@code null} without diagrams
     * @param pageLinks       relative paths of other pages by their identifier
     * @return the file
     */
    public Document render(final Page page, final DocumentationSettings settings, final String outputLanguage,
            final Path target, final Path outputDirectory, final GeneratedOutput generated,
            final DiagramNaming naming, final Map<String, String> pageLinks) {
        return render(page, settings, outputLanguage, target, outputDirectory, generated, naming, pageLinks,
            Map.of(), PageSources.NONE);
    }

    /**
     * Renders a page in the set format, with links to the diagrams of a run relative to the target folder and links
     * into the sources.
     *
     * @param page            the page
     * @param settings        the settings of the pages
     * @param outputLanguage  language of the other outputs, used when the pages set none
     * @param target          the target folder
     * @param outputDirectory the output folder of the run that wrote the diagrams; {@code null} without diagrams
     * @param generated       what that run wrote; {@code null} without diagrams
     * @param naming          the file names of that run; {@code null} without diagrams
     * @param pageLinks       relative paths of other pages by their identifier
     * @param sources         where links into the sources lead
     * @return the file
     */
    public Document render(final Page page, final DocumentationSettings settings, final String outputLanguage,
            final Path target, final Path outputDirectory, final GeneratedOutput generated,
            final DiagramNaming naming, final Map<String, String> pageLinks, final PageSources sources) {
        return render(page, settings, outputLanguage, target, outputDirectory, generated, naming, pageLinks,
            Map.of(), sources);
    }

    /**
     * Renders a page as {@link #render(Page, DocumentationSettings, String, Path, Path, GeneratedOutput, DiagramNaming,
     * Map)} does, with further diagrams, e.g. of the system, that links of the page may name.
     *
     * @param page            the page
     * @param settings        the settings of the pages
     * @param outputLanguage  language of the other outputs, used when the pages set none
     * @param target          the target folder
     * @param outputDirectory the output folder of the run that wrote the diagrams; {@code null} without diagrams
     * @param generated       what that run wrote; {@code null} without diagrams
     * @param naming          the file names of that run; {@code null} without diagrams
     * @param pageLinks       relative paths of other pages by their identifier
     * @param more            further diagrams by their identifier
     * @return the file
     */
    public Document render(final Page page, final DocumentationSettings settings, final String outputLanguage,
            final Path target, final Path outputDirectory, final GeneratedOutput generated,
            final DiagramNaming naming, final Map<String, String> pageLinks, final Map<String, DiagramFiles> more) {
        return render(page, settings, outputLanguage, target, outputDirectory, generated, naming, pageLinks, more,
            PageSources.NONE);
    }

    /**
     * Renders a page as {@link #render(Page, DocumentationSettings, String, Path, Path, GeneratedOutput, DiagramNaming,
     * Map, Map)} does, with the places the links into the sources lead to.
     *
     * @param page            the page
     * @param settings        the settings of the pages
     * @param outputLanguage  language of the other outputs, used when the pages set none
     * @param target          the target folder
     * @param outputDirectory the output folder of the run that wrote the diagrams; {@code null} without diagrams
     * @param generated       what that run wrote; {@code null} without diagrams
     * @param naming          the file names of that run; {@code null} without diagrams
     * @param pageLinks       relative paths of other pages by their identifier
     * @param more            further diagrams by their identifier
     * @param sources         where the links into the sources lead
     * @return the file
     */
    public Document render(final Page page, final DocumentationSettings settings, final String outputLanguage,
            final Path target, final Path outputDirectory, final GeneratedOutput generated,
            final DiagramNaming naming, final Map<String, String> pageLinks, final Map<String, DiagramFiles> more,
            final PageSources sources) {
        final Map<String, DiagramFiles> diagrams = new LinkedHashMap<>();
        if (generated != null) {
            final Set<String> written = new HashSet<>();
            generated.files().forEach(file -> written.add(file.toAbsolutePath().normalize().toString()));
            for (final DiagramSpec spec : generated.diagrams()) {
                final Path base = outputDirectory.resolve(naming.folder(spec.kind())).resolve(spec.id());
                diagrams.put(spec.kind().name() + ":" + spec.id(), new DiagramFiles(null,
                    first(target, written, base, ".plantuml.svg", ".nomnoml.svg"), first(target, written, base,
                        ".html"), first(target, written, base, ".puml", ".nomnoml")));
            }
            diagrams.putAll(processDrawings(target, outputDirectory, generated));
        }
        more.forEach(diagrams::putIfAbsent);
        return port(settings.format()).render(page, new PageContext(settings.languageOr(outputLanguage),
            settings.headingLevel(), settings.embed(), diagrams, pageLinks, sources));
    }

    /**
     * Renders the architecture page of an application as standalone HTML for the output folder of the application,
     * to read in the browser; the images of the diagrams are embedded.
     *
     * @param model           the model with its configuration
     * @param generated       what the run wrote
     * @param provenance      name and version of the application and of dddlens
     * @param outputDirectory the output folder
     * @return the page
     */
    public Document architecturePage(final BuiltModel model, final GeneratedOutput generated,
            final Provenance provenance, final Path outputDirectory) {
        return architecturePage(model, generated, provenance, outputDirectory, null);
    }

    /**
     * Renders the architecture page of an application as {@link #architecturePage(BuiltModel, GeneratedOutput,
     * Provenance, Path)} does, with a link to the overview page of the system the application belongs to.
     *
     * @param model           the model with its configuration
     * @param generated       what the run wrote
     * @param provenance      name and version of the application and of dddlens
     * @param outputDirectory the output folder
     * @param systemPage      the overview page of the system; {@code null} when none was written
     * @return the page
     */
    public Document architecturePage(final BuiltModel model, final GeneratedOutput generated,
            final Provenance provenance, final Path outputDirectory, final Path systemPage) {
        return architecturePage(model, generated, provenance, outputDirectory, systemPage, Map.of());
    }

    /**
     * Renders the architecture page of an application with links to the overview page of the system and to the
     * architecture pages of the other applications of the workspace, which {@code page:<application>} links reach.
     *
     * @param model            the model with its configuration
     * @param generated        what the run wrote
     * @param provenance       name and version of the application and of dddlens
     * @param outputDirectory  the output folder
     * @param systemPage       the overview page of the system; {@code null} when none was written
     * @param applicationPages the architecture pages of the applications by their name; {@code null} for none
     * @return the page
     */
    public Document architecturePage(final BuiltModel model, final GeneratedOutput generated,
            final Provenance provenance, final Path outputDirectory, final Path systemPage,
            final Map<String, Path> applicationPages) {
        final DddlensConfiguration.OutputConfig config = model.configuration().output();
        final DocumentationSettings settings = config.documentation();
        final DiagramNaming naming = DiagramNaming.of(config);
        final Page page = applicationPage(model, generated, provenance, null, settings,
            systemPage == null ? null : SYSTEM_PAGE);
        final Map<String, DiagramFiles> diagrams = new LinkedHashMap<>();
        final Set<String> written = new HashSet<>();
        generated.files().forEach(file -> written.add(file.toAbsolutePath().normalize().toString()));
        for (final DiagramSpec spec : generated.diagrams()) {
            final Path base = outputDirectory.resolve(naming.folder(spec.kind())).resolve(spec.id());
            diagrams.put(spec.kind().name() + ":" + spec.id(), new DiagramFiles(null,
                first(outputDirectory, written, base, ".plantuml.svg", ".svg"), first(outputDirectory, written, base,
                    ".html"), first(outputDirectory, written, base, ".puml", ".nomnoml")));
        }
        diagrams.putAll(processDrawings(outputDirectory, outputDirectory, generated));
        final Map<String, String> links = new LinkedHashMap<>();
        if (applicationPages != null) {
            applicationPages.forEach((application, other) -> links.put(application, relative(outputDirectory,
                other)));
        }
        if (systemPage != null) {
            links.put(SYSTEM_PAGE, relative(outputDirectory, systemPage));
        }
        final Document html = port(DocumentationFormat.HTML).render(page, new PageContext(
            settings.languageOr(config.language()), 1, EmbedMode.AUTO, diagrams, links, sources(page, provenance)));
        return new Document(naming.architecturePageFile(), html.content());
    }

    /**
     * Writes pages into the target folder.
     *
     * @param target the target folder
     * @param pages  the files
     * @param scope  names of the files this run is responsible for; {@code null} for all
     * @return findings for files that were not written because dddlens did not write them before
     */
    public List<Finding> write(final Path target, final List<Document> pages, final Set<String> scope) {
        final PageWriteResult result = output.write(target, pages, scope);
        final List<Finding> findings = new ArrayList<>();
        result.foreign().forEach(name -> findings.add(Finding.of(FindingCategory.FOREIGN_FILE_IN_TARGET, null,
            relative(Path.of("."), target.resolve(name)))));
        return findings;
    }

    /**
     * Writes the architecture page of an application documented alone, with the settings of its configuration; the
     * target folder is relative to the output folder.
     *
     * @param model           the model with its configuration
     * @param generated       what the run wrote
     * @param provenance      name and version of the application and of dddlens
     * @param outputDirectory the output folder
     * @return findings of writing; empty when the pages are switched off
     */
    public List<Finding> writeApplication(final BuiltModel model, final GeneratedOutput generated,
            final Provenance provenance, final Path outputDirectory) {
        final DddlensConfiguration.OutputConfig config = model.configuration().output();
        final DocumentationSettings settings = config.documentation();
        if (!settings.enabled()) {
            return List.of();
        }
        final Path target = outputDirectory.resolve(settings.directory()).normalize();
        final Page page = applicationPage(model, generated, provenance, null, settings);
        final Document document = render(page, settings, config.language(), target, outputDirectory, generated,
            DiagramNaming.of(config), Map.of(), sources(page, provenance));
        return write(target, List.of(document), null);
    }

    /**
     * Renders a page in the set format with given diagram files, e.g. those of the system overview.
     *
     * @param page           the page
     * @param settings       the settings of the pages
     * @param outputLanguage language of the other outputs, used when the pages set none
     * @param diagrams       files of the diagrams by their identifier
     * @param pageLinks      relative paths of other pages by their identifier
     * @return the file
     */
    public Document render(final Page page, final DocumentationSettings settings, final String outputLanguage,
            final Map<String, DiagramFiles> diagrams, final Map<String, String> pageLinks) {
        return render(page, settings, outputLanguage, diagrams, pageLinks, PageSources.NONE);
    }

    /**
     * Renders a page in the set format with given diagram files and the places the links into the sources lead to.
     *
     * @param page           the page
     * @param settings       the settings of the pages
     * @param outputLanguage language of the other outputs, used when the pages set none
     * @param diagrams       files of the diagrams by their identifier
     * @param pageLinks      relative paths of other pages by their identifier
     * @param sources        where the links into the sources lead
     * @return the file
     */
    public Document render(final Page page, final DocumentationSettings settings, final String outputLanguage,
            final Map<String, DiagramFiles> diagrams, final Map<String, String> pageLinks, final PageSources sources) {
        return port(settings.format()).render(page, new PageContext(settings.languageOr(outputLanguage),
            settings.headingLevel(), settings.embed(), diagrams, pageLinks, sources));
    }

    /**
     * Writes pages into the target folder and tells what happened to each file.
     *
     * @param target the target folder
     * @param pages  the files
     * @param scope  names of the files this run is responsible for; {@code null} for all
     * @return written, removed and foreign files
     */
    public PageWriteResult writePages(final Path target, final List<Document> pages, final Set<String> scope) {
        return output.write(target, pages, scope);
    }

    private DocumentationPagePort port(final DocumentationFormat format) {
        return formats.stream().filter(port -> port.format() == format).findFirst()
            .orElseThrow(() -> new DddlensException(DddlensException.INVALID_CONFIGURATION,
                "No writer for documentation pages in " + format.name().toLowerCase(java.util.Locale.ROOT)));
    }

    /**
     * The drawings of the processes a run wrote, {@code processes/<key>.bpmn.svg}, by their identifier among the
     * diagrams of a page; each links to the copy of its model where it was written.
     */
    private static Map<String, DiagramFiles> processDrawings(final Path target, final Path outputDirectory,
            final GeneratedOutput generated) {
        final Map<String, DiagramFiles> drawings = new LinkedHashMap<>();
        final Path folder = outputDirectory.resolve("processes").toAbsolutePath().normalize();
        for (final Path file : generated.files()) {
            final Path absolute = file.toAbsolutePath().normalize();
            final String name = absolute.getFileName().toString();
            if (folder.equals(absolute.getParent()) && name.endsWith(".bpmn.svg") && name.indexOf('@') < 0) {
                final String key = name.substring(0, name.length() - ".bpmn.svg".length());
                final Path model = absolute.resolveSibling(key + ".bpmn");
                drawings.put(ProcessSection.diagramId(key), new DiagramFiles(null, relative(target, absolute), null,
                    generated.files().stream().anyMatch(written -> written.toAbsolutePath().normalize().equals(model))
                        ? relative(target, model) : null));
            }
        }
        return drawings;
    }

    private static String first(final Path target, final Set<String> written, final Path base,
            final String... extensions) {
        for (final String extension : extensions) {
            final Path file = base.resolveSibling(base.getFileName() + extension);
            if (written.contains(file.toAbsolutePath().normalize().toString())) {
                return relative(target, file);
            }
        }
        return null;
    }

    /**
     * Returns the path of a file relative to a folder, with {@code /}.
     *
     * @param from the folder
     * @param to   the file
     * @return the relative path
     */
    public static String relative(final Path from, final Path to) {
        return from.toAbsolutePath().normalize().relativize(to.toAbsolutePath().normalize()).toString()
            .replace('\\', '/');
    }
}
