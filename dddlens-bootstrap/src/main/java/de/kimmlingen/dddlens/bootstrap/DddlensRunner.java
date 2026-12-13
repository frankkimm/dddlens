package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.adapter.out.api.ApiTextAdapter;
import de.kimmlingen.dddlens.adapter.out.api.FrontendFolderAdapter;
import de.kimmlingen.dddlens.adapter.out.bpmn.BpmnProcessModelAdapter;
import de.kimmlingen.dddlens.adapter.out.git.DeploymentSourcesAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitCheckoutAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitCodeChangesAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitHistoryAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitProjectRevisionAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitRecordingAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitRemoteRepositoryAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitRepositoryStatesAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitStateCopiesAdapter;
import de.kimmlingen.dddlens.adapter.out.git.GitWorkspaceRepositoryAdapter;
import de.kimmlingen.dddlens.adapter.out.java.settings.ApplicationSettingsAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.MavenModulePomAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.MavenProjectStructureAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.adapter.out.maven.renderer.MimaRendererProvisionAdapter;
import de.kimmlingen.dddlens.adapter.out.plugins.ExtensionRegistry;
import de.kimmlingen.dddlens.adapter.out.plugins.LoadedExtension;
import de.kimmlingen.dddlens.adapter.out.process.MachineFolderAdapter;
import de.kimmlingen.dddlens.adapter.out.process.NativePathDialogAdapter;
import de.kimmlingen.dddlens.adapter.out.process.ProcessBuildAdapter;
import de.kimmlingen.dddlens.adapter.out.process.ProcessIdeLauncherAdapter;
import de.kimmlingen.dddlens.adapter.out.process.UserSettingsAdapter;
import de.kimmlingen.dddlens.adapter.out.profiles.application.HexagonalApplicationProfileAdapter;
import de.kimmlingen.dddlens.adapter.out.profiles.hexagonal.HexagonalProfileAdapter;
import de.kimmlingen.dddlens.adapter.out.profiles.layered.LayeredProfileAdapter;
import de.kimmlingen.dddlens.adapter.out.render.cache.FileImageCacheAdapter;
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
import de.kimmlingen.dddlens.adapter.out.render.pages.GeneratedPagesOutputAdapter;
import de.kimmlingen.dddlens.adapter.out.render.usecase.UseCaseDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlConfigurationAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlConfigurationEditAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlConfigurationWriterAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlRoleSourceAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlWorkspaceAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.YamlWorkspaceEditAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.deployment.CatalogExtensionsAdapter;
import de.kimmlingen.dddlens.adapter.out.yaml.deployment.DeploymentExtensionsAdapter;
import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationUseCase;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.application.analysis.service.AnalysisService;
import de.kimmlingen.dddlens.application.analysis.service.ContractDiscoveryService;
import de.kimmlingen.dddlens.application.analysis.usecase.AnalyzeApplicationHandler;
import de.kimmlingen.dddlens.application.analysis.usecase.AnalyzeWorkspaceHandler;
import de.kimmlingen.dddlens.application.comparison.port.in.CheckCodeStateUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.LoadCodeStatesUseCase;
import de.kimmlingen.dddlens.application.comparison.service.CodeStatesService;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.application.comparison.usecase.CheckCodeStateHandler;
import de.kimmlingen.dddlens.application.comparison.usecase.CompareCodeStatesHandler;
import de.kimmlingen.dddlens.application.comparison.usecase.CompareModelsHandler;
import de.kimmlingen.dddlens.application.comparison.usecase.CompareWorkspaceHandler;
import de.kimmlingen.dddlens.application.comparison.usecase.LoadCodeStatesHandler;
import de.kimmlingen.dddlens.application.correction.port.in.ChangeRulesUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.CorrectAssignmentUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.LoadAccessOptionsUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.LoadAnalysisViewUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.LoadConfigurationViewUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.LoadEffectiveConfigurationUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.LoadFixOptionsUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.PreviewAccessUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.PreviewCorrectionUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.PreviewRuleChangeUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.QuickRunUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.SetAccessUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.StartAnalysisUseCase;
import de.kimmlingen.dddlens.application.correction.service.AccessCorrectionService;
import de.kimmlingen.dddlens.application.correction.service.AnalysisViewService;
import de.kimmlingen.dddlens.application.correction.service.CorrectionService;
import de.kimmlingen.dddlens.application.correction.service.RulesService;
import de.kimmlingen.dddlens.application.correction.usecase.ChangeRulesHandler;
import de.kimmlingen.dddlens.application.correction.usecase.CorrectAssignmentHandler;
import de.kimmlingen.dddlens.application.correction.usecase.LoadAccessOptionsHandler;
import de.kimmlingen.dddlens.application.correction.usecase.LoadAnalysisViewHandler;
import de.kimmlingen.dddlens.application.correction.usecase.LoadConfigurationViewHandler;
import de.kimmlingen.dddlens.application.correction.usecase.LoadEffectiveConfigurationHandler;
import de.kimmlingen.dddlens.application.correction.usecase.LoadFixOptionsHandler;
import de.kimmlingen.dddlens.application.correction.usecase.PreviewAccessHandler;
import de.kimmlingen.dddlens.application.correction.usecase.PreviewCorrectionHandler;
import de.kimmlingen.dddlens.application.correction.usecase.PreviewRuleChangeHandler;
import de.kimmlingen.dddlens.application.correction.usecase.QuickRunHandler;
import de.kimmlingen.dddlens.application.correction.usecase.SetAccessHandler;
import de.kimmlingen.dddlens.application.correction.usecase.ShowEffectiveConfigurationHandler;
import de.kimmlingen.dddlens.application.correction.usecase.StartAnalysisHandler;
import de.kimmlingen.dddlens.application.deployment.service.DeploymentDiscoveryService;
import de.kimmlingen.dddlens.application.deployment.service.DeploymentService;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerateDiagramsCommand;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerateDiagramsUseCase;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramPageService;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramRenderingService;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramSelectionService;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationPagesService;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.diagrams.service.ImageRenderingService;
import de.kimmlingen.dddlens.application.diagrams.service.UseCaseViewsService;
import de.kimmlingen.dddlens.application.diagrams.usecase.GenerateDiagramsHandler;
import de.kimmlingen.dddlens.application.exploration.port.in.LoadApplicationFilesUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.LoadViewUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.OpenInIdeUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.OpenWorkspaceUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadApplicationFileUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.FetchChartDependenciesUseCase;
import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.exploration.service.ApplicationFilesService;
import de.kimmlingen.dddlens.application.exploration.service.DeploymentSourceLocator;
import de.kimmlingen.dddlens.application.exploration.service.StateSnapshotService;
import de.kimmlingen.dddlens.application.exploration.service.ViewAssemblyService;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.exploration.usecase.LoadApplicationFilesHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.LoadViewHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.ManageMachineHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.OpenInIdeHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.OpenWorkspaceHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.ReadApplicationFileHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.ReadSourceFileHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.FetchChartDependenciesHandler;
import de.kimmlingen.dddlens.application.frontend.service.FrontendAnalysisService;
import de.kimmlingen.dddlens.application.history.port.in.LoadCodeChangesUseCase;
import de.kimmlingen.dddlens.application.history.port.in.LoadCodeDiffUseCase;
import de.kimmlingen.dddlens.application.history.port.in.LoadComparisonUseCase;
import de.kimmlingen.dddlens.application.history.port.in.LoadHistoryUseCase;
import de.kimmlingen.dddlens.application.history.service.CodeChangesService;
import de.kimmlingen.dddlens.application.history.service.ComparisonService;
import de.kimmlingen.dddlens.application.history.service.HistoryService;
import de.kimmlingen.dddlens.application.history.usecase.LoadCodeChangesHandler;
import de.kimmlingen.dddlens.application.history.usecase.LoadCodeDiffHandler;
import de.kimmlingen.dddlens.application.history.usecase.LoadComparisonHandler;
import de.kimmlingen.dddlens.application.history.usecase.LoadHistoryHandler;
import de.kimmlingen.dddlens.application.process.service.ProcessAnalysisService;
import de.kimmlingen.dddlens.application.recording.port.in.ChangeSettingsUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.CommitChangesUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.DiscardChangesUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.LoadPendingChangesUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.LoadSettingsUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.RecordStateUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.SetPrefixUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.AddProcessSourceUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.AssignChannelUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.AssignDeploymentUseCase;
import de.kimmlingen.dddlens.application.recording.port.in.DeclareExternalChannelUseCase;
import de.kimmlingen.dddlens.application.recording.service.ChannelDeclarationService;
import de.kimmlingen.dddlens.application.recording.service.ProcessSourceService;
import de.kimmlingen.dddlens.application.correction.port.in.AssignProcessMessageUseCase;
import de.kimmlingen.dddlens.application.correction.service.ProcessMessageService;
import de.kimmlingen.dddlens.application.correction.usecase.AssignProcessMessageHandler;
import de.kimmlingen.dddlens.application.recording.usecase.AddProcessSourceHandler;
import de.kimmlingen.dddlens.application.recording.usecase.AssignChannelHandler;
import de.kimmlingen.dddlens.application.recording.usecase.AssignDeploymentHandler;
import de.kimmlingen.dddlens.application.recording.usecase.DeclareExternalChannelHandler;
import de.kimmlingen.dddlens.application.recording.service.PendingChangesService;
import de.kimmlingen.dddlens.application.recording.service.PrefixService;
import de.kimmlingen.dddlens.application.recording.service.RecordingService;
import de.kimmlingen.dddlens.application.recording.service.SettingsService;
import de.kimmlingen.dddlens.application.recording.usecase.ChangeSettingsHandler;
import de.kimmlingen.dddlens.application.recording.usecase.CommitChangesHandler;
import de.kimmlingen.dddlens.application.recording.usecase.DiscardChangesHandler;
import de.kimmlingen.dddlens.application.recording.usecase.LoadPendingChangesHandler;
import de.kimmlingen.dddlens.application.recording.usecase.LoadSettingsHandler;
import de.kimmlingen.dddlens.application.recording.usecase.RecordStateHandler;
import de.kimmlingen.dddlens.application.recording.usecase.SetPrefixHandler;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildArchitectureModelUseCase;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelCommand;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.rolemodel.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.rolemodel.usecase.BuildArchitectureModelHandler;
import de.kimmlingen.dddlens.application.wizard.port.in.CheckPathDialogUseCase;
import de.kimmlingen.dddlens.application.wizard.port.in.ChoosePathUseCase;
import de.kimmlingen.dddlens.application.wizard.port.in.GenerateConfigurationUseCase;
import de.kimmlingen.dddlens.application.wizard.port.in.InspectSourcesUseCase;
import de.kimmlingen.dddlens.application.wizard.port.in.SaveWorkspaceUseCase;
import de.kimmlingen.dddlens.application.wizard.port.in.TestBuildCommandUseCase;
import de.kimmlingen.dddlens.application.wizard.service.WizardService;
import de.kimmlingen.dddlens.application.wizard.usecase.CheckPathDialogHandler;
import de.kimmlingen.dddlens.application.wizard.usecase.ChoosePathHandler;
import de.kimmlingen.dddlens.application.wizard.usecase.GenerateConfigurationHandler;
import de.kimmlingen.dddlens.application.wizard.usecase.InspectSourcesHandler;
import de.kimmlingen.dddlens.application.wizard.usecase.SaveWorkspaceHandler;
import de.kimmlingen.dddlens.application.wizard.usecase.TestBuildCommandHandler;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.CollectCodeFactsUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.CompileSourcesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.workspace.service.ProjectInputService;
import de.kimmlingen.dddlens.application.workspace.service.SystemOverviewService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePagesService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.usecase.ClearCopiesHandler;
import de.kimmlingen.dddlens.application.workspace.usecase.CollectCodeFactsHandler;
import de.kimmlingen.dddlens.application.workspace.usecase.CompileSourcesHandler;
import de.kimmlingen.dddlens.application.workspace.usecase.RunWorkspaceHandler;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.system.AnticorruptionLayerRule;
import de.kimmlingen.dddlens.domain.system.ConformistRule;
import de.kimmlingen.dddlens.domain.system.SystemAssembler;
import de.kimmlingen.dddlens.spi.ApiDescriptionExtension;
import de.kimmlingen.dddlens.spi.ExportExtension;
import de.kimmlingen.dddlens.spi.FrontendLanguageExtension;
import de.kimmlingen.dddlens.spi.LanguageExtension;
import de.kimmlingen.dddlens.spi.PageFormatExtension;
import de.kimmlingen.dddlens.spi.ProcessModelExtension;
import de.kimmlingen.dddlens.spi.RoleSourceExtension;
import de.kimmlingen.dddlens.spi.catalog.CatalogExtension;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Properties;

