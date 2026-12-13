package de.kimmlingen.dddlens.worker.application.model;

import java.util.List;

/**
 * The workspace the web UI has open.
 *
 * @param open         whether a workspace is open at all
 * @param name         name of the workspace, {@code null} without one
 * @param applications names of its applications in the order of the workspace file
 */
public record WorkspaceState(boolean open, String name, List<String> applications) {

    /**
     * Copies the list; a missing list is empty.
     *
     * @param open         whether a workspace is open
     * @param name         name of the workspace
     * @param applications names of the applications
     */
    public WorkspaceState {
        applications = applications == null ? List.of() : List.copyOf(applications);
    }
}
