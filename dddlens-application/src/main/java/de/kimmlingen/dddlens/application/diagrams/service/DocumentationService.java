package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.diagrams.model.DiagramImages;
import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.OutputPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ReportPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramRenderingService.RenderingOutcome;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.process.service.ProcessAnalysisService;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ConfigurationPort;
import de.kimmlingen.dddlens.application.rolemodel.port.out.TypeInventoryPort;
import de.kimmlingen.dddlens.application.rolemodel.service.ConventionService;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.usecase.UseCaseKinds;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Documents one application: builds its architecture model and writes diagrams, assignment report and model export.
 * Every access (single application or workspace) uses this flow, so the outputs are the same whichever way dddlens
 * is started.
 */
public class DocumentationService {

    private static final String ENHANCED_CLASSES = "enhanced-classes";

    /** The kinds of the diagrams of the adapters. */
    private static final Set<DiagramKind> ADAPTER_KINDS = Set.of(DiagramKind.ADAPTER_IN_OVERVIEW,
        DiagramKind.ADAPTER_IN_DETAIL, DiagramKind.ADAPTER_OUT_OVERVIEW, DiagramKind.ADAPTER_OUT_DETAIL);

    private final ConfigurationPort configurationPort;
    private final TypeInventoryPort typeInventoryPort;
    private final ModelAssemblyService assemblyService;
    private final AdapterModelService adapterModelService;
    private final DiagramRenderingService rendering;
    private final ReportPort reportPort;
    private final ModelExportPort modelExportPort;
    private final OutputPort outputPort;
    private final String dddlensVersion;
    private final ImageRenderingService imageRendering;
    private final DiagramPageService pages;
    private final DocumentationPagesService documentationPages;
    private ProcessAnalysisService processAnalysis;

    /**
     * Creates the service.
     *
     * @param configurationPort   configuration reader
     * @param typeInventoryPort   type reader
     * @param assemblyService     model assembly
     * @param adapterModelService adapters at the edges of the application
     * @param rendering           rendering of the diagrams
     * @param reportPort          assignment report
     * @param modelExportPort     machine-readable model export
     * @param outputPort          file output
     */
    public DocumentationService(final ConfigurationPort configurationPort, final TypeInventoryPort typeInventoryPort,
            final ModelAssemblyService assemblyService, final AdapterModelService adapterModelService,
            final DiagramRenderingService rendering, final ReportPort reportPort,
            final ModelExportPort modelExportPort, final OutputPort outputPort) {
        this(configurationPort, typeInventoryPort, assemblyService, adapterModelService, rendering, reportPort,
            modelExportPort, outputPort, null);
    }

    /**
     * Creates the service with the version of dddlens for footer and model export.
     *
     * @param configurationPort   configuration reader
     * @param typeInventoryPort   type reader
     * @param assemblyService     model assembly
     * @param adapterModelService adapters at the edges of the application
     * @param rendering           rendering of the diagrams
     * @param reportPort          assignment report
     * @param modelExportPort     machine-readable model export
     * @param outputPort          file output
     * @param dddlensVersion      version of dddlens, {@code null} if unknown
     */
    public DocumentationService(final ConfigurationPort configurationPort, final TypeInventoryPort typeInventoryPort,
            final ModelAssemblyService assemblyService, final AdapterModelService adapterModelService,
            final DiagramRenderingService rendering, final ReportPort reportPort,
            final ModelExportPort modelExportPort, final OutputPort outputPort, final String dddlensVersion) {
        this(configurationPort, typeInventoryPort, assemblyService, adapterModelService, rendering, reportPort,
            modelExportPort, outputPort, dddlensVersion, null);
    }

