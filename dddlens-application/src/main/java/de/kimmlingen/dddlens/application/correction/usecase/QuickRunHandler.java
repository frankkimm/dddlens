package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.QuickRunUseCase;
import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.QuickRunOutputs;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ConfigurationPort;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Runs one application with the shared documentation flow, but without build and with a configuration for a quick
 * run, into the folder of the quick runs.
 */
public class QuickRunHandler implements QuickRunUseCase {

    private static final RunOptions WITHOUT_BUILD = new RunOptions(true, false, null, null);

    private final WorkspacePreparationService preparation;
    private final DocumentationService documentation;
    private final ConfigurationPort configurations;

    /**
     * Creates the handler.
     *
     * @param preparation    loading of the workspace and resolution of an application
     * @param documentation  shared documentation flow
     * @param configurations reading of configurations
     */
    public QuickRunHandler(final WorkspacePreparationService preparation, final DocumentationService documentation,
            final ConfigurationPort configurations) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.documentation = Objects.requireNonNull(documentation, "documentation");
        this.configurations = Objects.requireNonNull(configurations, "configurations");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Result execute(final Command command) {
        final Instant start = Instant.now();
        final Workspace workspace = preparation.load(command.workspaceFile());
        final Application application = workspace.applications().stream()
            .filter(candidate -> candidate.name().equals(command.application())).findFirst()
            .orElseThrow(() -> new DddlensException(DddlensException.INVALID_INPUT, "Unknown application "
                + command.application()));
        if (application.configFile() == null) {
            return failed(application, FailureStage.CONFIGURATION, "The application has no configuration file.",
                start);
        }
        try (Preparation prepared = preparation.prepare(application, workspace.checkouts(), WITHOUT_BUILD,
                PreparationProgress.NONE)) {
            if (prepared.failed()) {
                return failed(application, prepared.failure().stage(), prepared.failure().message(), start);
            }
            final BuiltModel model = documentation.buildModel(configurations.load(application.configFile())
                .forQuickRun(), prepared.input(), application.strict());
            final GeneratedOutput generated = documentation.generate(model, prepared.input(),
                QuickRunOutputs.directory(workspace.file(), application.name()), false);
            return new Result(application.name(), true, null, null, (int) generated.errorCount(),
                (int) generated.warningCount(),
                Duration.between(start, Instant.now()));
        } catch (final DddlensException e) {
            return failed(application, DddlensException.INVALID_CONFIGURATION.equals(e.code())
                ? FailureStage.CONFIGURATION : FailureStage.GENERATION, e.getMessage(), start);
        } catch (final RuntimeException e) {
            return failed(application, FailureStage.GENERATION, String.valueOf(e.getMessage()), start);
        }
    }

    private static Result failed(final Application application, final FailureStage stage, final String message,
            final Instant start) {
        return new Result(application.name(), false, stage.name(), message, 0, 0,
            Duration.between(start, Instant.now()));
    }
}
