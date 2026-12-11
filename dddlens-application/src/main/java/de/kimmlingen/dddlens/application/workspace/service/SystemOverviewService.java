package de.kimmlingen.dddlens.application.workspace.service;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramPageService;
import de.kimmlingen.dddlens.application.diagrams.service.ImageRenderingService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemDiagramPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemExportPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemReportPort;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.system.ApplicationInput;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.system.FrontendContribution;
import de.kimmlingen.dddlens.domain.system.SystemAssembler;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Makes the system overview of a workspace: lets the domain assemble the system from the models of the applications
 * and writes diagrams, report and export. A declaration that names a client or interface that does not exist stops
 * the overview before anything is written.
 */
public class SystemOverviewService {

    private final SystemAssembler assembler;
    private final SystemDiagramPort diagrams;
    private final SystemReportPort report;
    private final SystemExportPort export;
    private final ImageRenderingService images;
    private final DiagramPageService pages;
    private final FrontendContribution contribution = new FrontendContribution();

    /**
     * Creates the service.
     *
     * @param assembler assembles the system
     * @param diagrams  writes the diagrams
     * @param report    writes the report
     * @param export    writes the export
     */
    public SystemOverviewService(final SystemAssembler assembler, final SystemDiagramPort diagrams,
            final SystemReportPort report, final SystemExportPort export) {
        this(assembler, diagrams, report, export, null, null);
    }

    /**
     * Creates the service that also renders the images of the diagrams of the system.
     *
     * @param assembler assembles the system
     * @param diagrams  writes the diagrams
     * @param report    writes the report
     * @param export    writes the export
     * @param images    renders the images, {@code null} for none
     * @param pages     puts together the diagram page, {@code null} for none
     */
    public SystemOverviewService(final SystemAssembler assembler, final SystemDiagramPort diagrams,
            final SystemReportPort report, final SystemExportPort export, final ImageRenderingService images,
            final DiagramPageService pages) {
        this.pages = pages;
        this.images = images;
        this.assembler = Objects.requireNonNull(assembler, "assembler");
        this.diagrams = Objects.requireNonNull(diagrams, "diagrams");
        this.report = Objects.requireNonNull(report, "report");
        this.export = Objects.requireNonNull(export, "export");
    }

    /**
     * Renders and writes the images of the diagrams of the system; images that cannot be rendered become findings
     * of the system.
     */
    private SystemModel withImages(final SystemModel system, final SystemSettings settings) {
        if (images == null) {
            return system;
        }
        final List<DiagramText> texts = diagrams.texts(system, settings);
        final ImageRenderingService.ImageOutcome outcome = images.renderTexts(texts, settings.formats(),
            settings.svg());
        final List<Document> written = new ArrayList<>(outcome.images());
        final Set<String> obsolete = new TreeSet<>(outcome.obsolete());
        if (pages != null) {
            final Labels labels = Labels.of(settings.language());
            pages.page(texts, settings.formats(), settings.page(), outcome.shown(settings.output()), labels.get("page.title", "System"), images.version() == null ? ""
                    : "dddlens " + images.version(), labels)
                .ifPresentOrElse(written::add, () -> obsolete.add(settings.page().name()));
        }
        diagrams.writeImages(written, obsolete, settings);
        return system.withFindings(outcome.findings().stream().map(finding -> SystemFinding.of(
            SystemFinding.Category.IMAGE_NOT_RENDERED, "", finding.arguments().getFirst(), finding.message()))
            .toList());
    }

    /**
     * Assembles the system model without writing anything, e.g. to continue the views of the use cases into other
     * applications.
     *
     * @param workspace the whole workspace
     * @param inputs    models or reasons per application
     * @return the system model; empty if it cannot be assembled or names something unknown
     */
    public Optional<SystemModel> model(final Workspace workspace, final Collection<ApplicationInput> inputs) {
        return model(workspace, inputs, List.of());
    }

    /**
     * Assembles the system model with the frontends without writing anything.
     *
     * @param workspace the whole workspace
     * @param inputs    models or reasons per application
     * @param frontends the frontends read and matched in the run
     * @return the system model; empty if it cannot be assembled or names something unknown
     */
    public Optional<SystemModel> model(final Workspace workspace, final Collection<ApplicationInput> inputs,
            final List<AnalysedFrontend> frontends) {
        return model(workspace, inputs, frontends, Map.of());
    }