    /**
     * Creates the service that also renders images.
     *
     * @param configurationPort   reads the configuration
     * @param typeInventoryPort   reads the types
     * @param assemblyService     assembles the model
     * @param adapterModelService adds the adapters
     * @param rendering           renders the diagrams
     * @param reportPort          writes the report
     * @param modelExportPort     writes the model export
     * @param outputPort          writes the files
     * @param dddlensVersion      version of dddlens for the footers, {@code null} if unknown
     * @param imageRendering      renders the images, {@code null} for none
     */
    public DocumentationService(final ConfigurationPort configurationPort, final TypeInventoryPort typeInventoryPort,
            final ModelAssemblyService assemblyService, final AdapterModelService adapterModelService,
            final DiagramRenderingService rendering, final ReportPort reportPort,
            final ModelExportPort modelExportPort, final OutputPort outputPort, final String dddlensVersion,
            final ImageRenderingService imageRendering) {
        this(configurationPort, typeInventoryPort, assemblyService, adapterModelService, rendering, reportPort,
            modelExportPort, outputPort, dddlensVersion, imageRendering, null);
    }

    /**
     * Creates the service that also renders images and writes the diagram page.
     *
     * @param configurationPort   reads the configuration
     * @param typeInventoryPort   reads the types
     * @param assemblyService     assembles the model
     * @param adapterModelService adds the adapters
     * @param rendering           renders the diagrams
     * @param reportPort          writes the report
     * @param modelExportPort     writes the model export
     * @param outputPort          writes the files
     * @param dddlensVersion      version of dddlens for the footers, {@code null} if unknown
     * @param imageRendering      renders the images, {@code null} for none
     * @param pages               puts together the diagram page, {@code null} for none
     */
    public DocumentationService(final ConfigurationPort configurationPort, final TypeInventoryPort typeInventoryPort,
            final ModelAssemblyService assemblyService, final AdapterModelService adapterModelService,
            final DiagramRenderingService rendering, final ReportPort reportPort,
            final ModelExportPort modelExportPort, final OutputPort outputPort, final String dddlensVersion,
            final ImageRenderingService imageRendering, final DiagramPageService pages) {
        this(configurationPort, typeInventoryPort, assemblyService, adapterModelService, rendering, reportPort,
            modelExportPort, outputPort, dddlensVersion, imageRendering, pages, null);
    }

    /**
     * Creates the service that also writes the documentation pages of an application documented alone.
     *
     * @param configurationPort   reads the configuration
     * @param typeInventoryPort   reads the types
     * @param assemblyService     assembles the model
     * @param adapterModelService adds the adapters
     * @param rendering           renders the diagrams
     * @param reportPort          writes the report
     * @param modelExportPort     writes the model export
     * @param outputPort          writes the files
     * @param dddlensVersion      version of dddlens for the footers, {@code null} if unknown
     * @param imageRendering      renders the images, {@code null} for none
     * @param pages               puts together the diagram page, {@code null} for none
     * @param documentationPages  writes the documentation pages, {@code null} for none
     */
    public DocumentationService(final ConfigurationPort configurationPort, final TypeInventoryPort typeInventoryPort,
            final ModelAssemblyService assemblyService, final AdapterModelService adapterModelService,
            final DiagramRenderingService rendering, final ReportPort reportPort,
            final ModelExportPort modelExportPort, final OutputPort outputPort, final String dddlensVersion,
            final ImageRenderingService imageRendering, final DiagramPageService pages,
            final DocumentationPagesService documentationPages) {
        this.documentationPages = documentationPages;
        this.imageRendering = imageRendering;
        this.pages = pages;
        this.dddlensVersion = dddlensVersion;
        this.configurationPort = Objects.requireNonNull(configurationPort, "configurationPort");
        this.typeInventoryPort = Objects.requireNonNull(typeInventoryPort, "typeInventoryPort");
        this.assemblyService = Objects.requireNonNull(assemblyService, "assemblyService");
        this.adapterModelService = Objects.requireNonNull(adapterModelService, "adapterModelService");
        this.rendering = Objects.requireNonNull(rendering, "rendering");
        this.reportPort = Objects.requireNonNull(reportPort, "reportPort");
        this.modelExportPort = Objects.requireNonNull(modelExportPort, "modelExportPort");
        this.outputPort = Objects.requireNonNull(outputPort, "outputPort");
    }

    /**
     * Adds the business processes to the models this service builds.
     *
     * @param analysis reads the process models and binds them to the code; {@code null} for none
     * @return this service
     */
    public DocumentationService withProcesses(final ProcessAnalysisService analysis) {
        this.processAnalysis = analysis;
        return this;
    }

