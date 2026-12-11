package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Checks a state of the code of an application as typed, before a comparison starts: which commit a branch, tag,
 * commit or another expression of the version control names, as the comparison would resolve it.
 */
public interface CheckCodeStateUseCase {

    /**
     * Checks the state.
     *
     * @param query workspace, application and state
     * @return the commit it names, or why it names none
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} for an unknown
     *         application or a project directory that is not the root of a repository
     */
    CodeStates.Check execute(CheckStateQuery query);

    /**
     * Which state to check.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     * @param state         the state as typed; blank for what the project directory has checked out
     */
    record CheckStateQuery(Path workspaceFile, String application, String state) {

        /**
         * Validates the components.
         *
         * @param workspaceFile not {@code null}
         * @param application   not {@code null}
         * @param state         state or {@code null}
         */
        public CheckStateQuery {
            Objects.requireNonNull(workspaceFile, "workspaceFile");
            Objects.requireNonNull(application, "application");
        }
    }
}