/**
 * Composition root of dddlens: wires all adapters and use cases. Primary adapters take the wired use cases from here;
 * {@link #run} and {@link #buildModel} call them in sequence for programmatic use and the acceptance tests.
 */
public final class DddlensRunner {

    /** Version shown when the build did not record one. */
    static final String UNKNOWN_VERSION = "unknown";

    /** Format of the exports; a comparison reads earlier exports in it back. */
    private static final String JSON_EXPORT = "json";

    private final BuildArchitectureModelUseCase buildModel;

    private final GenerateDiagramsUseCase generateDiagrams;

    private final RunWorkspaceUseCase runWorkspace;

    private final CompareModelsUseCase compareModels;

    private final CompareWorkspaceUseCase compareWorkspace;

    private final CompareCodeStatesUseCase compareCodeStates;

    private final ClearCopiesUseCase clearCopies;
    private final ShowEffectiveConfigurationUseCase showEffectiveConfiguration;

    private final LoadCodeStatesUseCase loadCodeStates;

    private final CheckCodeStateUseCase checkCodeState;

    private final ChoosePathUseCase choosePath;

    private final LoadApplicationFilesUseCase loadApplicationFiles;

    private final ReadApplicationFileUseCase readApplicationFile;

    private final CheckPathDialogUseCase checkPathDialog;