    /**
     * Builds the architecture model: reads configuration and types, assembles the role model and adds the adapters
     * at the edges of the application.
     *
     * @param configFile configuration file
     * @param input      class directories, archives and class path
     * @param strict     {@code true} to raise strict-capable warnings to errors
     * @return the model with its configuration
     * @throws DddlensException if the configuration version is not supported, or from the ports
     */
    public BuiltModel buildModel(final Path configFile, final AnalysisInput input, final boolean strict) {
        return buildModel(configurationPort.load(configFile), input, strict);
    }

    /**
     * Builds the architecture model from a configuration in memory, e.g. a proposal of the analysis; the file
     * variant loads the configuration and calls this one.
     *
     * @param configuration the configuration
     * @param input         class directories, archives and class path
     * @param strict        {@code true} to raise strict-capable warnings to errors
     * @return the model with its configuration
     * @throws DddlensException if the configuration version is not supported, or from the ports
     */
    public BuiltModel buildModel(final DddlensConfiguration configuration, final AnalysisInput input,
            final boolean strict) {
        checkConfiguration(configuration);
        return buildModel(configuration, typeInventoryPort.read(input), input, strict);
    }

    /**
     * Builds the architecture model from a configuration and types already read, so that an analysis that compares
     * several configurations reads the classes once.
     *
     * @param configuration the configuration
     * @param inventory     the types of the analysed entries
     * @param input         class directories, archives and class path
     * @param strict        {@code true} to raise strict-capable warnings to errors
     * @return the model with its configuration
     * @throws DddlensException if the configuration version is not supported, or from the ports
     */
    public BuiltModel buildModel(final DddlensConfiguration configuration, final TypeInventory inventory,
            final AnalysisInput input, final boolean strict) {
        return buildModel(configuration, inventory, input, strict, false);
    }

    /**
     * Builds the architecture model of a state of the code with the configuration of a later state: types the
     * configuration names but the state does not have are left out and reported instead of stopping.
     *
     * @param configFile path to the configuration of the later state
     * @param input      class directories, archives and class path
     * @param strict     {@code true} to raise strict-capable warnings to errors
     * @return the model with its configuration
     * @throws DddlensException if the configuration version is not supported, or from the ports
     */
    public BuiltModel buildModelTolerant(final Path configFile, final AnalysisInput input, final boolean strict) {
        final DddlensConfiguration configuration = configurationPort.load(configFile);
        checkConfiguration(configuration);
        return buildModel(configuration, typeInventoryPort.read(input), input, strict, true);
    }

    private BuiltModel buildModel(final DddlensConfiguration fromFile, final TypeInventory inventory,
            final AnalysisInput input, final boolean strict, final boolean tolerant) {
        checkConfiguration(fromFile);
        // The conventions add what the file does not say; everything after works with the configuration of the run.
        final ConventionService.Effective effective = assemblyService.effective(fromFile, inventory.refs());
        final DddlensConfiguration configuration = effective.configuration();
        final SourceContext context = new SourceContext(configuration, inventory, input);
        final ArchitectureModel model = assemblyService.assemble(context, strict);
        final ArchitectureModel withAdapters = assemblyService.dataAccess(adapterModelService.enrich(model,
            configuration, input), configuration);
        final ArchitectureModel placed = assemblyService.place(withAdapters, configuration);
        final ArchitectureModel modules = assemblyService.modules(assemblyService.partition(placed, configuration,
            strict, tolerant), configuration, strict, input == null ? List.of() : input.classpath());
        final ArchitectureModel built = processAnalysis == null ? modules
            : processAnalysis.analyse(modules, configuration, input, strict);
        // What the conventions did travels with the configuration of the run to the report.
        final Function<DddlensConfiguration, ArchitectureModel> rebuild = reduced -> {
            final DddlensConfiguration again = assemblyService.effective(reduced, inventory.refs()).configuration();
            return assemblyService.dataAccess(adapterModelService.enrich(assemblyService.assemble(
                new SourceContext(again, inventory, input), false), again, input), again);
        };
        return new BuiltModel(built, configuration.withConventions(configuration.conventions().withReport(
            assemblyService.conventionReport(fromFile, effective, built, inventory, rebuild))));
    }

