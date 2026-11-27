package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.adapter.out.bytecode.ClassFileInventoryAdapter;
import de.kimmlingen.dddlens.adapter.out.bytecode.DlcMarkerRoleSourceAdapter;
import de.kimmlingen.dddlens.adapter.out.bytecode.EnhancementAdapter;
import de.kimmlingen.dddlens.adapter.out.bytecode.JMoleculesRoleSourceAdapter;
import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.AdapterCodeAdapter;
import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.AdapterModelAdapter;
import de.kimmlingen.dddlens.adapter.out.dlc.DlcSequenceDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitCheckoutAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitCodeChangesAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitHistoryAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitProjectRevisionAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitRecordingAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitRemoteRepositoryAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitStateCopiesAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitWorkspaceRepositoryAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitRepositoryStatesAdapter;
import de.kimmlingen.dddlens.adapter.out.process.NativePathDialogAdapter;
import de.kimmlingen.dddlens.adapter.out.process.ProcessIdeLauncherAdapter;
import de.kimmlingen.dddlens.adapter.out.process.UserSettingsAdapter;
import de.kimmlingen.dddlens.adapter.out.json.AnalysisExportAdapter;
import de.kimmlingen.dddlens.adapter.out.json.DiffExportAdapter;
import de.kimmlingen.dddlens.adapter.out.json.ModelExportAdapter;
import de.kimmlingen.dddlens.adapter.out.json.ModelExportReaderAdapter;
import de.kimmlingen.dddlens.adapter.out.json.RunRecordAdapter;
import de.kimmlingen.dddlens.adapter.out.json.SystemExportAdapter;
import de.kimmlingen.dddlens.adapter.out.json.SystemExportReaderAdapter;
import de.kimmlingen.dddlens.adapter.out.liquibase.LiquibaseForeignKeysAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.MavenModulePomAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.MavenProjectStructureAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.renderer.MimaRendererProvisionAdapter;
import de.kimmlingen.dddlens.adapter.out.process.ProcessBuildAdapter;
import de.kimmlingen.dddlens.adapter.out.profiles.application.HexagonalApplicationProfileAdapter;
import de.kimmlingen.dddlens.adapter.out.profiles.hexagonal.HexagonalProfileAdapter;
import de.kimmlingen.dddlens.adapter.out.profiles.layered.LayeredProfileAdapter;
import de.kimmlingen.dddlens.adapter.out.render.FileOutputAdapter;
import de.kimmlingen.dddlens.adapter.out.render.HtmlImagesPageAdapter;
import de.kimmlingen.dddlens.adapter.out.render.MarkdownDiagramPageAdapter;
import de.kimmlingen.dddlens.adapter.out.render.ModelSequenceDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.render.ProjectFolderAdapter;
import de.kimmlingen.dddlens.adapter.out.render.RenderAdapter;
import de.kimmlingen.dddlens.adapter.out.render.ReportAdapter;
import de.kimmlingen.dddlens.adapter.out.render.SystemDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.render.SystemReportAdapter;
import de.kimmlingen.dddlens.adapter.out.render.TextFileAdapter;
import de.kimmlingen.dddlens.adapter.out.render.WorkspaceIndexAdapter;
import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.render.analysis.AnalysisReportAdapter;
import de.kimmlingen.dddlens.adapter.out.render.diff.DiffReportAdapter;
import de.kimmlingen.dddlens.adapter.out.render.module.ModuleDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.render.pages.AsciiDocPageAdapter;
import de.kimmlingen.dddlens.adapter.out.render.pages.GeneratedPagesOutputAdapter;
import de.kimmlingen.dddlens.adapter.out.render.pages.HtmlPageAdapter;
import de.kimmlingen.dddlens.adapter.out.render.pages.MarkdownPageAdapter;
import de.kimmlingen.dddlens.adapter.out.render.usecase.UseCaseDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.sources.EcjSourceCompilationAdapter;
import de.kimmlingen.dddlens.adapter.out.sources.SourceFileAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlConfigurationAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlConfigurationEditAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlConfigurationWriterAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlRoleSourceAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlWorkspaceAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlWorkspaceEditAdapter;
import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.RepositorySettings;
import de.kimmlingen.dddlens.application.port.in.AnalyzeApplicationUseCase;
import de.kimmlingen.dddlens.application.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.BuildArchitectureModelUseCase;
import de.kimmlingen.dddlens.application.port.in.BuildModelCommand;
import de.kimmlingen.dddlens.application.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.port.in.ChangeRulesUseCase;
import de.kimmlingen.dddlens.application.port.in.ChangeSettingsUseCase;
import de.kimmlingen.dddlens.application.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.port.in.CheckCodeStateUseCase;
import de.kimmlingen.dddlens.application.port.in.ChoosePathUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadApplicationFilesUseCase;
import de.kimmlingen.dddlens.application.port.in.ReadApplicationFileUseCase;
import de.kimmlingen.dddlens.application.port.in.CheckPathDialogUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadCodeStatesUseCase;
import de.kimmlingen.dddlens.application.port.in.CompareCodeStatesUseCase;
import de.kimmlingen.dddlens.application.port.in.CompareModelsUseCase;
import de.kimmlingen.dddlens.application.port.in.CompareWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.CompileSourcesUseCase;
import de.kimmlingen.dddlens.application.port.in.CorrectAssignmentUseCase;
import de.kimmlingen.dddlens.application.port.in.CommitChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.DiscardChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.GenerateConfigurationUseCase;
import de.kimmlingen.dddlens.application.port.in.GenerateDiagramsCommand;
import de.kimmlingen.dddlens.application.port.in.GenerateDiagramsUseCase;
import de.kimmlingen.dddlens.application.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.port.in.InspectSourcesUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadAnalysisViewUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadCodeChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadCodeDiffUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadComparisonUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadConfigurationViewUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadAccessOptionsUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadFixOptionsUseCase;
import de.kimmlingen.dddlens.application.port.in.PreviewAccessUseCase;
import de.kimmlingen.dddlens.application.port.in.SetAccessUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadHistoryUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadPendingChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadSettingsUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadViewUseCase;
import de.kimmlingen.dddlens.application.port.in.OpenWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.PreviewCorrectionUseCase;
import de.kimmlingen.dddlens.application.port.in.PreviewRuleChangeUseCase;
import de.kimmlingen.dddlens.application.port.in.QuickRunUseCase;
import de.kimmlingen.dddlens.application.port.in.OpenInIdeUseCase;
import de.kimmlingen.dddlens.application.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.port.in.RecordStateUseCase;
import de.kimmlingen.dddlens.application.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.SaveWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.StartAnalysisUseCase;
import de.kimmlingen.dddlens.application.port.in.TestBuildCommandUseCase;
import de.kimmlingen.dddlens.application.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.application.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.port.out.RelationSourcePort;
import de.kimmlingen.dddlens.application.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.application.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.application.service.AdapterModelService;
import de.kimmlingen.dddlens.application.service.AnalysisService;
import de.kimmlingen.dddlens.application.service.AnalysisViewService;
import de.kimmlingen.dddlens.application.service.CodeChangesService;
import de.kimmlingen.dddlens.application.service.ApplicationFilesService;
import de.kimmlingen.dddlens.application.service.CodeStatesService;
import de.kimmlingen.dddlens.application.service.ComparisonService;
import de.kimmlingen.dddlens.application.service.AccessCorrectionService;
import de.kimmlingen.dddlens.application.service.CorrectionService;
import de.kimmlingen.dddlens.application.service.DiagramPageService;
import de.kimmlingen.dddlens.application.service.DiagramRenderingService;
import de.kimmlingen.dddlens.application.service.DiagramSelectionService;
import de.kimmlingen.dddlens.application.service.DiffService;
import de.kimmlingen.dddlens.application.service.DocumentationPagesService;
import de.kimmlingen.dddlens.application.service.DocumentationService;
import de.kimmlingen.dddlens.application.service.HistoryService;
import de.kimmlingen.dddlens.application.service.ImageRenderingService;
import de.kimmlingen.dddlens.application.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.service.PendingChangesService;
import de.kimmlingen.dddlens.application.service.ProjectInputService;
import de.kimmlingen.dddlens.application.service.RecordingService;
import de.kimmlingen.dddlens.application.service.RulesService;
import de.kimmlingen.dddlens.application.service.SettingsService;
import de.kimmlingen.dddlens.application.service.StateSnapshotService;
import de.kimmlingen.dddlens.application.service.SystemOverviewService;
import de.kimmlingen.dddlens.application.service.UseCaseViewsService;
import de.kimmlingen.dddlens.application.service.ViewAssemblyService;
import de.kimmlingen.dddlens.application.service.WizardService;
import de.kimmlingen.dddlens.application.service.WorkspacePagesService;
import de.kimmlingen.dddlens.application.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.usecase.AnalyzeApplicationHandler;
import de.kimmlingen.dddlens.application.usecase.AnalyzeWorkspaceHandler;
import de.kimmlingen.dddlens.application.usecase.BuildArchitectureModelHandler;
import de.kimmlingen.dddlens.application.usecase.ChangeRulesHandler;
import de.kimmlingen.dddlens.application.usecase.ChangeSettingsHandler;
import de.kimmlingen.dddlens.application.usecase.ClearCopiesHandler;
import de.kimmlingen.dddlens.application.usecase.CompareCodeStatesHandler;
import de.kimmlingen.dddlens.application.usecase.CheckCodeStateHandler;
import de.kimmlingen.dddlens.application.usecase.ChoosePathHandler;
import de.kimmlingen.dddlens.application.usecase.LoadApplicationFilesHandler;
import de.kimmlingen.dddlens.application.usecase.ReadApplicationFileHandler;
import de.kimmlingen.dddlens.application.usecase.CheckPathDialogHandler;
import de.kimmlingen.dddlens.application.usecase.LoadCodeStatesHandler;
import de.kimmlingen.dddlens.application.usecase.CompareModelsHandler;
import de.kimmlingen.dddlens.application.usecase.CompareWorkspaceHandler;
import de.kimmlingen.dddlens.application.usecase.CompileSourcesHandler;
import de.kimmlingen.dddlens.application.usecase.CorrectAssignmentHandler;
import de.kimmlingen.dddlens.application.usecase.CommitChangesHandler;
import de.kimmlingen.dddlens.application.usecase.DiscardChangesHandler;
import de.kimmlingen.dddlens.application.usecase.GenerateConfigurationHandler;
import de.kimmlingen.dddlens.application.usecase.GenerateDiagramsHandler;
import de.kimmlingen.dddlens.application.usecase.InspectSourcesHandler;
import de.kimmlingen.dddlens.application.usecase.LoadAnalysisViewHandler;
import de.kimmlingen.dddlens.application.usecase.LoadCodeChangesHandler;
import de.kimmlingen.dddlens.application.usecase.LoadCodeDiffHandler;
import de.kimmlingen.dddlens.application.usecase.LoadComparisonHandler;
import de.kimmlingen.dddlens.application.usecase.LoadConfigurationViewHandler;
import de.kimmlingen.dddlens.application.usecase.LoadAccessOptionsHandler;
import de.kimmlingen.dddlens.application.usecase.LoadFixOptionsHandler;
import de.kimmlingen.dddlens.application.usecase.PreviewAccessHandler;
import de.kimmlingen.dddlens.application.usecase.SetAccessHandler;
import de.kimmlingen.dddlens.application.usecase.LoadHistoryHandler;
import de.kimmlingen.dddlens.application.usecase.LoadPendingChangesHandler;
import de.kimmlingen.dddlens.application.usecase.LoadSettingsHandler;
import de.kimmlingen.dddlens.application.usecase.LoadViewHandler;
import de.kimmlingen.dddlens.application.usecase.OpenWorkspaceHandler;
import de.kimmlingen.dddlens.application.usecase.PreviewCorrectionHandler;
import de.kimmlingen.dddlens.application.usecase.PreviewRuleChangeHandler;
import de.kimmlingen.dddlens.application.usecase.QuickRunHandler;
import de.kimmlingen.dddlens.application.usecase.OpenInIdeHandler;
import de.kimmlingen.dddlens.application.usecase.ReadSourceFileHandler;
import de.kimmlingen.dddlens.application.usecase.RecordStateHandler;
import de.kimmlingen.dddlens.application.usecase.RunWorkspaceHandler;
import de.kimmlingen.dddlens.application.usecase.SaveWorkspaceHandler;
import de.kimmlingen.dddlens.application.usecase.StartAnalysisHandler;
import de.kimmlingen.dddlens.application.usecase.TestBuildCommandHandler;
import de.kimmlingen.dddlens.domain.system.AnticorruptionLayerRule;
import de.kimmlingen.dddlens.domain.system.ConformistRule;
import de.kimmlingen.dddlens.domain.system.SystemAssembler;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Composition root of dddlens: wires all adapters and use cases. Primary adapters take the wired use cases from here;
 * {@link #run} and {@link #buildModel} call them in sequence for programmatic use and the acceptance tests.
 */
public final class DddlensRunner {

    /** Version shown when the build did not record one. */
    static final String UNKNOWN_VERSION = "unknown";

    private final BuildArchitectureModelUseCase buildModel;

    private final GenerateDiagramsUseCase generateDiagrams;

    private final RunWorkspaceUseCase runWorkspace;

    private final CompareModelsUseCase compareModels;

    private final CompareWorkspaceUseCase compareWorkspace;

    private final CompareCodeStatesUseCase compareCodeStates;

    private final ClearCopiesUseCase clearCopies;

    private final LoadCodeStatesUseCase loadCodeStates;

    private final CheckCodeStateUseCase checkCodeState;

    private final ChoosePathUseCase choosePath;

    private final LoadApplicationFilesUseCase loadApplicationFiles;

    private final ReadApplicationFileUseCase readApplicationFile;

    private final CheckPathDialogUseCase checkPathDialog;

    private final AnalyzeApplicationUseCase analyzeApplication;

    private final AnalyzeWorkspaceUseCase analyzeWorkspace;

    private final CompileSourcesUseCase compileSources;

    private final LoadViewUseCase loadView;

    private final OpenWorkspaceUseCase openWorkspace;

    private final ReadSourceFileUseCase readSourceFile;
    private final OpenInIdeUseCase openInIde;

    private final PreviewCorrectionUseCase previewCorrection;

    private final CorrectAssignmentUseCase correctAssignment;

    private final QuickRunUseCase quickRun;

    private final StartAnalysisUseCase startAnalysis;

    private final LoadFixOptionsUseCase loadFixOptions;

    private final LoadAnalysisViewUseCase loadAnalysis;

    private final LoadConfigurationViewUseCase loadConfiguration;

    private final PreviewRuleChangeUseCase previewRuleChange;

    private final ChangeRulesUseCase changeRules;

    private final RecordStateUseCase recordState;

    private final LoadSettingsUseCase loadSettings;

    private final ChangeSettingsUseCase changeSettings;

    private final LoadPendingChangesUseCase loadPendingChanges;

    private final DiscardChangesUseCase discardChanges;
    private final CommitChangesUseCase commitChanges;
    private final LoadHistoryUseCase loadHistory;
    private final LoadComparisonUseCase loadComparison;
    private final LoadCodeChangesUseCase loadCodeChanges;
    private final LoadCodeDiffUseCase loadCodeDiff;
    private final InspectSourcesUseCase inspectSources;
    private final TestBuildCommandUseCase testBuildCommand;
    private final SaveWorkspaceUseCase saveWorkspace;
    private final GenerateConfigurationUseCase generateConfiguration;
    private final LoadAccessOptionsUseCase loadAccessOptions;
    private final PreviewAccessUseCase previewAccess;
    private final SetAccessUseCase setAccess;

    /**
     * Wires the default adapters.
     */
    public DddlensRunner() {
        this(new MimaArtifactResolutionAdapter());
    }

    /**
     * Wires the default adapters with another resolution of artifacts, e.g. a resolution against the modules of a
     * build in tests.
     *
     * @param artifactResolution resolution of artifacts for workspace runs
     */
    public DddlensRunner(final ArtifactResolutionPort artifactResolution) {
        this(artifactResolution, new MimaRendererProvisionAdapter(artifactResolution, RepositorySettings.DEFAULT));
    }

    /**
     * Wires the default adapters with another resolution of artifacts and another provision of the renderers of
     * images, e.g. renderers on the class path of tests.
     *
     * @param artifactResolution resolution of artifacts for workspace runs
     * @param renderers          provision of the renderers of images
     */
    public DddlensRunner(final ArtifactResolutionPort artifactResolution, final RendererProvisionPort renderers) {
        this(artifactResolution, renderers, List.of());
    }

    /**
     * Wires the default adapters with further architecture profiles for the analysis, e.g. a profile of a team's own
     * architecture style. The profiles of dddlens stay available.
     *
     * @param artifactResolution resolution of artifacts for workspace runs
     * @param renderers          provision of the renderers of images
     * @param furtherProfiles    profiles in addition to those of dddlens
     */
    public DddlensRunner(final ArtifactResolutionPort artifactResolution, final RendererProvisionPort renderers,
            final List<ArchitectureProfilePort> furtherProfiles) {
        // One image rendering for all applications and the system, so that each renderer is provided once.
        final ImageRenderingService images = new ImageRenderingService(renderers, version());
        final DiagramPageService pages = new DiagramPageService(new MarkdownDiagramPageAdapter(),
            new HtmlImagesPageAdapter());
        final List<RoleSourcePort> roleSources = List.of(new DlcMarkerRoleSourceAdapter(),
            new JMoleculesRoleSourceAdapter(), new YamlRoleSourceAdapter());
        final List<RelationSourcePort> relationSources = List.of();
        final DiagramRenderingService rendering = new DiagramRenderingService(new DiagramSelectionService(),
            new EnhancementAdapter(),
            new DlcSequenceDiagramAdapter(new AdapterCodeAdapter()),
            new ModelSequenceDiagramAdapter(new AdapterCodeAdapter()),
            new AdapterDiagramAdapter(), new RenderAdapter(), new UseCaseViewsService(new AdapterCodeAdapter()),
            new UseCaseDiagramAdapter(), new ModuleDiagramAdapter());
        final DocumentationPagesService documentationPages = new DocumentationPagesService(
            List.of(new MarkdownPageAdapter(), new AsciiDocPageAdapter(), new HtmlPageAdapter()),
            new GeneratedPagesOutputAdapter());
        final DocumentationService documentation = new DocumentationService(new YamlConfigurationAdapter(),
            new ClassFileInventoryAdapter(),
            new ModelAssemblyService(roleSources, relationSources, new MavenModulePomAdapter()),
            new AdapterModelService(new AdapterModelAdapter(), new LiquibaseForeignKeysAdapter()), rendering,
            new ReportAdapter(), new ModelExportAdapter(), new FileOutputAdapter(), version(), images, pages,
            documentationPages);
        this.buildModel = new BuildArchitectureModelHandler(documentation);
        this.generateDiagrams = new GenerateDiagramsHandler(documentation);
        final WorkspacePreparationService preparation = new WorkspacePreparationService(new YamlWorkspaceAdapter(),
            new ProcessBuildAdapter(), artifactResolution, new ProjectInputService(new MavenProjectStructureAdapter(),
                new EcjSourceCompilationAdapter(), artifactResolution), new GitCheckoutAdapter(),
            new GitProjectRevisionAdapter());
        this.runWorkspace = new RunWorkspaceHandler(preparation, documentation, new WorkspaceIndexAdapter(),
            new SystemOverviewService(
                new SystemAssembler(List.of(new ConformistRule(), new AnticorruptionLayerRule())),
                new SystemDiagramAdapter(), new SystemReportAdapter(), new SystemExportAdapter(), images, pages),
            new WorkspacePagesService(documentationPages), version(), new RunRecordAdapter());
        final List<ArchitectureProfilePort> profiles = new ArrayList<>(List.of(new HexagonalProfileAdapter(),
            new HexagonalApplicationProfileAdapter(), new LayeredProfileAdapter()));
        profiles.addAll(furtherProfiles);
        final AnalysisService analysis = new AnalysisService(documentation, new YamlConfigurationAdapter(),
            roleSources, profiles, new YamlConfigurationWriterAdapter(), new AnalysisReportAdapter(),
            new AnalysisExportAdapter(), new TextFileAdapter(), new LiquibaseForeignKeysAdapter(), version());
        this.analyzeApplication = new AnalyzeApplicationHandler(analysis);
        this.analyzeWorkspace = new AnalyzeWorkspaceHandler(preparation, analysis);
        final DiffService diffs = new DiffService(new ModelExportReaderAdapter(), new SystemExportReaderAdapter(),
            new TextFileAdapter(), new DiffReportAdapter(), new DiffExportAdapter());
        this.compareModels = new CompareModelsHandler(diffs);
        this.compareWorkspace = new CompareWorkspaceHandler(new GitWorkspaceRepositoryAdapter(),
            new YamlWorkspaceAdapter(), diffs);
        final CodeStatesService codeStates = new CodeStatesService(preparation, documentation,
            new GitWorkspaceRepositoryAdapter());
        this.compareCodeStates = new CompareCodeStatesHandler(preparation, codeStates, diffs);
        this.loadCodeStates = new LoadCodeStatesHandler(codeStates, new GitRepositoryStatesAdapter());
        this.checkCodeState = new CheckCodeStateHandler(codeStates, new GitRepositoryStatesAdapter());
        final NativePathDialogAdapter pathDialog = new NativePathDialogAdapter();
        this.choosePath = new ChoosePathHandler(pathDialog);
        this.checkPathDialog = new CheckPathDialogHandler(pathDialog);
        final ApplicationFilesService applicationFiles = new ApplicationFilesService(preparation, new TextFileAdapter());
        this.loadApplicationFiles = new LoadApplicationFilesHandler(applicationFiles);
        this.readApplicationFile = new ReadApplicationFileHandler(applicationFiles);
        this.clearCopies = new ClearCopiesHandler(preparation, new GitStateCopiesAdapter(), Clock.systemUTC());
        this.compileSources = new CompileSourcesHandler(new EcjSourceCompilationAdapter());
        final TextFileAdapter textFiles = new TextFileAdapter();
        final SourceFileAdapter sourceFiles = new SourceFileAdapter();
        final WorkspaceSnapshotService snapshots = new WorkspaceSnapshotService(new YamlWorkspaceAdapter(), textFiles,
            new ModelExportReaderAdapter(), new SystemExportReaderAdapter(), new RunRecordAdapter(),
            new GitWorkspaceRepositoryAdapter());
        final ViewAssemblyService views = new ViewAssemblyService(textFiles, sourceFiles);
        final AnalysisViewService analyses = new AnalysisViewService(snapshots, preparation, analysis);
        final CorrectionService corrections = new CorrectionService(snapshots, new YamlConfigurationAdapter(),
            new YamlConfigurationEditAdapter(), analyses);
        final StateSnapshotService states = new StateSnapshotService(snapshots, new GitWorkspaceRepositoryAdapter(),
            diffs);
        this.loadView = new LoadViewHandler(snapshots, views, states);
        this.loadFixOptions = new LoadFixOptionsHandler(corrections);
        this.loadAnalysis = new LoadAnalysisViewHandler(analyses);
        final RulesService rules = new RulesService(snapshots, preparation, documentation,
            new YamlConfigurationEditAdapter());
        this.loadConfiguration = new LoadConfigurationViewHandler(rules);
        this.previewRuleChange = new PreviewRuleChangeHandler(rules);
        this.changeRules = new ChangeRulesHandler(rules);
        final AccessCorrectionService access = new AccessCorrectionService(snapshots,
            new YamlConfigurationEditAdapter(), rules, new UseCaseViewsService(new AdapterCodeAdapter()));
        this.loadAccessOptions = new LoadAccessOptionsHandler(access);
        this.previewAccess = new PreviewAccessHandler(access);
        this.setAccess = new SetAccessHandler(access);
        final RecordingService recording = new RecordingService(snapshots, new GitWorkspaceRepositoryAdapter(),
            new GitRecordingAdapter(), new YamlWorkspaceEditAdapter());
        final SettingsService settings = new SettingsService(snapshots, new YamlWorkspaceEditAdapter(), recording,
            new UserSettingsAdapter());
        this.recordState = new RecordStateHandler(recording);
        this.loadSettings = new LoadSettingsHandler(settings);
        this.changeSettings = new ChangeSettingsHandler(settings);
        final PendingChangesService pending = new PendingChangesService(snapshots, new GitWorkspaceRepositoryAdapter(),
            new YamlConfigurationEditAdapter(), new GitRecordingAdapter());
        this.loadPendingChanges = new LoadPendingChangesHandler(pending);
        this.discardChanges = new DiscardChangesHandler(pending);
        this.commitChanges = new CommitChangesHandler(pending);
        this.loadHistory = new LoadHistoryHandler(new HistoryService(states, new GitHistoryAdapter(),
            new GitRecordingAdapter()));
        this.loadComparison = new LoadComparisonHandler(new ComparisonService(states, diffs));
        final CodeChangesService codeChanges = new CodeChangesService(states, new GitWorkspaceRepositoryAdapter(),
            new GitCodeChangesAdapter());
        this.loadCodeChanges = new LoadCodeChangesHandler(codeChanges);
        this.loadCodeDiff = new LoadCodeDiffHandler(codeChanges);
        final WizardService wizard = new WizardService(new ProjectFolderAdapter(), new MavenProjectStructureAdapter(),
            new GitRemoteRepositoryAdapter(), new ProcessBuildAdapter(), new YamlWorkspaceAdapter(),
            new YamlWorkspaceEditAdapter(), new GitWorkspaceRepositoryAdapter(), new GitRecordingAdapter(),
            new YamlConfigurationEditAdapter(), snapshots, preparation, analysis);
        this.inspectSources = new InspectSourcesHandler(wizard);
        this.testBuildCommand = new TestBuildCommandHandler(wizard);
        this.saveWorkspace = new SaveWorkspaceHandler(wizard);
        this.generateConfiguration = new GenerateConfigurationHandler(wizard);
        this.previewCorrection = new PreviewCorrectionHandler(corrections);
        this.correctAssignment = new CorrectAssignmentHandler(corrections);
        this.quickRun = new QuickRunHandler(preparation, documentation, new YamlConfigurationAdapter());
        this.startAnalysis = new StartAnalysisHandler(analyses);
        this.openWorkspace = new OpenWorkspaceHandler(snapshots, views, rules::prepareInBackground);
        this.readSourceFile = new ReadSourceFileHandler(snapshots, sourceFiles, textFiles);
        this.openInIde = new OpenInIdeHandler(snapshots, sourceFiles, textFiles, new UserSettingsAdapter(),
            new ProcessIdeLauncherAdapter());
    }

    /**
     * Returns the wired use case that loads a view of the open workspace, for the web UI.
     *
     * @return the use case
     */
    public LoadViewUseCase loadView() {
        return loadView;
    }

    /**
     * Returns the wired use case that opens a workspace for the web UI.
     *
     * @return the use case
     */
    public OpenWorkspaceUseCase openWorkspace() {
        return openWorkspace;
    }

    /**
     * Returns the wired use case that previews a correction, for the web UI.
     *
     * @return the use case
     */
    public PreviewCorrectionUseCase previewCorrection() {
        return previewCorrection;
    }

    /**
     * Returns the wired use case that saves a correction, for the web UI.
     *
     * @return the use case
     */
    public CorrectAssignmentUseCase correctAssignment() {
        return correctAssignment;
    }

    /**
     * Returns the wired use case that runs one application quickly after a correction, for the web UI.
     *
     * @return the use case
     */
    public QuickRunUseCase quickRun() {
        return quickRun;
    }

    /**
     * Returns the wired use case that loads the options to correct a type, for the web UI.
     *
     * @return the use case
     */
    public LoadFixOptionsUseCase loadFixOptions() {
        return loadFixOptions;
    }

    /**
     * Returns the wired use case that loads the last analysis of an application, for the web UI.
     *
     * @return the use case
     */
    public LoadAnalysisViewUseCase loadAnalysis() {
        return loadAnalysis;
    }

    /**
     * Returns the wired use case that records the state of the workspace as a commit, for the web UI.
     *
     * @return the use case
     */
    public RecordStateUseCase recordState() {
        return recordState;
    }

    /**
     * Returns the wired use case that loads the settings of the web UI, for the web UI.
     *
     * @return the use case
     */
    public LoadSettingsUseCase loadSettings() {
        return loadSettings;
    }

    /**
     * Returns the wired use case that saves the settings of the web UI, for the web UI.
     *
     * @return the use case
     */
    public ChangeSettingsUseCase changeSettings() {
        return changeSettings;
    }

    /**
     * Returns the wired use case that loads uncommitted changes of a configuration, for the web UI.
     *
     * @return the use case
     */
    public LoadPendingChangesUseCase loadPendingChanges() {
        return loadPendingChanges;
    }

    /**
     * Returns the wired use case that discards uncommitted changes of a configuration, for the web UI.
     *
     * @return the use case
     */
    public DiscardChangesUseCase discardChanges() {
        return discardChanges;
    }

    /**
     * Returns the wired use case that commits uncommitted changes of a configuration without a run, for the web UI.
     *
     * @return the use case
     */
    public CommitChangesUseCase commitChanges() {
        return commitChanges;
    }

    /**
     * Returns the wired use case that loads the history of an application, for the web UI.
     *
     * @return the use case
     */
    public LoadHistoryUseCase loadHistory() {
        return loadHistory;
    }

    /**
     * Returns the wired use case that compares two states of an application, for the web UI.
     *
     * @return the use case
     */
    public LoadComparisonUseCase loadComparison() {
        return loadComparison;
    }

    /**
     * Returns the wired use case that loads the changes of the code of the projects between two states, for the web
     * UI.
     *
     * @return the use case
     */
    public LoadCodeChangesUseCase loadCodeChanges() {
        return loadCodeChanges;
    }

    /**
     * Returns the wired use case that loads the difference of one file of a project between two states, for the
     * web UI.
     *
     * @return the use case
     */
    public LoadCodeDiffUseCase loadCodeDiff() {
        return loadCodeDiff;
    }

    /**
     * Returns the wired use case of the wizard that looks at the sources, for the web UI.
     *
     * @return the use case
     */
    public InspectSourcesUseCase inspectSources() {
        return inspectSources;
    }

    /**
     * Returns the wired use case of the wizard that tries a build command, for the web UI.
     *
     * @return the use case
     */
    public TestBuildCommandUseCase testBuildCommand() {
        return testBuildCommand;
    }

    /**
     * Returns the wired use case of the wizard that writes the workspace file, for the web UI.
     *
     * @return the use case
     */
    public SaveWorkspaceUseCase saveWorkspace() {
        return saveWorkspace;
    }

    /**
     * Returns the wired use case of the wizard that writes the first configuration of an application, for the web UI.
     *
     * @return the use case
     */
    public GenerateConfigurationUseCase generateConfiguration() {
        return generateConfiguration;
    }

    /**
     * Returns the wired use case that loads the port methods through which a use case reaches a table, for the web
     * UI.
     *
     * @return the use case
     */
    public LoadAccessOptionsUseCase loadAccessOptions() {
        return loadAccessOptions;
    }

    /**
     * Returns the wired use case that previews setting the access of a port method to a table, for the web UI.
     *
     * @return the use case
     */
    public PreviewAccessUseCase previewAccess() {
        return previewAccess;
    }

    /**
     * Returns the wired use case that saves the access of a port method to a table, for the web UI.
     *
     * @return the use case
     */
    public SetAccessUseCase setAccess() {
        return setAccess;
    }

    /**
     * Returns the wired use case that loads rules and parts of an application, for the web UI.
     *
     * @return the use case
     */
    public LoadConfigurationViewUseCase loadConfiguration() {
        return loadConfiguration;
    }

    /**
     * Returns the wired use case that previews a change of rules or parts, for the web UI.
     *
     * @return the use case
     */
    public PreviewRuleChangeUseCase previewRuleChange() {
        return previewRuleChange;
    }

    /**
     * Returns the wired use case that saves a change of rules or parts, for the web UI.
     *
     * @return the use case
     */
    public ChangeRulesUseCase changeRules() {
        return changeRules;
    }

    /**
     * Returns the wired use case that analyses an application of the open workspace, for the web UI.
     *
     * @return the use case
     */
    public StartAnalysisUseCase startAnalysis() {
        return startAnalysis;
    }

    /**
     * Returns the wired use case that reads the source of a type of the open workspace, for the web UI.
     *
     * @return the use case
     */
    public ReadSourceFileUseCase readSourceFile() {
        return readSourceFile;
    }

    /**
     * Returns the wired use case that opens the source of a type of the open workspace in a development environment,
     * for the web UI.
     *
     * @return the use case
     */
    public OpenInIdeUseCase openInIde() {
        return openInIde;
    }

    /**
     * Returns the wired use case that compiles the sources of a project for a goal, for primary adapters.
     *
     * @return the use case
     */
    public CompileSourcesUseCase compileSources() {
        return compileSources;
    }

    /**
     * Returns the wired use case that runs a workspace, for primary adapters.
     *
     * @return the use case
     */
    public RunWorkspaceUseCase runWorkspace() {
        return runWorkspace;
    }

    /**
     * Returns the wired use case that compares two model exports, for primary adapters.
     *
     * @return the use case
     */
    public CompareModelsUseCase compareModels() {
        return compareModels;
    }

    /**
     * Returns the wired use case that compares two states of a workspace, for primary adapters.
     *
     * @return the use case
     */
    public CompareWorkspaceUseCase compareWorkspace() {
        return compareWorkspace;
    }

    /**
     * Returns the wired use case that compares two states of the code of an application, for primary adapters.
     *
     * @return the use case
     */
    public CompareCodeStatesUseCase compareCodeStates() {
        return compareCodeStates;
    }

    /**
     * Returns the wired use case that lists and removes copies of states, for primary adapters.
     *
     * @return the use case
     */
    public ClearCopiesUseCase clearCopies() {
        return clearCopies;
    }

    /**
     * Returns the wired use case that lists the states of the code of an application to choose from, for primary
     * adapters.
     *
     * @return the use case
     */
    public LoadCodeStatesUseCase loadCodeStates() {
        return loadCodeStates;
    }

    /**
     * Returns the wired use case that checks a state of the code as typed, for primary adapters.
     *
     * @return the use case
     */
    public CheckCodeStateUseCase checkCodeState() {
        return checkCodeState;
    }

    /**
     * Returns the wired use case that opens the dialog of the operating system for a folder or file, for primary
     * adapters.
     *
     * @return the use case
     */
    public ChoosePathUseCase choosePath() {
        return choosePath;
    }

    /**
     * Returns the wired use case that lists and reads the files of an application to look at, for primary adapters.
     *
     * @return the use case
     */
    public LoadApplicationFilesUseCase loadApplicationFiles() {
        return loadApplicationFiles;
    }

    /**
     * Returns the wired use case that reads one of the listed files of an application, for primary adapters.
     *
     * @return the use case
     */
    public ReadApplicationFileUseCase readApplicationFile() {
        return readApplicationFile;
    }

    /**
     * Returns the wired use case that tells whether the dialog of the operating system can be offered, for primary
     * adapters.
     *
     * @return the use case
     */
    public CheckPathDialogUseCase checkPathDialog() {
        return checkPathDialog;
    }

    /**
     * Returns the wired use case that proposes the configuration of one application, for primary adapters.
     *
     * @return the use case
     */
    public AnalyzeApplicationUseCase analyzeApplication() {
        return analyzeApplication;
    }

    /**
     * Returns the wired use case that proposes the configurations of the applications of a workspace, for primary
     * adapters.
     *
     * @return the use case
     */
    public AnalyzeWorkspaceUseCase analyzeWorkspace() {
        return analyzeWorkspace;
    }

    /**
     * Returns the wired use case that builds the architecture model, for primary adapters.
     *
     * @return the use case
     */
    public BuildArchitectureModelUseCase buildArchitectureModel() {
        return buildModel;
    }

    /**
     * Returns the wired use case that renders diagrams and report, for primary adapters.
     *
     * @return the use case
     */
    public GenerateDiagramsUseCase generateDiagrams() {
        return generateDiagrams;
    }

    /**
     * Builds the model and writes all outputs.
     *
     * @param request the request
     * @return written files and findings
     */
    public GenerationResult run(final DddlensRequest request) {
        final AnalysisInput input = input(request);
        final BuildModelResult model = buildModel.execute(
            new BuildModelCommand(request.configFile(), input, request.strict()));
        return generateDiagrams.execute(new GenerateDiagramsCommand(model, input, request.outputDirectory()));
    }

    /**
     * Builds the architecture model only.
     *
     * @param request the request
     * @return model and configuration
     */
    public BuildModelResult buildModel(final DddlensRequest request) {
        return buildModel.execute(new BuildModelCommand(request.configFile(), input(request), request.strict()));
    }

    /**
     * Returns the version of this dddlens build, from the resource written by the build.
     *
     * @return the version, {@code unknown} if the resource is missing
     */
    public static String version() {
        try (InputStream in = DddlensRunner.class.getResourceAsStream("dddlens-version.properties")) {
            if (in == null) {
                return UNKNOWN_VERSION;
            }
            final Properties properties = new Properties();
            properties.load(in);
            final String version = properties.getProperty("version", UNKNOWN_VERSION);
            return version.isBlank() || version.startsWith("${") ? UNKNOWN_VERSION : version;
        } catch (final IOException e) {
            return UNKNOWN_VERSION;
        }
    }

    private static AnalysisInput input(final DddlensRequest request) {
        return new AnalysisInput(request.analysisEntries(), request.classpath())
            .withApplication(request.applicationName(), request.applicationVersion());
    }
}
