package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.application.workspace.model.ClearedCopies;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Lists the copies of states of a workspace and removes those not used for a while; copies a fixed state of the
 * workspace file points to stay unless all are asked for.
 */
public interface ClearCopiesUseCase {

    /**
     * Lists and removes copies.
     *
     * @param command workspace and what to remove
     * @return what was found and what was or would be removed
     */
    ClearedCopies execute(ClearCopiesCommand command);

    /**
     * What to remove.
     *
     * @param workspaceFile the workspace file
     * @param olderThan     only copies not used for this long; {@code null} for every copy
     * @param dryRun        {@code true} to list only
     * @param all           {@code true} to remove also copies of fixed states of the workspace file
     */
    record ClearCopiesCommand(Path workspaceFile, Duration olderThan, boolean dryRun, boolean all) {

        /**
         * Validates the components.
         *
         * @param workspaceFile not {@code null}
         * @param olderThan     duration or {@code null}
         * @param dryRun        list only
         * @param all           also fixed states
         */
        public ClearCopiesCommand {
            Objects.requireNonNull(workspaceFile, "workspaceFile");
        }
    }
}