    /**
     * Reads the Maven modules of the analysed types, for the signs of the analysis.
     *
     * @param inventory the analysed types
     * @return the modules with their dependencies and libraries, without layers
     */
    public ModuleFacts readModules(final TypeInventory inventory) {
        return assemblyService.readModules(inventory);
    }

    /**
     * Tells the module of each analysed type, for the signs of the analysis.
     *
     * @param inventory the analysed types
     * @return the module by type; types without origin are missing
     */
    public Map<TypeRef, String> moduleOfType(final TypeInventory inventory) {
        return assemblyService.moduleOfType(inventory);
    }

    /**
     * Reads the types of the analysed entries.
     *
     * @param input class directories, archives and class path
     * @return the types
     */
    public TypeInventory readTypes(final AnalysisInput input) {
        return typeInventoryPort.read(input);
    }

    /**
     * Checks version and display options, so that a wrong configuration fails before the classes are read.
     */
    private static void checkConfiguration(final DddlensConfiguration configuration) {
        if (configuration.version() != DddlensConfiguration.SUPPORTED_VERSION) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "Unsupported configuration version "
                + configuration.version() + "; supported: " + DddlensConfiguration.SUPPORTED_VERSION + ".");
        }
        configuration.toDisplaySettings();
    }

    /**
     * Computes the views of the use cases of a model as a run does, without rendering or writing anything.
     *
     * @param model           the model with its configuration
     * @param input           class directories, archives and class path
     * @param outputDirectory output directory of the application, as in a run
     * @return the views; empty if they are switched off
     */
    public List<UseCaseView> useCaseViews(final BuiltModel model, final AnalysisInput input,
            final Path outputDirectory) {
        final RenderingEnvironment environment = new RenderingEnvironment(model.configuration(), input,
            outputDirectory.resolve(ENHANCED_CLASSES), model.model().placements(),
            input.provenance().withDddlensVersion(dddlensVersion));
        return rendering.useCaseViews(model.model(), environment);
    }

    /**
     * Decides for the use cases of a model whether they read, from what they reach, as a run does, without rendering
     * or writing anything.
     *
     * @param model           the model with its configuration
     * @param input           class directories, archives and class path
     * @param outputDirectory output directory of the application, as in a run
     * @return the kinds; none if the views are switched off
     */
    public UseCaseKinds useCaseKinds(final BuiltModel model, final AnalysisInput input, final Path outputDirectory) {
        final RenderingEnvironment environment = new RenderingEnvironment(model.configuration(), input,
            outputDirectory.resolve(ENHANCED_CLASSES), model.model().placements(),
            input.provenance().withDddlensVersion(dddlensVersion));
        return rendering.useCaseKinds(model.model(), environment);
    }

    /**
     * Renders all diagrams, the assignment report and the model export of a model and writes them. With error
     * findings in the model only report and export are written.
     *
     * @param model           the model with its configuration
     * @param input           class directories, archives and class path
     * @param outputDirectory output directory
     * @return written files, findings and report
     */
    public GeneratedOutput generate(final BuiltModel model, final AnalysisInput input, final Path outputDirectory) {
        return generate(model, input, outputDirectory, true);
    }

    /**
     * Renders and writes the outputs of a model like {@link #generate(BuiltModel, AnalysisInput, Path)}, with or
     * without the documentation page of the configuration: a workspace writes the pages of its applications itself.
     *
     * @param model              the model with its configuration
     * @param input              class directories, archives and class path
     * @param outputDirectory    output directory
     * @param documentationPage  {@code true} to write the page set in the configuration
     * @return written files, findings and report
     */
    public GeneratedOutput generate(final BuiltModel model, final AnalysisInput input, final Path outputDirectory,
            final boolean documentationPage) {
        final RenderingEnvironment environment = new RenderingEnvironment(model.configuration(), input,
            outputDirectory.resolve(ENHANCED_CLASSES), model.model().placements(),
            input.provenance().withDddlensVersion(dddlensVersion));

        final RenderingOutcome outcome = rendering.render(model.model(), environment);
        // Report and export list the views of the use cases computed while rendering.
        final RenderingEnvironment withViews = environment.withUseCaseViews(outcome.useCaseViews());
        final DddlensConfiguration.OutputConfig output = environment.configuration().output();
        final DiagramNaming naming = DiagramNaming.of(output);
        final Labels labels = Labels.of(output.language());
        final List<DiagramText> texts = outcome.diagrams().stream().map(diagram -> new DiagramText(
            diagram.spec().id(), diagram.spec().title(), labels.get(DiagramNaming.sectionKey(diagram.spec().kind())),
            naming.folder(diagram.spec().kind()), diagram.sequence() == null ? diagram.nomnoml() : "",
            diagram.plantUml())).toList();
        final ImageRenderingService.ImageOutcome images = imageRendering == null
            ? new ImageRenderingService.ImageOutcome(List.of(), List.of(), Set.of())
            : imageRendering.renderTexts(texts, output.formats(), output.svg());
        final ImageRenderingService.ImageOutcome processImages = imageRendering == null
            ? new ImageRenderingService.ImageOutcome(List.of(), List.of(), Set.of())
            : imageRendering.renderModels(ProcessImages.of(model.model().processes(),
                output.formats().contains("html") ? naming.architecturePageFile() : null), output.formats(),
                output.svg());
        final List<Finding> findings = new ArrayList<>(outcome.findings());
        findings.addAll(images.findings());
        findings.addAll(processImages.findings());
        final ArchitectureModel reported = model.model().withFindings(findings);
        final Document report = reportPort.report(reported, withViews);
        final List<Document> documents = new ArrayList<>(List.of(report));
        final Set<String> obsolete = new TreeSet<>(DiagramNaming.modelExportFileNames());
        documents.addAll(images.images());
        obsolete.addAll(images.obsolete());
        documents.addAll(processImages.images());
        obsolete.addAll(processImages.obsolete());
        Path imagesPage = null;
        if (pages != null) {
            final Provenance provenance = environment.provenance();
            final String name = !output.title().isEmpty() ? output.title()
                : provenance.applicationName() == null ? "dddlens" : provenance.applicationName();
            final Optional<Document> page = pages.page(texts, output.formats(), output.page(), images.shown(outputDirectory), labels.get("page.title", name),
                provenance.footer(true, true), labels);
            if (page.isPresent()) {
                documents.add(page.get());
                imagesPage = outputDirectory.resolve(page.get().fileName());
            } else {
                obsolete.add(output.page().name());
            }
            // With images and HTML the overview in the browser shows the images instead of listing the diagrams.
            indexPage(texts, output, images.shown(outputDirectory), provenance, outputDirectory, null)
                .ifPresent(documents::add);
        }
        if (!output.formats().contains("html")) {
            obsolete.add(naming.reportPageFile());
            obsolete.add(naming.architecturePageFile());
        }
        if (environment.configuration().output().modelExport()) {
            for (final Document export : modelExportPort.exports(reported, withViews, pictures(outcome.diagrams()
                .stream().map(Diagram::spec).toList(), images.shown(outputDirectory), naming, reported))) {
                documents.add(export);
                obsolete.remove(export.fileName());
            }
        }
        final List<Path> files = new ArrayList<>(outputPort.write(outputDirectory, outcome.diagrams(), documents,
            obsolete, environment));

        GeneratedOutput generated = new GeneratedOutput(files, List.copyOf(reported.findings()),
            outputDirectory.resolve(report.fileName()), imagesPage, outcome.useCaseViews(),
            outcome.diagrams().stream().map(Diagram::spec).toList(), texts);
        if (documentationPages != null && output.formats().contains("html")) {
            // the architecture page to read in the browser, beside the overview and the report
            files.addAll(outputPort.write(outputDirectory, List.of(), List.of(documentationPages.architecturePage(
                model, generated, environment.provenance(), outputDirectory)), Set.of(), environment));
            generated = new GeneratedOutput(files.stream().sorted().toList(), generated.findings(),
                generated.report(), imagesPage, generated.useCaseViews(), generated.diagrams(), texts);
        }
        if (!documentationPage || documentationPages == null) {
            return generated;
        }
        final List<Finding> pageFindings = documentationPages.writeApplication(model, generated,
            environment.provenance(), outputDirectory);
        if (pageFindings.isEmpty()) {
            return generated;
        }
        final List<Finding> all = new ArrayList<>(generated.findings());
        all.addAll(pageFindings);
        return new GeneratedOutput(files, all, generated.report(), imagesPage, generated.useCaseViews(),
            generated.diagrams(), texts);
    }

    /**
     * Writes the overview in the browser and the architecture page of an application of a workspace again, now with
     * a link to the overview page of the system the application belongs to. It is called once that page exists, so
     * that no page links to an overview that was not written. Only pages the first run wrote are written again.
     *
     * @param model           the model with its configuration
     * @param input           class input of the first run
     * @param outputDirectory output directory of the first run
     * @param generated       what the first run wrote
     * @param systemPage      the overview page of the system
     * @return written files
     */
    public List<Path> linkSystem(final BuiltModel model, final AnalysisInput input, final Path outputDirectory,
            final GeneratedOutput generated, final Path systemPage) {
        return linkSystem(model, input, outputDirectory, generated, systemPage, Map.of());
    }

    /**
     * Writes the pages again as {@link #linkSystem(BuiltModel, AnalysisInput, Path, GeneratedOutput, Path)} does,
     * with links to the architecture pages of the other applications of the workspace, e.g. for a process another
     * application holds.
     *
     * @param model            the model with its configuration
     * @param input            class input of the first run
     * @param outputDirectory  output directory of the first run
     * @param generated        what the first run wrote
     * @param systemPage       the overview page of the system
     * @param applicationPages the architecture pages of the applications by their name
     * @return written files
     */
    public List<Path> linkSystem(final BuiltModel model, final AnalysisInput input, final Path outputDirectory,
            final GeneratedOutput generated, final Path systemPage, final Map<String, Path> applicationPages) {
        final RenderingEnvironment environment = new RenderingEnvironment(model.configuration(), input,
            outputDirectory.resolve(ENHANCED_CLASSES), model.model().placements(),
            input.provenance().withDddlensVersion(dddlensVersion));
        final DddlensConfiguration.OutputConfig output = environment.configuration().output();
        final DiagramNaming naming = DiagramNaming.of(output);
        final Set<Path> written = new HashSet<>();
        generated.files().forEach(file -> written.add(file.toAbsolutePath().normalize()));
        final List<Document> documents = new ArrayList<>();
        final List<Path> files = new ArrayList<>();
        if (written.contains(outputDirectory.resolve(DiagramNaming.INDEX).toAbsolutePath().normalize())) {
            final Set<String> shown = new TreeSet<>();
            for (final DiagramText text : generated.texts()) {
                for (final ImageSource source : ImageSource.values()) {
                    final String image = text.path(source.imageSuffix());
                    if (Files.isRegularFile(outputDirectory.resolve(image))) {
                        shown.add(image);
                    }
                }
            }
            final Optional<Document> images = pages == null ? Optional.empty() : indexPage(generated.texts(),
                output, shown, environment.provenance(), outputDirectory, systemPage);
            if (images.isPresent()) {
                documents.add(images.get());
            } else {
                // without images the overview lists the diagrams
                files.addAll(outputPort.writeOverview(outputDirectory, generated.texts(), Map.of(Labels.of(output
                    .language()).get("page.system"), DocumentationPagesService.relative(outputDirectory,
                        systemPage)), environment));
            }
        }
        if (documentationPages != null && written.contains(outputDirectory.resolve(naming.architecturePageFile())
            .toAbsolutePath().normalize())) {
            documents.add(documentationPages.architecturePage(model, generated, environment.provenance(),
                outputDirectory, systemPage, applicationPages));
        }
        if (!documents.isEmpty()) {
            files.addAll(outputPort.write(outputDirectory, List.of(), documents, Set.of(), environment));
        }
        return files.stream().sorted().toList();
    }

    /**
     * The overview of the diagrams in the browser, with links to the assignment report and, when it was written, to
     * the overview page of the system.
     */
    private Optional<Document> indexPage(final List<DiagramText> texts, final DddlensConfiguration.OutputConfig output,
            final Set<String> shown, final Provenance provenance, final Path outputDirectory, final Path systemPage) {
        final Labels labels = Labels.of(output.language());
        final String name = !output.title().isEmpty() ? output.title()
            : provenance.applicationName() == null ? "dddlens" : provenance.applicationName();
        final Map<String, String> links = new LinkedHashMap<>();
        links.put(labels.get("report.title"), DiagramNaming.of(output).reportPageFile());
        if (systemPage != null) {
            links.put(labels.get("page.system"), DocumentationPagesService.relative(outputDirectory, systemPage));
        }
        return pages.indexPage(texts, output.formats(), output.page(), shown, labels.get("page.title", name),
            provenance.footer(true, true), links, labels);
    }

    /**
     * Names the images of the diagrams for the model export: per diagram the image from nomnoml and the one from
     * PlantUML that were written, and what it shows, the type it centres on or for the diagram of a part that part.
     * Diagrams without any image are left out.
     */
    private static List<DiagramImages> pictures(final List<DiagramSpec> specs, final Set<String> written,
            final DiagramNaming naming, final ArchitectureModel model) {
        final Map<String, String> parts = new HashMap<>();
        final Partitioning partitioning = model.partitioning();
        if (partitioning.declared()) {
            for (final Partition partition : partitioning.assignments().partitions()) {
                parts.put(naming.id(DiagramKind.DOMAIN_PARTITION, partitioning.assignments().kind()
                    .diagramPrefix(naming.legacy()) + partition.fileId()), partition.name());
            }
        }
        final List<DiagramImages> pictures = new ArrayList<>();
        for (final DiagramSpec spec : specs) {
            final String folder = naming.folder(spec.kind());
            final String base = (folder.isEmpty() ? "" : folder + "/") + spec.id();
            final String nomnoml = written.contains(base + ".svg") ? base + ".svg" : null;
            final String plantUml = written.contains(base + ".plantuml.svg") ? base + ".plantuml.svg" : null;
            if (nomnoml == null && plantUml == null) {
                continue;
            }
            final String subject = spec.kind() == DiagramKind.DOMAIN_PARTITION ? parts.get(spec.id())
                : spec.focus().isEmpty() ? null : spec.focus().getFirst().qualifiedName();
            // the diagram of a group of outbound adapters belongs to every adapter of the group
            final List<String> types = spec.kind() == DiagramKind.ADAPTER_OUT_DETAIL && spec.focus().size() > 1
                ? spec.focus().stream().map(TypeRef::qualifiedName).toList() : List.of();
            pictures.add(new DiagramImages(spec.kind().name(), spec.id(), spec.title(), subject, nomnoml,
                plantUml, types, implemented(spec, model)));
        }
        return pictures;
    }

    /**
     * The offered interfaces of the inbound adapters and the ports of the outbound adapters a diagram of adapters
     * shows, so that the views of these interfaces and ports find the diagram even with the adapters out of scope.
     */
    private static List<String> implemented(final DiagramSpec spec, final ArchitectureModel model) {
        final Set<TypeRef> shown = Set.copyOf(spec.focus());
        final Stream<TypeRef> implemented = switch (spec.kind()) {
            case ADAPTER_IN_DETAIL -> model.adapters().inbound().stream()
                .filter(adapter -> shown.contains(adapter.type())).flatMap(adapter -> adapter.apis().stream());
            case ADAPTER_OUT_DETAIL -> model.adapters().outbound().stream()
                .filter(adapter -> shown.contains(adapter.type())).flatMap(adapter -> adapter.ports().stream());
            default -> Stream.empty();
        };
        return implemented.map(TypeRef::qualifiedName).distinct().sorted().toList();
    }

    /**
     * Writes the views of the use cases of an application again, with their continuations in other applications of
     * a workspace: their diagrams and images, the assignment report and the model export. The other outputs of the
     * first run stay as they are.
     *
     * @param model           the model with its configuration
     * @param input           class input of the first run
     * @param outputDirectory output directory of the first run
     * @param findings        findings of the first run
     * @param views           the views with their continuations
     * @return written files
     */
    public List<Path> rewriteUseCases(final BuiltModel model, final AnalysisInput input, final Path outputDirectory,
            final List<Finding> findings, final List<UseCaseView> views) {
        return rewriteUseCases(model, input, outputDirectory, findings, views, null);
    }

    /**
     * Writes the views of the use cases again as {@link #rewriteUseCases(BuiltModel, AnalysisInput, Path, List,
     * List)} does; the model export keeps naming the diagrams and images of the first run.
     *
     * @param model           the model with its configuration
     * @param input           class input of the first run
     * @param outputDirectory output directory of the first run
     * @param findings        findings of the first run
     * @param views           the views with their continuations
     * @param first           what the first run wrote; {@code null} if unknown
     * @return written files
     */
    public List<Path> rewriteUseCases(final BuiltModel model, final AnalysisInput input, final Path outputDirectory,
            final List<Finding> findings, final List<UseCaseView> views, final GeneratedOutput first) {
        return rewriteUseCases(model, input, outputDirectory, findings, views, first, Map.of());
    }

    /**
     * Writes the views of the use cases again as {@link #rewriteUseCases(BuiltModel, AnalysisInput, Path, List,
     * List, GeneratedOutput)} does; with contract channels also the diagrams of the adapters, whose channels then
     * name the contract channel they are assigned to.
     *
     * @param model            the model with its configuration
     * @param input            class input of the first run
     * @param outputDirectory  output directory of the first run
     * @param findings         findings of the first run
     * @param views            the views with their continuations
     * @param first            what the first run wrote; {@code null} if unknown
     * @param contractChannels title or name of the contract channel per name of a channel of the application
     * @return written files
     */
    public List<Path> rewriteUseCases(final BuiltModel model, final AnalysisInput input, final Path outputDirectory,
            final List<Finding> findings, final List<UseCaseView> views, final GeneratedOutput first,
            final Map<String, String> contractChannels) {
        final RenderingEnvironment environment = new RenderingEnvironment(model.configuration(), input,
            outputDirectory.resolve(ENHANCED_CLASSES), model.model().placements(),
            input.provenance().withDddlensVersion(dddlensVersion), views).withContractChannels(contractChannels);
        final boolean adaptersAgain = rendering.rendersAdaptersAgain(environment);
        final DddlensConfiguration.OutputConfig output = environment.configuration().output();
        final DiagramNaming naming = DiagramNaming.of(output);
        final Labels labels = Labels.of(output.language());
        final List<Diagram> diagrams = rendering.renderUseCases(model.model(), environment, views);
        final List<DiagramText> texts = diagrams.stream().map(diagram -> new DiagramText(diagram.spec().id(),
            diagram.spec().title(), labels.get(DiagramNaming.sectionKey(diagram.spec().kind())),
            naming.folder(diagram.spec().kind()), diagram.nomnoml(), diagram.plantUml())).toList();
        final ImageRenderingService.ImageOutcome images = imageRendering == null
            ? new ImageRenderingService.ImageOutcome(List.of(), List.of(), Set.of())
            : imageRendering.renderTexts(texts, output.formats(), output.svg());
        final ArchitectureModel reported = model.model().withFindings(findings);
        final List<Document> documents = new ArrayList<>(List.of(reportPort.report(reported, environment)));
        documents.addAll(images.images());
        if (output.modelExport()) {
            final List<DiagramSpec> specs = new ArrayList<>();
            final Set<String> written = new TreeSet<>();
            if (first != null) {
                // the diagrams drawn again replace those of the first run
                first.diagrams().stream().filter(spec -> spec.kind() != DiagramKind.USE_CASE && !(adaptersAgain
                    && ADAPTER_KINDS.contains(spec.kind()))).forEach(specs::add);
                first.files().forEach(file -> written.add(outputDirectory.toAbsolutePath().normalize()
                    .relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/')));
            }
            diagrams.stream().map(Diagram::spec).forEach(specs::add);
            written.addAll(images.shown(outputDirectory));
            documents.addAll(modelExportPort.exports(reported, environment,
                pictures(specs, written, naming, reported)));
        }
        final List<Path> files = new ArrayList<>(outputPort.write(outputDirectory, List.of(), documents, Set.of(),
            environment));
        files.addAll(outputPort.writeDiagrams(outputDirectory, diagrams, environment));
        return files.stream().sorted().toList();
    }
}