    private final AnalyzeApplicationUseCase analyzeApplication;

    private final AnalyzeWorkspaceUseCase analyzeWorkspace;

    private final CompileSourcesUseCase compileSources;

    private final CollectCodeFactsUseCase collectCodeFacts = new CollectCodeFactsHandler();

    private final List<ExtensionInfo> extensions;

    private final LoadViewUseCase loadView;

    private final OpenWorkspaceUseCase openWorkspace;

    private final ReadSourceFileUseCase readSourceFile;
    private final FetchChartDependenciesUseCase fetchChartDependencies;
    private final OpenInIdeUseCase openInIde;
    private final ManageMachineUseCase manageMachine = machine();

    private final PreviewCorrectionUseCase previewCorrection;

    private final CorrectAssignmentUseCase correctAssignment;

    private final QuickRunUseCase quickRun;

    private final StartAnalysisUseCase startAnalysis;

    private final LoadFixOptionsUseCase loadFixOptions;

    private final LoadAnalysisViewUseCase loadAnalysis;

    private final LoadConfigurationViewUseCase loadConfiguration;
    private final LoadEffectiveConfigurationUseCase loadEffectiveConfiguration;
    private final SetPrefixUseCase setPrefix;
    private final AssignChannelUseCase assignChannel;
    private final DeclareExternalChannelUseCase declareExternalChannel;
    private final AddProcessSourceUseCase addProcessSource;
    private final AssignProcessMessageUseCase assignProcessMessage;
    private final AssignDeploymentUseCase assignDeployment;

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
     * Prepares the process at its start, before anything is fetched or cached: the central folder of dddlens
     * ({@code DDDLENS_HOME}, else the settings of this computer, else {@code ~/.dddlens}), the local Maven repository
     * of the settings and the caches of the native libraries below that folder. The command line and the web UI call
     * it first.
     */
    public static void prepareMachine() {
        UserSettingsAdapter.applyAtStart();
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
        this(artifactResolution, renderers, furtherProfiles, PluginSettings.NONE);
    }

