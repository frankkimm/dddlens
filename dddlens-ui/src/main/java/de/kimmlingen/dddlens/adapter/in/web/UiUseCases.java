package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.application.port.in.ChangeRulesUseCase;
import de.kimmlingen.dddlens.application.port.in.CheckCodeStateUseCase;
import de.kimmlingen.dddlens.application.port.in.ChoosePathUseCase;
import de.kimmlingen.dddlens.application.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.port.in.ChangeSettingsUseCase;
import de.kimmlingen.dddlens.application.port.in.CorrectAssignmentUseCase;
import de.kimmlingen.dddlens.application.port.in.CommitChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.CompareCodeStatesUseCase;
import de.kimmlingen.dddlens.application.port.in.DiscardChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.GenerateConfigurationUseCase;
import de.kimmlingen.dddlens.application.port.in.InspectSourcesUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadAccessOptionsUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadApplicationFilesUseCase;
import de.kimmlingen.dddlens.application.port.in.ReadApplicationFileUseCase;
import de.kimmlingen.dddlens.application.port.in.CheckPathDialogUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadAnalysisViewUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadCodeChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadCodeDiffUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadCodeStatesUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadComparisonUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadConfigurationViewUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadFixOptionsUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadHistoryUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadPendingChangesUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadSettingsUseCase;
import de.kimmlingen.dddlens.application.port.in.LoadViewUseCase;
import de.kimmlingen.dddlens.application.port.in.OpenInIdeUseCase;
import de.kimmlingen.dddlens.application.port.in.OpenWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.PreviewAccessUseCase;
import de.kimmlingen.dddlens.application.port.in.PreviewCorrectionUseCase;
import de.kimmlingen.dddlens.application.port.in.PreviewRuleChangeUseCase;
import de.kimmlingen.dddlens.application.port.in.QuickRunUseCase;
import de.kimmlingen.dddlens.application.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.port.in.RecordStateUseCase;
import de.kimmlingen.dddlens.application.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.SaveWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.SetAccessUseCase;
import de.kimmlingen.dddlens.application.port.in.StartAnalysisUseCase;
import de.kimmlingen.dddlens.application.port.in.TestBuildCommandUseCase;
import java.util.Objects;

/**
 * The use cases the web UI calls; every action of the browser goes through one of them.
 *
 * @param loadView          loads a view
 * @param openWorkspace     opens a workspace
 * @param readSourceFile    reads the source of a type
 * @param loadFixOptions    loads the options to correct a type
 * @param previewCorrection previews a correction
 * @param correctAssignment saves a correction
 * @param quickRun          runs an application quickly after a correction
 * @param loadAnalysis      loads the last analysis of an application
 * @param startAnalysis     analyses an application
 * @param loadConfiguration loads rules and parts of an application
 * @param previewRuleChange previews a change of rules or parts
 * @param changeRules       saves a change of rules or parts
 * @param runWorkspace      runs the workspace fully
 * @param recordState       records the state as a commit
 * @param loadSettings      loads the settings of the web UI
 * @param changeSettings    saves the settings of the web UI
 * @param loadPendingChanges loads uncommitted changes of a configuration
 * @param discardChanges    discards uncommitted changes of a configuration
 * @param commitChanges     commits uncommitted changes of a configuration without a run
 * @param loadCodeChanges   loads the changes of the code of the projects between two states
 * @param loadCodeDiff      loads the difference of one file of a project between two states
 * @param loadAccessOptions loads the port methods through which a use case reaches a table
 * @param previewAccess     previews setting the access of a port method to a table
 * @param setAccess         saves the access of a port method to a table
 * @param compareCodeStates compares two states of the code of an application; {@code null} if not offered
 * @param clearCopies       lists and removes the copies of states; {@code null} if not offered
 * @param loadCodeStates    lists the states of the code of an application to choose from; {@code null} if not offered
 * @param checkCodeState    checks a state of the code as typed; {@code null} if not offered
 * @param choosePath        opens the dialog of the operating system for a folder or file; {@code null} if not offered
 * @param loadApplicationFiles lists the files of an application to look at; {@code null} if not offered
 * @param readApplicationFile reads one of the listed files; {@code null} if not offered
 * @param checkPathDialog   tells whether the dialog of the operating system can be offered; {@code null} if not
 * @param openInIde         opens the source of a type in a development environment; {@code null} if not offered
 *                          offered
 */
