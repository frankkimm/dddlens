package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import java.util.Objects;

/**
 * Shows and changes what dddlens keeps on this computer for all workspaces: the central folder with its caches and
 * start scripts, and the local Maven repository.
 */
public interface ManageMachineUseCase {

    /**
     * Shows the central folder or changes it.
     *
     * @param command what to do
     * @return the settings of this computer and the folder afterwards
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#OUTPUT_FAILED} if the cache cannot be
     *         emptied or the scripts or the settings cannot be written
     */
    Result execute(Command command);

    /**
     * What to do.
     */
    enum Action {
        /** Show only. */
        SHOW,
        /** Keep another Maven repository or central folder. */
        CHANGE,
        /** Empty the caches. */
        CLEAR_CACHE,
        /** Write the start scripts into {@code bin/}. */
        INSTALL_SCRIPTS
    }

    /**
     * What to do, with the new values of a change.
     *
     * @param action          the action
     * @param mavenRepository local Maven repository; empty for the one of Maven, {@code null} to leave it
     * @param home            central folder from the next start on; empty for the default, {@code null} to leave it
     */
    record Command(Action action, String mavenRepository, String home) {

        /**
         * Validates the action.
         *
         * @param action          not {@code null}
         * @param mavenRepository the folder or {@code null}
         * @param home            the folder or {@code null}
         */
        public Command {
            Objects.requireNonNull(action, "action");
        }

        /**
         * An action without values.
         *
         * @param action the action
         */
        public Command(final Action action) {
            this(action, null, null);
        }
    }

    /**
     * The settings of this computer and the central folder.
     *
     * @param settings the settings kept
     * @param folder   the folder as the running process uses it
     */
    record Result(MachineSettings settings, MachineFolder folder) {
    }
}
