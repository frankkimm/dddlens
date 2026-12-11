package de.kimmlingen.dddlens.application.workspace.usecase;

import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.frontend.service.FrontendAnalysisService;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BasisKind;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.model.DocumentedApplication;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.application.workspace.port.out.WorkspaceIndexPort;

import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.diagrams.service.ImageRenderingService;
import de.kimmlingen.dddlens.application.workspace.service.SystemOverviewService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePagesService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.GeneratedEndpoints;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.system.ApplicationInput;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.usecase.CrossApplicationViewService;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Runs a workspace: documents each application with the shared documentation flow, keeps failures to the
 * application they occur in, makes the system overview after a run of all applications and writes the entry
 * page.
 */
public class RunWorkspaceHandler implements RunWorkspaceUseCase {

    private static final String INDEX = "index.html";

    /** File name of the build log in the output directory of an application. */
    public static final String BUILD_LOG = WorkspacePreparationService.BUILD_LOG;

    private final WorkspacePreparationService preparation;
    private final DocumentationService documentation;
    private final WorkspaceIndexPort indexPort;
    private final SystemOverviewService overview;
    private final WorkspacePagesService pages;
    private final String dddlensVersion;
    private final RunRecordPort runRecords;
    private final FrontendAnalysisService frontends;

    /**
     * Creates the handler.
     *
     * @param preparation   loading of the workspace, build and resolution of an application
     * @param documentation shared documentation flow
     * @param indexPort     entry page
     * @param overview      system overview after a run of all applications
     */
    public RunWorkspaceHandler(final WorkspacePreparationService preparation,
            final DocumentationService documentation, final WorkspaceIndexPort indexPort,
            final SystemOverviewService overview) {
        this.pages = null;
        this.dddlensVersion = null;
        this.runRecords = null;
        this.frontends = null;
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.documentation = Objects.requireNonNull(documentation, "documentation");
        this.indexPort = Objects.requireNonNull(indexPort, "indexPort");
        this.overview = Objects.requireNonNull(overview, "overview");
    }

    /**
     * Creates the handler that also writes the documentation pages and keeps how each application's run ended.
     *
     * @param preparation    loading of the workspace, build and resolution of an application
     * @param documentation  shared documentation flow
     * @param indexPort      entry page
     * @param overview       system overview after a run of all applications
     * @param pages          documentation pages; {@code null} for none
     * @param dddlensVersion version of dddlens for the pages; {@code null} if unknown
     * @param runRecords     records of the runs next to the entry page; {@code null} for none
     */
    public RunWorkspaceHandler(final WorkspacePreparationService preparation,
            final DocumentationService documentation, final WorkspaceIndexPort indexPort,
            final SystemOverviewService overview, final WorkspacePagesService pages,
            final String dddlensVersion, final RunRecordPort runRecords) {
        this.frontends = null;
        this.runRecords = runRecords;
        this.pages = pages;
        this.dddlensVersion = dddlensVersion;
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.documentation = Objects.requireNonNull(documentation, "documentation");
        this.indexPort = Objects.requireNonNull(indexPort, "indexPort");
        this.overview = Objects.requireNonNull(overview, "overview");
    }