public record UiUseCases(LoadViewUseCase loadView, OpenWorkspaceUseCase openWorkspace,
        ReadSourceFileUseCase readSourceFile, LoadFixOptionsUseCase loadFixOptions,
        PreviewCorrectionUseCase previewCorrection, CorrectAssignmentUseCase correctAssignment,
        QuickRunUseCase quickRun, LoadAnalysisViewUseCase loadAnalysis, StartAnalysisUseCase startAnalysis,
        LoadConfigurationViewUseCase loadConfiguration, PreviewRuleChangeUseCase previewRuleChange,
        ChangeRulesUseCase changeRules, RunWorkspaceUseCase runWorkspace, RecordStateUseCase recordState,
        LoadSettingsUseCase loadSettings, ChangeSettingsUseCase changeSettings,
        LoadPendingChangesUseCase loadPendingChanges, DiscardChangesUseCase discardChanges,
        CommitChangesUseCase commitChanges,
        LoadHistoryUseCase loadHistory, LoadComparisonUseCase loadComparison, LoadCodeChangesUseCase loadCodeChanges,
        LoadCodeDiffUseCase loadCodeDiff, InspectSourcesUseCase inspectSources,
        TestBuildCommandUseCase testBuildCommand, SaveWorkspaceUseCase saveWorkspace,
        GenerateConfigurationUseCase generateConfiguration, LoadAccessOptionsUseCase loadAccessOptions,
        PreviewAccessUseCase previewAccess, SetAccessUseCase setAccess, CompareCodeStatesUseCase compareCodeStates,
        ClearCopiesUseCase clearCopies, LoadCodeStatesUseCase loadCodeStates, CheckCodeStateUseCase checkCodeState,
        ChoosePathUseCase choosePath, LoadApplicationFilesUseCase loadApplicationFiles,
        ReadApplicationFileUseCase readApplicationFile, CheckPathDialogUseCase checkPathDialog,
        OpenInIdeUseCase openInIde) {

    /**
     * Validates the components.
     *
     * @param loadView          not {@code null}
     * @param openWorkspace     not {@code null}
     * @param readSourceFile    not {@code null}
     * @param loadFixOptions    not {@code null}
     * @param previewCorrection not {@code null}
     * @param correctAssignment not {@code null}
     * @param quickRun          not {@code null}
     * @param loadAnalysis      not {@code null}
     * @param startAnalysis     not {@code null}
     * @param loadConfiguration not {@code null}
     * @param previewRuleChange not {@code null}
     * @param changeRules       not {@code null}
     * @param runWorkspace      not {@code null}
     * @param recordState       not {@code null}
     * @param loadSettings      not {@code null}
     * @param changeSettings    not {@code null}
     * @param loadPendingChanges not {@code null}
     * @param discardChanges    not {@code null}
     * @param commitChanges     not {@code null}
     * @param loadHistory       not {@code null}
     * @param loadComparison    not {@code null}
     * @param loadCodeChanges   not {@code null}
     * @param loadCodeDiff      not {@code null}
     * @param inspectSources    not {@code null}
     * @param testBuildCommand  not {@code null}
     * @param saveWorkspace     not {@code null}
     * @param generateConfiguration not {@code null}
     * @param loadAccessOptions not {@code null}
     * @param previewAccess     not {@code null}
     * @param setAccess         not {@code null}
     * @param compareCodeStates use case or {@code null}
     * @param clearCopies       use case or {@code null}
     * @param loadCodeStates    use case or {@code null}
     * @param checkCodeState    use case or {@code null}
     * @param choosePath        use case or {@code null}
     * @param loadApplicationFiles use case or {@code null}
     * @param readApplicationFile use case or {@code null}
     * @param checkPathDialog   use case or {@code null}
     * @param openInIde         use case or {@code null}
     */
    public UiUseCases {
        Objects.requireNonNull(loadView, "loadView");
        Objects.requireNonNull(openWorkspace, "openWorkspace");
        Objects.requireNonNull(readSourceFile, "readSourceFile");
        Objects.requireNonNull(loadFixOptions, "loadFixOptions");
        Objects.requireNonNull(previewCorrection, "previewCorrection");
        Objects.requireNonNull(correctAssignment, "correctAssignment");
        Objects.requireNonNull(quickRun, "quickRun");
        Objects.requireNonNull(loadAnalysis, "loadAnalysis");
        Objects.requireNonNull(startAnalysis, "startAnalysis");
        Objects.requireNonNull(loadConfiguration, "loadConfiguration");
        Objects.requireNonNull(previewRuleChange, "previewRuleChange");
        Objects.requireNonNull(changeRules, "changeRules");
        Objects.requireNonNull(runWorkspace, "runWorkspace");
        Objects.requireNonNull(recordState, "recordState");
        Objects.requireNonNull(loadSettings, "loadSettings");
        Objects.requireNonNull(changeSettings, "changeSettings");
        Objects.requireNonNull(loadPendingChanges, "loadPendingChanges");
        Objects.requireNonNull(discardChanges, "discardChanges");
        Objects.requireNonNull(commitChanges, "commitChanges");
        Objects.requireNonNull(loadHistory, "loadHistory");
        Objects.requireNonNull(loadComparison, "loadComparison");
        Objects.requireNonNull(loadCodeChanges, "loadCodeChanges");
        Objects.requireNonNull(loadCodeDiff, "loadCodeDiff");
        Objects.requireNonNull(inspectSources, "inspectSources");
        Objects.requireNonNull(testBuildCommand, "testBuildCommand");
        Objects.requireNonNull(saveWorkspace, "saveWorkspace");
        Objects.requireNonNull(generateConfiguration, "generateConfiguration");
        Objects.requireNonNull(loadAccessOptions, "loadAccessOptions");
        Objects.requireNonNull(previewAccess, "previewAccess");
        Objects.requireNonNull(setAccess, "setAccess");
    }

    /**
     * Creates the use cases without comparison of states of the code and without clearing copies.
     *
     * @param loadView          see the components
     * @param openWorkspace     see the components
     * @param readSourceFile    see the components
     * @param loadFixOptions    see the components
     * @param previewCorrection see the components
     * @param correctAssignment see the components
     * @param quickRun          see the components
     * @param loadAnalysis      see the components
     * @param startAnalysis     see the components
     * @param loadConfiguration see the components
     * @param previewRuleChange see the components
     * @param changeRules       see the components
     * @param runWorkspace      see the components
     * @param recordState       see the components
     * @param loadSettings      see the components
     * @param changeSettings    see the components
     * @param loadPendingChanges see the components
     * @param discardChanges    see the components
     * @param commitChanges     see the components
     * @param loadHistory       see the components
     * @param loadComparison    see the components
     * @param loadCodeChanges   see the components
     * @param loadCodeDiff      see the components
     * @param inspectSources    see the components
     * @param testBuildCommand  see the components
     * @param saveWorkspace     see the components
     * @param generateConfiguration see the components
     * @param loadAccessOptions see the components
     * @param previewAccess     see the components
     * @param setAccess         see the components
     */
    public UiUseCases(final LoadViewUseCase loadView, final OpenWorkspaceUseCase openWorkspace,
            final ReadSourceFileUseCase readSourceFile, final LoadFixOptionsUseCase loadFixOptions,
            final PreviewCorrectionUseCase previewCorrection, final CorrectAssignmentUseCase correctAssignment,
            final QuickRunUseCase quickRun, final LoadAnalysisViewUseCase loadAnalysis,
            final StartAnalysisUseCase startAnalysis, final LoadConfigurationViewUseCase loadConfiguration,
            final PreviewRuleChangeUseCase previewRuleChange, final ChangeRulesUseCase changeRules,
            final RunWorkspaceUseCase runWorkspace, final RecordStateUseCase recordState,
            final LoadSettingsUseCase loadSettings, final ChangeSettingsUseCase changeSettings,
            final LoadPendingChangesUseCase loadPendingChanges, final DiscardChangesUseCase discardChanges,
            final CommitChangesUseCase commitChanges, final LoadHistoryUseCase loadHistory,
            final LoadComparisonUseCase loadComparison, final LoadCodeChangesUseCase loadCodeChanges,
            final LoadCodeDiffUseCase loadCodeDiff, final InspectSourcesUseCase inspectSources,
            final TestBuildCommandUseCase testBuildCommand, final SaveWorkspaceUseCase saveWorkspace,
            final GenerateConfigurationUseCase generateConfiguration, final LoadAccessOptionsUseCase loadAccessOptions,
            final PreviewAccessUseCase previewAccess, final SetAccessUseCase setAccess) {
        this(loadView, openWorkspace, readSourceFile, loadFixOptions, previewCorrection, correctAssignment, quickRun,
            loadAnalysis, startAnalysis, loadConfiguration, previewRuleChange, changeRules, runWorkspace, recordState,
            loadSettings, changeSettings, loadPendingChanges, discardChanges, commitChanges, loadHistory,
            loadComparison, loadCodeChanges, loadCodeDiff, inspectSources, testBuildCommand, saveWorkspace,
            generateConfiguration, loadAccessOptions, previewAccess, setAccess, null, null, null, null, null, null, null, null,
            null);
    }

    /**
     * Creates the use cases with comparison of states of the code but without the lists of states to choose from.
     *
     * @param loadView          see the components
     * @param openWorkspace     see the components
     * @param readSourceFile    see the components
     * @param loadFixOptions    see the components
     * @param previewCorrection see the components
     * @param correctAssignment see the components
     * @param quickRun          see the components
     * @param loadAnalysis      see the components
     * @param startAnalysis     see the components
     * @param loadConfiguration see the components
     * @param previewRuleChange see the components
     * @param changeRules       see the components
     * @param runWorkspace      see the components
     * @param recordState       see the components
     * @param loadSettings      see the components
     * @param changeSettings    see the components
     * @param loadPendingChanges see the components
     * @param discardChanges    see the components
     * @param commitChanges     see the components
     * @param loadHistory       see the components
     * @param loadComparison    see the components
     * @param loadCodeChanges   see the components
     * @param loadCodeDiff      see the components
     * @param inspectSources    see the components
     * @param testBuildCommand  see the components
     * @param saveWorkspace     see the components
     * @param generateConfiguration see the components
     * @param loadAccessOptions see the components
     * @param previewAccess     see the components
     * @param setAccess         see the components
     * @param compareCodeStates see the components
     * @param clearCopies       see the components
     */
    public UiUseCases(final LoadViewUseCase loadView, final OpenWorkspaceUseCase openWorkspace,
            final ReadSourceFileUseCase readSourceFile, final LoadFixOptionsUseCase loadFixOptions,
            final PreviewCorrectionUseCase previewCorrection, final CorrectAssignmentUseCase correctAssignment,
            final QuickRunUseCase quickRun, final LoadAnalysisViewUseCase loadAnalysis,
            final StartAnalysisUseCase startAnalysis, final LoadConfigurationViewUseCase loadConfiguration,
            final PreviewRuleChangeUseCase previewRuleChange, final ChangeRulesUseCase changeRules,
            final RunWorkspaceUseCase runWorkspace, final RecordStateUseCase recordState,
            final LoadSettingsUseCase loadSettings, final ChangeSettingsUseCase changeSettings,
            final LoadPendingChangesUseCase loadPendingChanges, final DiscardChangesUseCase discardChanges,
            final CommitChangesUseCase commitChanges, final LoadHistoryUseCase loadHistory,
            final LoadComparisonUseCase loadComparison, final LoadCodeChangesUseCase loadCodeChanges,
            final LoadCodeDiffUseCase loadCodeDiff, final InspectSourcesUseCase inspectSources,
            final TestBuildCommandUseCase testBuildCommand, final SaveWorkspaceUseCase saveWorkspace,
            final GenerateConfigurationUseCase generateConfiguration, final LoadAccessOptionsUseCase loadAccessOptions,
            final PreviewAccessUseCase previewAccess, final SetAccessUseCase setAccess,
            final CompareCodeStatesUseCase compareCodeStates, final ClearCopiesUseCase clearCopies) {
        this(loadView, openWorkspace, readSourceFile, loadFixOptions, previewCorrection, correctAssignment, quickRun,
            loadAnalysis, startAnalysis, loadConfiguration, previewRuleChange, changeRules, runWorkspace, recordState,
            loadSettings, changeSettings, loadPendingChanges, discardChanges, commitChanges, loadHistory,
            loadComparison, loadCodeChanges, loadCodeDiff, inspectSources, testBuildCommand, saveWorkspace,
            generateConfiguration, loadAccessOptions, previewAccess, setAccess, compareCodeStates, clearCopies, null,
            null, null, null, null, null, null);
    }
}
