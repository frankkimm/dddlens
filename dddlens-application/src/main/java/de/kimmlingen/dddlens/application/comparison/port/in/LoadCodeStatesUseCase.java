package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Lists the states of the code of an application to choose from for a comparison: what its project directory has
 * checked out, the last commits on it, its branches and tags.
 */
public interface LoadCodeStatesUseCase {

    /**
     * Lists the states.
     *
     * @param query workspace and application
     * @return the states
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} for an unknown
     *         application or a project directory that is not the root of a repository
     */
    CodeStates execute(CodeStatesQuery query);

    /**
     * Which states to list.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     */
    record CodeStatesQuery(Path workspaceFile, String application) {

        /**
         * Validates the components.
         *
         * @param workspaceFile not {@code null}
         * @param application   not {@code null}
         */
        public CodeStatesQuery {
            Objects.requireNonNull(workspaceFile, "workspaceFile");
            Objects.requireNonNull(application, "application");
        }
    }
}
