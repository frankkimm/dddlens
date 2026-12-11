package de.kimmlingen.dddlens.application.comparison.usecase;

import de.kimmlingen.dddlens.application.comparison.model.AnalysedState;
import de.kimmlingen.dddlens.application.comparison.model.CodeStatesDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesUseCase;
import de.kimmlingen.dddlens.application.comparison.service.CodeStatesService;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.Objects;

/**
 * Compares two states of the code of an application: resolves both, documents each in its copy and compares the
 * exports with the architecture diff. Nothing is written into the workspace or the project.
 */
public class CompareCodeStatesHandler implements CompareCodeStatesUseCase {

    private final WorkspacePreparationService preparation;

    private final CodeStatesService states;

    private final DiffService diffs;

    /**
     * Creates the handler.
     *
     * @param preparation reading the workspace
     * @param states      states of the code
     * @param diffs       comparison of exports
     */
    public CompareCodeStatesHandler(final WorkspacePreparationService preparation, final CodeStatesService states,
            final DiffService diffs) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.states = Objects.requireNonNull(states, "states");
        this.diffs = Objects.requireNonNull(diffs, "diffs");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CodeStatesDiff execute(final CompareCodeStatesCommand command) {
        final Workspace workspace = preparation.load(command.workspaceFile());
        final Application application = workspace.applications().stream()
            .filter(candidate -> candidate.name().equals(command.application())).findFirst()
            .orElseThrow(() -> new DddlensException(DddlensException.INVALID_INPUT, "Unknown application '"
                + command.application() + "' in " + command.workspaceFile()));
        final String fromCommit = states.resolve(application, command.from());
        final String toCommit = states.resolve(application, command.to());
        final WorkspaceProgress progress = command.progress();
        final PreparationProgress preparing = PreparationProgress.of(
            name -> progress.stepStarted(name, Step.BUILD), progress::buildActivity, progress::buildOutputLine,
            progress::buildFinished, name -> progress.stepStarted(name, Step.RESOLUTION));
        progress.applicationStarted(label(application, fromCommit));
        final Runnable analysing = () -> progress.stepStarted(application.name(), Step.ANALYSIS);
        final AnalysedState from = states.analyse(application, workspace.checkouts(), fromCommit,
            command.options(), preparing, analysing);
        if (fromCommit.equals(toCommit)) {
            return new CodeStatesDiff(application.name(), command.from(), command.to(), from, null, null);
        }
        progress.applicationStarted(label(application, toCommit));
        final AnalysedState to = states.analyse(application, workspace.checkouts(), toCommit,
            command.options(), preparing, analysing);
        // the comparison of both exports, shown as the last step
        progress.stepStarted(application.name(), Step.OUTPUT);
        final var diff = diffs.finish(diffs.compare(
            diffs.read(new ModelSource.DirectorySource(from.output(), command.from())),
            diffs.read(new ModelSource.DirectorySource(to.output(), command.to() == null ? "HEAD" : command.to()))),
            command.conditions(), command.output() == null ? DiffOutput.inMemory() : command.output());
        return new CodeStatesDiff(application.name(), command.from(), command.to(), from, to, diff);
    }

    private static String label(final Application application, final String commit) {
        return application.name() + " @ " + commit.substring(0, 12);
    }
}