    /**
     * Wires the default adapters with further extensions of the user and without the extensions the user switched
     * off.
     *
     * @param plugins extensions to load and to switch off
     */
    public DddlensRunner(final PluginSettings plugins) {
        this(new MimaArtifactResolutionAdapter(), plugins);
    }

    /**
     * Wires the default adapters with another resolution of artifacts and the extensions of the user.
     *
     * @param artifactResolution resolution of artifacts for workspace runs and for the extensions
     * @param plugins            extensions to load and to switch off
     */
    public DddlensRunner(final ArtifactResolutionPort artifactResolution, final PluginSettings plugins) {
        this(artifactResolution, new MimaRendererProvisionAdapter(artifactResolution, RepositorySettings.DEFAULT),
            List.of(), plugins);
    }

    /**
     * Wires the adapters with further profiles and the extensions of the user.
     *
     * @param artifactResolution resolution of artifacts for workspace runs and for the extensions
     * @param renderers          provision of the renderers of images
     * @param furtherProfiles    profiles in addition to those of dddlens
     * @param plugins            extensions to load and to switch off
     * @throws de.kimmlingen.dddlens.spi.ExtensionException if an extension cannot be loaded or a switched off one
     *     is unknown
     */
    public DddlensRunner(final ArtifactResolutionPort artifactResolution, final RendererProvisionPort renderers,
            final List<ArchitectureProfilePort> furtherProfiles, final PluginSettings plugins) {
        // One image rendering for all applications and the system, so that each renderer is provided once.
        final ImageRenderingService images = new ImageRenderingService(renderers, version(),
            new FileImageCacheAdapter());
        final DiagramPageService pages = new DiagramPageService(new MarkdownDiagramPageAdapter(),
            new HtmlImagesPageAdapter());
        final ExtensionRegistry extensions = PluginLoading.registry(plugins == null ? PluginSettings.NONE : plugins,
            artifactResolution, DddlensRunner.class.getClassLoader(), version());
        final LanguageExtension language = extensions.extension(LanguageExtension.class, "java");
        final TechnologyHints hints = language.hints();
        final List<ArchitectureProfilePort> profiles = new ArrayList<>(List.of(new HexagonalProfileAdapter(hints),
            new HexagonalApplicationProfileAdapter(hints), new LayeredProfileAdapter(hints)));
        profiles.addAll(furtherProfiles);
        final ExportExtension exports = extensions.extension(ExportExtension.class, JSON_EXPORT);
        final ModelExportPort modelExports = new CombinedModelExport(exports.modelExport(),
            extensions.extensions(ExportExtension.class).stream().filter(format -> format != exports)
                .map(ExportExtension::modelExport).filter(Objects::nonNull).toList());
        final List<RoleSourcePort> roleSources = new ArrayList<>(extensions.extensions(RoleSourceExtension.class));
        roleSources.add(new YamlRoleSourceAdapter());
        final DiagramRenderingService rendering = new DiagramRenderingService(new DiagramSelectionService(),
            language.enhancement(),
            language.wovenSequences(language.adapterCode()),
            new ModelSequenceDiagramAdapter(language.adapterCode()),
            new AdapterDiagramAdapter(), new RenderAdapter(), new UseCaseViewsService(language.adapterCode(), hints),
            new UseCaseDiagramAdapter(), new ModuleDiagramAdapter());
        final DocumentationPagesService documentationPages = new DocumentationPagesService(
            List.copyOf(extensions.extensions(PageFormatExtension.class)),
            new GeneratedPagesOutputAdapter()).withSourceFiles(language.sourceFiles()::locate);
        final DocumentationService documentation = new DocumentationService(new YamlConfigurationAdapter(),
            language.typeInventory(),
            new ModelAssemblyService(roleSources, new MavenModulePomAdapter(), hints, profiles),
            new AdapterModelService(language.adapterSource(), language.schema(), language.settings()), rendering,
            new ReportAdapter(extensions::extensionsFound), modelExports, new FileOutputAdapter(), version(), images,
            pages, documentationPages).withProcesses(new ProcessAnalysisService(new BpmnProcessModelAdapter(
                List.copyOf(extensions.extensions(ProcessModelExtension.class)))));
        this.buildModel = new BuildArchitectureModelHandler(documentation);
        this.generateDiagrams = new GenerateDiagramsHandler(documentation);
        final WorkspacePreparationService preparation = new WorkspacePreparationService(new YamlWorkspaceAdapter(),
            new ProcessBuildAdapter(), artifactResolution, new ProjectInputService(new MavenProjectStructureAdapter(),
                language.sourceCompilation(), artifactResolution), new GitCheckoutAdapter(),
            new GitProjectRevisionAdapter());
        this.runWorkspace = new RunWorkspaceHandler(preparation, documentation, new WorkspaceIndexAdapter(),
            new SystemOverviewService(
                new SystemAssembler(List.of(new ConformistRule(), new AnticorruptionLayerRule())),
                new SystemDiagramAdapter(), new SystemReportAdapter(), exports.systemExport(), images, pages,
                new DeploymentService(new DeploymentSourcesAdapter(new GitCheckoutAdapter()),
                    new DeploymentExtensionsAdapter(extensions.extensions(DeploymentExtension.class),
                        extensions.unavailable(YamlWorkspaceAdapter.DEPLOYMENT_MODULE)),
                    new CatalogExtensionsAdapter(extensions.extensions(CatalogExtension.class)),
                    language::environmentNames, hints.managementPaths())),
            new WorkspacePagesService(documentationPages), version(), exports.runRecord(),
            new FrontendAnalysisService(extensions.extensions(FrontendLanguageExtension.class),
                extensions.extensions(ApiDescriptionExtension.class), new ApiTextAdapter(), artifactResolution,
                new GitCheckoutAdapter()));
        final AnalysisService analysis = new AnalysisService(documentation, new YamlConfigurationAdapter(),
            roleSources, profiles, new YamlConfigurationWriterAdapter(), new AnalysisReportAdapter(),
            exports.analysisExport(), new TextFileAdapter(), language.schema(), version());
        this.analyzeApplication = new AnalyzeApplicationHandler(analysis);
        final ContractDiscoveryService contractDiscovery = new ContractDiscoveryService(new ApiTextAdapter());
        final DeploymentDiscoveryService deploymentDiscovery = new DeploymentDiscoveryService(
            new DeploymentSourcesAdapter(new GitCheckoutAdapter()),
            new DeploymentExtensionsAdapter(extensions.extensions(DeploymentExtension.class),
                extensions.unavailable(YamlWorkspaceAdapter.DEPLOYMENT_MODULE)));
        this.analyzeWorkspace = new AnalyzeWorkspaceHandler(preparation, analysis,
            new FrontendFolderAdapter(new ApplicationSettingsAdapter()), contractDiscovery, deploymentDiscovery);
        final DiffService diffs = new DiffService(exports.modelReader(), exports.systemReader(),
            new TextFileAdapter(), new DiffReportAdapter(), exports.diffExport());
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
        this.showEffectiveConfiguration = new ShowEffectiveConfigurationHandler(preparation, documentation);
        this.compileSources = new CompileSourcesHandler(language.sourceCompilation());
        final TextFileAdapter textFiles = new TextFileAdapter();
        final SourceFilePort sourceFiles = language.sourceFiles();
        final WorkspaceSnapshotService snapshots = new WorkspaceSnapshotService(new YamlWorkspaceAdapter(), textFiles,
            exports.modelReader(), exports.systemReader(), exports.runRecord(),
            new GitWorkspaceRepositoryAdapter());
        final DeploymentSourceLocator copies = new DeploymentSourceLocator(new DeploymentSourcesAdapter(
            new GitCheckoutAdapter()));
        final ViewAssemblyService views = new ViewAssemblyService(textFiles, sourceFiles, copies);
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
        this.loadEffectiveConfiguration = new LoadEffectiveConfigurationHandler(rules);
        this.previewRuleChange = new PreviewRuleChangeHandler(rules);
        this.changeRules = new ChangeRulesHandler(rules);
        final AccessCorrectionService access = new AccessCorrectionService(snapshots,
            new YamlConfigurationEditAdapter(), rules, new UseCaseViewsService(language.adapterCode(), hints));
        this.loadAccessOptions = new LoadAccessOptionsHandler(access);
        this.previewAccess = new PreviewAccessHandler(access);
        this.setAccess = new SetAccessHandler(access);
        final RecordingService recording = new RecordingService(snapshots, new GitWorkspaceRepositoryAdapter(),
            new GitRecordingAdapter(), new YamlWorkspaceEditAdapter());
        final SettingsService settings = new SettingsService(snapshots, new YamlWorkspaceEditAdapter(), recording,
            new UserSettingsAdapter());
        this.recordState = new RecordStateHandler(recording);
        this.setPrefix = new SetPrefixHandler(new PrefixService(snapshots, new YamlWorkspaceEditAdapter()));
        final ChannelDeclarationService channelDeclarations = new ChannelDeclarationService(snapshots,
            new YamlWorkspaceEditAdapter());
        this.assignChannel = new AssignChannelHandler(channelDeclarations);
        this.declareExternalChannel = new DeclareExternalChannelHandler(channelDeclarations);
        this.addProcessSource = new AddProcessSourceHandler(new ProcessSourceService(snapshots,
            new YamlWorkspaceEditAdapter()));
        this.assignProcessMessage = new AssignProcessMessageHandler(new ProcessMessageService(snapshots,
            new YamlConfigurationEditAdapter()));
        this.assignDeployment = new AssignDeploymentHandler(snapshots, new YamlWorkspaceEditAdapter());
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
            new YamlConfigurationEditAdapter(), snapshots, preparation, analysis,
            new FrontendFolderAdapter(new ApplicationSettingsAdapter()), contractDiscovery, deploymentDiscovery);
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
        this.fetchChartDependencies = new FetchChartDependenciesHandler(snapshots, copies,
            new DeploymentExtensionsAdapter(extensions.extensions(DeploymentExtension.class),
                extensions.unavailable(YamlWorkspaceAdapter.DEPLOYMENT_MODULE)));
        this.openInIde = new OpenInIdeHandler(snapshots, sourceFiles, textFiles, new UserSettingsAdapter(),
            new ProcessIdeLauncherAdapter(), copies);
        extensions.checkDisabled();
        this.extensions = extensions.loaded().stream().map(LoadedExtension::info).toList();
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
     * Returns the wired use case that loads the effective configuration of an application, for the web UI.
     *
     * @return the use case
     */
    public LoadEffectiveConfigurationUseCase loadEffectiveConfiguration() {
        return loadEffectiveConfiguration;
    }