    /**
     * Assembles the system model with the frontends and the contracts without writing anything.
     *
     * @param workspace the whole workspace
     * @param inputs    models or reasons per application
     * @param frontends the frontends read and matched in the run
     * @param contracts the descriptions of interfaces read for the applications
     * @return the system model; empty if it cannot be assembled or names something unknown
     */
    public Optional<SystemModel> model(final Workspace workspace, final Collection<ApplicationInput> inputs,
            final List<AnalysedFrontend> frontends, final Map<String, List<ApiSpecification>> contracts) {
        try {
            final SystemModel system = assembler.assemble(workspace, inputs, contracts);
            return system.unknownReferences().isEmpty() ? Optional.of(contribution.apply(system, frontends,
                workspace.relations()))
                : Optional.empty();
        } catch (final RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * Makes the overview.
     *
     * @param workspace the complete workspace
     * @param inputs    what is known about each application of the run
     * @return the result; failed if a declaration names something unknown or an output cannot be written
     */
    public SystemResult create(final Workspace workspace, final Collection<ApplicationInput> inputs) {
        return create(workspace, inputs, List.of());
    }

    /**
     * Makes the overview with the frontends as applications of the system.
     *
     * @param workspace the complete workspace
     * @param inputs    what is known about each application of the run
     * @param frontends the frontends read and matched in the run
     * @return the result; failed if a declaration names something unknown or an output cannot be written
     */
    public SystemResult create(final Workspace workspace, final Collection<ApplicationInput> inputs,
            final List<AnalysedFrontend> frontends) {
        return create(workspace, inputs, frontends, Map.of());
    }

    /**
     * Makes the overview with the frontends and with the contracts of the applications.
     *
     * @param workspace the complete workspace
     * @param inputs    what is known about each application of the run
     * @param frontends the frontends read and matched in the run
     * @param contracts the descriptions of interfaces read for the applications
     * @return the result; failed if a declaration names something unknown or an output cannot be written
     */
    public SystemResult create(final Workspace workspace, final Collection<ApplicationInput> inputs,
            final List<AnalysedFrontend> frontends, final Map<String, List<ApiSpecification>> contracts) {
        final Path output = workspace.system().output();
        SystemModel system;
        try {
            system = assembler.assemble(workspace, inputs, contracts);
        } catch (final RuntimeException e) {
            return SystemResult.failed(output, failure(e));
        }
        if (!system.unknownReferences().isEmpty()) {
            return SystemResult.failed(output, DddlensException.UNKNOWN_REFERENCE + " "
                + workspace.file().getFileName() + ": " + system.unknownReferences().stream()
                    .map(SystemFinding::message).collect(Collectors.joining("; ")));
        }
        system = contribution.apply(system, frontends, workspace.relations());
        final Path page;
        try {
            diagrams.write(system, workspace.system());
            final SystemModel reported = withImages(system, workspace.system());
            export.write(reported, workspace.system());
            page = report.write(reported, workspace.system());
            system = reported;
        } catch (final RuntimeException e) {
            return SystemResult.failed(output, failure(e));
        }
        final long errors = system.count(Severity.ERROR);
        return new SystemResult(output, page, errors + system.count(Severity.WARNING), errors, null, false);
    }

    /**
     * Describes why the overview failed: the message of the exception, or, if it has none, its kind and the place it
     * was thrown, so that a failure is never taken for a success.
     *
     * @param exception what went wrong
     * @return the description, never empty
     */
    static String failure(final RuntimeException exception) {
        if (exception.getMessage() != null && !exception.getMessage().isBlank()) {
            return exception.getMessage();
        }
        final StackTraceElement[] trace = exception.getStackTrace();
        return exception.getClass().getSimpleName() + (trace.length == 0 ? ""
            : " at " + trace[0].getClassName().substring(trace[0].getClassName().lastIndexOf('.') + 1) + "."
                + trace[0].getMethodName() + ":" + trace[0].getLineNumber());
    }
}