    /**
     * Creates the handler that also reads the frontends of the workspace and matches them with the applications.
     *
     * @param preparation    loading of the workspace, build and resolution of an application
     * @param documentation  shared documentation flow
     * @param indexPort      entry page
     * @param overview       system overview after a run of all applications
     * @param pages          documentation pages; {@code null} for none
     * @param dddlensVersion version of dddlens for the pages; {@code null} if unknown
     * @param runRecords     records of the runs next to the entry page; {@code null} for none
     * @param frontends      reading and matching of the frontends; {@code null} for none
     */
    public RunWorkspaceHandler(final WorkspacePreparationService preparation,
            final DocumentationService documentation, final WorkspaceIndexPort indexPort,
            final SystemOverviewService overview, final WorkspacePagesService pages,
            final String dddlensVersion, final RunRecordPort runRecords, final FrontendAnalysisService frontends) {
        this.frontends = frontends;
        this.runRecords = runRecords;
        this.pages = pages;
        this.dddlensVersion = dddlensVersion;
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.documentation = Objects.requireNonNull(documentation, "documentation");
        this.indexPort = Objects.requireNonNull(indexPort, "indexPort");
        this.overview = Objects.requireNonNull(overview, "overview");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public WorkspaceResult execute(final RunWorkspaceCommand command) {
        return command.options().images() ? run(command) : ImageRenderingService.withoutImages(() -> run(command));
    }

    private WorkspaceResult run(final RunWorkspaceCommand command) {
        final Workspace all = preparation.load(command.workspaceFile());
        final Workspace workspace = preparation.select(all, command.applications());
        final WorkspaceProgress progress = command.progress();
        final List<ApplicationResult> results = new ArrayList<>();
        final Map<String, ApplicationInput> inputs = new LinkedHashMap<>();
        final Map<String, DocumentedApplication> documented = new LinkedHashMap<>();
        for (final Application application : workspace.applications()) {
            progress.applicationStarted(application.name());
            final ApplicationResult result = document(application, workspace.checkouts(), command.options(),
                progress, inputs, documented);
            if (!inputs.containsKey(application.name())) {
                inputs.put(application.name(), ApplicationInput.notAnalysed(application.name(),
                    result.failed() ? result.failure().stage().name().toLowerCase(Locale.ROOT) + " failed"
                        : "not analysed"));
            }
            results.add(result);
            progress.applicationFinished(result);
        }
        final SystemResult system;
        final boolean complete = Workspace.complete(command.applications());
        // the calls of a frontend are matched with all applications, so only a run of all reads the frontends
        final List<AnalysedFrontend> read = complete && frontends != null
            ? frontends.analyse(all, inputs.values(), command.options().repository()) : List.of();
        completeGenerated(inputs, read);
        // the channels of all applications are assigned to the contracts, so only a run of all reads them
        final Map<String, List<ApiSpecification>> contracts = complete && frontends != null
            ? frontends.contracts(all, command.options().repository()) : Map.of();
        if (complete) {
            system = overview.create(all, inputs.values(), read, contracts);
            continueUseCases(all, inputs, documented, Map.of(), contracts);
        } else {
            system = SystemResult.skippedForSelection();
            continueUseCases(all, inputs, documented, notSelected(all, workspace, command.options(), inputs,
                documented, progress), Map.of());
        }
        writePages(all, workspace, documented, results, complete
            ? overview.model(all, inputs.values(), read, contracts) : Optional.empty());
        progress.systemFinished(system);
        final WorkspaceResult result = new WorkspaceResult(workspace.file(), results, null, system, read);
        if (runRecords != null) {
            runRecords.write(workspace.directory(), RunRecord.merge(runRecords.read(workspace.directory()), results,
                all.applications().stream().map(Application::name).toList()));
        }
        return result.withIndex(indexPort.write(workspace.directory(), all, result));
    }

    /**
     * Completes the endpoints of generated interfaces in the models of the applications with the descriptions the
     * frontends read for them, so that the system overview and the views continued into other applications show
     * them with HTTP method and path.
     */
    private static void completeGenerated(final Map<String, ApplicationInput> inputs,
            final List<AnalysedFrontend> read) {
        final Map<String, List<ApiSpecification>> specifications = new LinkedHashMap<>();
        read.forEach(frontend -> frontend.specifications().forEach((application, own) -> specifications
            .computeIfAbsent(application, name -> new ArrayList<>()).addAll(own)));
        specifications.forEach((application, own) -> {
            final ApplicationInput input = inputs.get(application);
            if (input != null && input.analysed()) {
                inputs.put(application, ApplicationInput.analysed(application,
                    GeneratedEndpoints.complete(input.model(), own)));
            }
        });
    }

    /** Passes the progress of the work of a step on to the observer of the run. */
    private static WorkProgress counting(final WorkspaceProgress progress, final String application,
            final Step step) {
        return (done, total, item) -> progress.stepProgress(application, step, done, total, item);
    }

    private ApplicationResult document(final Application application, final Path checkouts,
            final RunOptions options, final WorkspaceProgress progress, final Map<String, ApplicationInput> inputs,
            final Map<String, DocumentedApplication> documented) {
        try (Preparation prepared = WorkProgress.with(counting(progress, application.name(), Step.RESOLUTION),
            () -> preparation.prepare(application, checkouts, options, preparing(progress)))) {
            return document(application, prepared, progress, inputs, documented);
        }
    }

    private ApplicationResult document(final Application application, final Preparation prepared,
            final WorkspaceProgress progress, final Map<String, ApplicationInput> inputs,
            final Map<String, DocumentedApplication> documented) {
        final Path output = application.output().directory();
        final String name = application.name();
        final BuildRun build = prepared.build();
        if (prepared.failed()) {
            return failed(application, prepared.failure(), build);
        }
        final AnalysisInput input = prepared.input();
        final BuiltModel model;
        progress.stepStarted(name, Step.ANALYSIS);
        try {
            model = WorkProgress.with(counting(progress, name, Step.ANALYSIS),
                () -> documentation.buildModel(application.configFile(), input, application.strict()));
            inputs.put(name, ApplicationInput.analysed(name, model.model()));
        } catch (final DddlensException e) {
            return failed(application, WorkspacePreparationService.failure(
                DddlensException.INVALID_CONFIGURATION.equals(e.code())
                    ? FailureStage.CONFIGURATION : FailureStage.GENERATION, e), build);
        } catch (final RuntimeException e) {
            return failed(application, WorkspacePreparationService.failure(FailureStage.GENERATION, e), build);
        }
        final GeneratedOutput generated;
        progress.stepStarted(name, Step.OUTPUT);
        try {
            generated = WorkProgress.with(counting(progress, name, Step.OUTPUT),
                () -> documentation.generate(model, input, output, false));
            documented.put(name, new DocumentedApplication(model, input, output, generated.findings(),
                generated.useCaseViews(), generated));
            inputs.put(name, withHandovers(name, model, generated.useCaseViews()));
        } catch (final RuntimeException e) {
            return failed(application, WorkspacePreparationService.failure(FailureStage.GENERATION, e), build);
        }
        final ApplicationFailure failure = generated.successful() ? null
            : ApplicationFailure.of(FailureStage.FINDINGS, generated.errorCount() + " error finding(s); see "
                + WorkspacePreparationService.inOutput(output, generated.report()));
        final Path index = generated.files().contains(output.resolve(INDEX)) ? output.resolve(INDEX) : null;
        return new ApplicationResult(application.name(), output, failure, index, generated.report(),
            build == null ? null : build.log(), build == null ? null : build.duration(), generated.files().size(),
            generated.errorCount(), generated.warningCount(), generated.images(),
            input.basis().kind() == BasisKind.SOURCES);
    }

    /**
     * Writes the documentation pages set in the workspace file. A page that would replace a foreign file fails the
     * run of its application with the finding.
     */
    private void writePages(final Workspace all, final Workspace selected,
            final Map<String, DocumentedApplication> documented, final List<ApplicationResult> results,
            final Optional<SystemModel> system) {
        if (pages == null || !all.documentation().enabled()) {
            return;
        }
        final Map<String, String> failures = new LinkedHashMap<>();
        results.stream().filter(ApplicationResult::failed).forEach(result -> failures.put(result.name(),
            result.failure().message()));
        final Map<String, List<Finding>> findings = pages.write(all, selected.applications(), documented,
            failures, system, dddlensVersion);
        for (int index = 0; index < results.size(); index++) {
            final ApplicationResult result = results.get(index);
            final List<Finding> own = findings.get(result.name());
            if (own != null && !result.failed()) {
                results.set(index, new ApplicationResult(result.name(), result.outputDirectory(),
                    ApplicationFailure.of(FailureStage.FINDINGS, own.get(0).message()), result.index(),
                    result.report(), result.buildLog(), result.buildDuration(), result.fileCount(),
                    result.errorCount() + own.size(), result.warningCount(), result.images(),
                    result.fromSources()));
            }
        }
    }

    /**
     * Analyses the applications not selected for the run, without build and without writing anything, so that the
     * views of the selected ones continue into them as in a run of the whole workspace. Their classes are taken as
     * they are; an application that cannot be prepared or analysed is left out, and nothing continues into it.
     *
     * @return the views of the use cases of the applications not selected; their models are added to the inputs
     */
    private Map<String, List<UseCaseView>> notSelected(final Workspace all, final Workspace selected,
            final RunOptions options, final Map<String, ApplicationInput> inputs,
            final Map<String, DocumentedApplication> documented, final WorkspaceProgress progress) {
        // a view continues only through a call to another system or through a channel
        if (all.system().useCaseDepth() == 0 || documented.values().stream().flatMap(entry -> entry.views().stream())
            .flatMap(view -> view.endpoints().stream()).noneMatch(endpoint -> endpoint.kind()
                == EndpointKind.EXTERNAL_SYSTEM || endpoint.kind() == EndpointKind.CHANNEL)) {
            return Map.of();
        }
        final RunOptions withoutBuild = new RunOptions(true, options.verbose(), options.defaultBuildTimeout(),
            options.repository(), options.source(), options.checkouts(), false);
        final Map<String, List<UseCaseView>> views = new LinkedHashMap<>();
        for (final Application application : all.applications()) {
            if (selected.applications().stream().anyMatch(chosen -> chosen.name().equals(application.name()))) {
                continue;
            }
            progress.contextStarted(application.name());
            boolean read = false;
            try (Preparation prepared = preparation.prepare(application, all.checkouts(), withoutBuild,
                PreparationProgress.NONE)) {
                if (!prepared.failed()) {
                    final BuiltModel model = documentation.buildModel(application.configFile(), prepared.input(),
                        application.strict());
                    final List<UseCaseView> found = documentation.useCaseViews(model, prepared.input(),
                        application.output().directory());
                    inputs.put(application.name(), withHandovers(application.name(), model, found));
                    views.put(application.name(), found);
                    read = true;
                }
            } catch (final RuntimeException e) {
                // without its model nothing continues into this application
            }
            progress.contextFinished(application.name(), read);
        }
        return views;
    }

    /**
     * Continues the views of the use cases into the other applications of the workspace, names at their channels the
     * contract channels these are assigned to, and writes the views of the applications that changed again; their
     * other outputs stay as written. Nothing happens without views, without a system model, or with depth 0 and
     * without contracts.
     *
     * @param others    views of applications that are not run, which views continue into but which are not written
     * @param contracts the contracts of the applications; empty unless all applications are run
     */
    private void continueUseCases(final Workspace workspace, final Map<String, ApplicationInput> inputs,
            final Map<String, DocumentedApplication> documented, final Map<String, List<UseCaseView>> others,
            final Map<String, List<ApiSpecification>> contracts) {
        final int depth = workspace.system().useCaseDepth();
        // without contracts only views can change; with them also the diagrams of the adapters
        if (contracts.isEmpty() && (depth == 0
            || documented.values().stream().allMatch(entry -> entry.views().isEmpty()))) {
            return;
        }
        // with the contracts, so that channels continue over their contract channels as in the system overview
        final Optional<SystemModel> system = overview.model(workspace, inputs.values(), List.of(), contracts);
        if (system.isEmpty()) {
            return;
        }
        final Map<String, List<UseCaseView>> views = new LinkedHashMap<>();
        documented.forEach((name, entry) -> views.put(name, entry.views()));
        others.forEach(views::putIfAbsent);
        final CrossApplicationViewService across = new CrossApplicationViewService();
        final Map<String, List<UseCaseView>> continued = across.withContractChannels(
            depth == 0 ? views : across.extend(views, system.get(), depth), system.get());
        documented.forEach((name, entry) -> {
            final List<UseCaseView> extended = continued.get(name);
            final Map<String, String> assigned = contractChannels(system.get(), name);
            if (!assigned.isEmpty() || extended.stream().anyMatch(view -> !view.continuations().isEmpty())) {
                documentation.rewriteUseCases(entry.model(), entry.input(), entry.output(), entry.findings(),
                    extended, entry.generated(), assigned);
            }
        });
    }

    /**
     * The input of an analysed application with the paths of handovers to its channels; its sent channels carry also
     * the types serialised along these paths, so that the system overview assigns them by their messages.
     */
    private static ApplicationInput withHandovers(final String name, final BuiltModel model,
            final List<UseCaseView> views) {
        final List<HandoverDerivation.HandoverPath> paths = RenderingEnvironment.handovers(model.configuration(),
            views, model.model()).paths();
        return ApplicationInput.analysed(name, HandoverDerivation.withMessageTypes(model.model(), paths), paths);
    }

    /**
     * The contract channels the channels of an application are assigned to: title, else name, per name of the
     * channel in the code.
     */
    private static Map<String, String> contractChannels(final SystemModel system, final String application) {
        final Map<String, String> result = new LinkedHashMap<>();
        system.contracts().assignments().stream().filter(assignment -> assignment.application().equals(application))
            .forEach(assignment -> result.putIfAbsent(assignment.channel(), system.contracts()
                .channel(assignment.specification(), assignment.contractChannel())
                .map(channel -> channel.title()).filter(title -> title != null && !title.isBlank())
                .orElse(assignment.contractChannel())));
        return result;
    }

    /**
     * Passes the progress of build and resolution on as steps of the run.
     */
    private static PreparationProgress preparing(final WorkspaceProgress progress) {
        return PreparationProgress.of(application -> progress.stepStarted(application, Step.BUILD),
            progress::buildActivity, progress::buildOutputLine, progress::buildFinished,
            application -> progress.stepStarted(application, Step.RESOLUTION));
    }

    private static ApplicationResult failed(final Application application, final ApplicationFailure failure,
            final BuildRun build) {
        return new ApplicationResult(application.name(), application.output().directory(), failure, null, null,
            build == null ? null : build.log(), build == null ? null : build.duration(), 0, 0, 0);
    }
}