    /**
     * Returns the wired use case that sets which application serves a prefix of a frontend, for the web UI.
     *
     * @return the use case
     */
    public SetPrefixUseCase setPrefix() {
        return setPrefix;
    }

    /**
     * Returns the wired use case that adds a further source of process models to an application, for the web UI.
     *
     * @return the use case
     */
    public AddProcessSourceUseCase addProcessSource() {
        return addProcessSource;
    }

    /**
     * Returns the use case that assigns a message of a process to a channel.
     *
     * @return the use case
     */
    public AssignProcessMessageUseCase assignProcessMessage() {
        return assignProcessMessage;
    }

    /**
     * Returns the wired use case that assigns a channel of the code to a contract channel, for the web UI.
     *
     * @return the use case
     */
    public AssignChannelUseCase assignChannel() {
        return assignChannel;
    }

    /**
     * Returns the wired use case that names images and charts of an application for its deliveries, for the web UI.
     *
     * @return the use case
     */
    public AssignDeploymentUseCase assignDeployment() {
        return assignDeployment;
    }

    /**
     * Returns the wired use case that declares a channel of an external system, for the web UI.
     *
     * @return the use case
     */
    public DeclareExternalChannelUseCase declareExternalChannel() {
        return declareExternalChannel;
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
     * Returns the use case that fetches the dependencies of a chart of the deliveries into its copy.
     *
     * @return the use case
     */
    public FetchChartDependenciesUseCase fetchChartDependencies() {
        return fetchChartDependencies;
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
     * Returns the wired use case that shows and changes the central folder of dddlens on this computer, for the web
     * UI.
     *
     * @return the use case
     */
    public ManageMachineUseCase manageMachine() {
        return manageMachine;
    }

    /**
     * Wires the use case for the central folder of dddlens on this computer; it needs no workspace, so the command
     * line uses it without a runner.
     *
     * @return the use case
     */
    public static ManageMachineUseCase machine() {
        return new ManageMachineHandler(new UserSettingsAdapter(), new MachineFolderAdapter());
    }

    /**
     * Returns the extensions the run found, enabled or not, sorted by identifier.
     *
     * @return the extensions
     */
    public List<ExtensionInfo> extensions() {
        return extensions;
    }

    /**
     * Reads the section {@code plugins} of a workspace file, before a runner is wired for it.
     *
     * @param workspaceFile the workspace file
     * @return the extensions it names
     * @throws de.kimmlingen.dddlens.application.error.DddlensException if the file cannot be read
     */
    public static PluginSettings plugins(final Path workspaceFile) {
        return new YamlWorkspaceAdapter().plugins(workspaceFile);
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
     * Returns the wired use case that collects the key figures of the code of a project for a goal, for primary
     * adapters.
     *
     * @return the use case
     */
    public CollectCodeFactsUseCase collectCodeFacts() {
        return collectCodeFacts;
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
     * Returns the wired use case that shows the effective configuration of the applications, for primary adapters.
     *
     * @return the use case
     */
    public ShowEffectiveConfigurationUseCase showEffectiveConfiguration() {
        return showEffectiveConfiguration;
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
