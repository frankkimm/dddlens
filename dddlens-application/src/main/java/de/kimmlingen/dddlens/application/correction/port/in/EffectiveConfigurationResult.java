package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Result of {@link ShowEffectiveConfigurationUseCase}.
 *
 * @param workspaceFile the workspace file
 * @param applications  the effective configuration per application, in the order of the workspace file
 */
public record EffectiveConfigurationResult(Path workspaceFile, List<EffectiveConfiguration> applications) {

    /**
     * Copies the list.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes empty
     */
    public EffectiveConfigurationResult {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        applications = applications == null ? List.of() : List.copyOf(applications);
    }

    /**
     * The effective configuration of one application.
     *
     * @param application   name of the application
     * @param configFile    the configuration file of the application
     * @param configuration the configuration of the run: the file with the additions of the conventions; what they
     *                      added, decided and cover is in its conventions; {@code null} on failure
     * @param profile       the architecture profile whose rules hold, named or recognised; {@code null} for none
     * @param profileRoles  number of types that got their role from the rules of the profile
     * @param failure       why the configuration could not be built; {@code null} on success
     */
    public record EffectiveConfiguration(String application, Path configFile, DddlensConfiguration configuration,
            String profile, int profileRoles, ApplicationFailure failure) {

        /**
         * Validates the result.
         *
         * @param application   not {@code null}
         * @param configFile    any
         * @param configuration {@code null} only with a failure
         * @param profile       any
         * @param profileRoles  not negative
         * @param failure       {@code null} only with a configuration
         */
        public EffectiveConfiguration {
            Objects.requireNonNull(application, "application");
            if ((configuration == null) == (failure == null)) {
                throw new IllegalArgumentException("either a configuration or a failure");
            }
            if (profileRoles < 0) {
                throw new IllegalArgumentException("profileRoles must not be negative");
            }
        }
    }
}
