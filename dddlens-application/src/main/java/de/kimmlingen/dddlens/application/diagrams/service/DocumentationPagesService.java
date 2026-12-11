package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramFiles;
import de.kimmlingen.dddlens.application.diagrams.port.out.DocumentationPagePort;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageContext;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageOutputPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageWriteResult;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.documentation.ApplicationPageAssembler;
import de.kimmlingen.dddlens.domain.documentation.ApplicationPageInput;
import de.kimmlingen.dddlens.domain.documentation.DocumentationFormat;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.documentation.EmbedMode;
import de.kimmlingen.dddlens.domain.documentation.Page;
import de.kimmlingen.dddlens.domain.documentation.PageHeader;
import de.kimmlingen.dddlens.domain.documentation.UnusedInterface;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Writes the documentation pages of a run: builds them from the model, renders them in the set format with the
 * diagrams of the run and writes them into the target folder without touching foreign files.
 */
public class DocumentationPagesService {

    private final List<DocumentationPagePort> formats;

    private final PageOutputPort output;

    private final ApplicationPageAssembler applications = new ApplicationPageAssembler();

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
        final DddlensConfiguration configuration = model.configuration();
        final String name = provenance.applicationName() != null ? provenance.applicationName()
            : !configuration.output().title().isEmpty() ? configuration.output().title() : "application";
        final PageHeader header = new PageHeader(name, provenance.applicationVersion(), null,
            provenance.dddlensVersion());
        final List<UseCaseView> views = configuration.diagrams().useCases().enabled() ? generated.useCaseViews()
            : null;
        return applications.assemble(new ApplicationPageInput(model.model().withFindings(generated.findings()),
            header, configuration.basePackage(), generated.diagrams(), views, unused, settings.sections(),
            views == null ? null : RenderingEnvironment.handovers(configuration, views, model.model()).paths()));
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
        }
        return port(settings.format()).render(page, new PageContext(settings.languageOr(outputLanguage),
            settings.headingLevel(), settings.embed(), diagrams, pageLinks));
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
        final DddlensConfiguration.OutputConfig config = model.configuration().output();
        final DocumentationSettings settings = config.documentation();
        final DiagramNaming naming = DiagramNaming.of(config);
        final Page page = applicationPage(model, generated, provenance, null, settings);
        final Map<String, DiagramFiles> diagrams = new LinkedHashMap<>();
        final Set<String> written = new HashSet<>();
        generated.files().forEach(file -> written.add(file.toAbsolutePath().normalize().toString()));
        for (final DiagramSpec spec : generated.diagrams()) {
            final Path base = outputDirectory.resolve(naming.folder(spec.kind())).resolve(spec.id());
            diagrams.put(spec.kind().name() + ":" + spec.id(), new DiagramFiles(null,
                first(outputDirectory, written, base, ".plantuml.svg", ".svg"), first(outputDirectory, written, base,
                    ".html"), first(outputDirectory, written, base, ".puml", ".nomnoml")));
        }
        final Document html = port(DocumentationFormat.HTML).render(page, new PageContext(
            settings.languageOr(config.language()), 1, EmbedMode.AUTO, diagrams, Map.of()));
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
            DiagramNaming.of(config), Map.of());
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
        return port(settings.format()).render(page, new PageContext(settings.languageOr(outputLanguage),
            settings.headingLevel(), settings.embed(), diagrams, pageLinks));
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
