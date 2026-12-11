package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.EffectiveConfigurationResult;
import de.kimmlingen.dddlens.application.correction.port.in.EffectiveConfigurationResult.EffectiveConfiguration;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationCommand;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationUseCase;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.RedundantEntry;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Builds the model of each selected application of a workspace, as a run does, and returns the configuration of the
 * run with what the conventions added, decided and cover.
 */
public class ShowEffectiveConfigurationHandler implements ShowEffectiveConfigurationUseCase {

    private final WorkspacePreparationService preparation;
    private final DocumentationService documentation;

    /**
     * Creates the handler.
     *
     * @param preparation loads the workspace and provides the classes of an application
     * @param documentation builds the model with the configuration of the run
     */
    public ShowEffectiveConfigurationHandler(final WorkspacePreparationService preparation,
            final DocumentationService documentation) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.documentation = Objects.requireNonNull(documentation, "documentation");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public EffectiveConfigurationResult execute(final ShowEffectiveConfigurationCommand command) {
        final Workspace workspace = preparation.select(preparation.load(command.workspaceFile()),
            command.applications());
        final List<EffectiveConfiguration> results = new ArrayList<>();
        for (final Application application : workspace.applications()) {
            try (Preparation prepared = preparation.prepare(application, workspace.checkouts(), command.options(),
                    PreparationProgress.NONE)) {
                results.add(effective(application, prepared));
            }
        }
        return new EffectiveConfigurationResult(workspace.file(), results);
    }

    private EffectiveConfiguration effective(final Application application, final Preparation prepared) {
        if (prepared.failed()) {
            return new EffectiveConfiguration(application.name(), application.configFile(), null, null, 0,
                prepared.failure());
        }
        try {
            final BuiltModel built = documentation.buildModel(application.configFile(), prepared.input(), false);
            // the roles of the profile name it in their source: profileRules:<profile>
            final List<String> fromProfile = built.model().roles().values().stream()
                .flatMap(roles -> Stream.of(roles.dddRole(), roles.hexagonalRole()).flatMap(Optional::stream)
                    .map(ResolvedRole::effective).filter(role -> role.source().kind() == RoleSourceKind.CONVENTION)
                    .map(role -> role.source().ref()).limit(1))
                .toList();
            // the profile also names the entries of the file it covers, if it gives no type a role of its own
            final Stream<String> covering = built.configuration().conventions().report().redundant().stream()
                .map(RedundantEntry::coveredBy).filter(by -> by.startsWith(Convention.PROFILE_RULES.id() + ":"));
            final String named = built.configuration().conventions().profile();
            final String profile = named != null ? named : Stream.concat(fromProfile.stream(), covering).findFirst()
                .map(ref -> ref.substring(ref.indexOf(':') + 1)).orElse(null);
            return new EffectiveConfiguration(application.name(), application.configFile(), built.configuration(),
                profile, fromProfile.size(), null);
        } catch (final DddlensException e) {
            return new EffectiveConfiguration(application.name(), application.configFile(), null, null, 0,
                WorkspacePreparationService.failure(FailureStage.CONFIGURATION, e));
        }
    }
}
