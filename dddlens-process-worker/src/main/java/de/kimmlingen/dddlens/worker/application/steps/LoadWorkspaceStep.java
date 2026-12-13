package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.model.WorkspaceState;
import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import java.util.Map;
import java.util.Objects;

/**
 * Loads the workspace the web UI has open and hands its applications to the analysis, one instance each.
 */
public class LoadWorkspaceStep implements DocumentationStep {

    private final DddlensPort dddlens;

    /**
     * Creates the step.
     *
     * @param dddlens the web UI of dddlens
     */
    public LoadWorkspaceStep(final DddlensPort dddlens) {
        this.dddlens = Objects.requireNonNull(dddlens, "dddlens");
    }

    @Override
    public String type() {
        return PREFIX + "workspace.load";
    }

    /**
     * {@inheritDoc}.
     *
     * @throws IllegalStateException if the web UI has no workspace open
     */
    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        final WorkspaceState workspace = dddlens.workspace();
        if (!workspace.open()) {
            throw new IllegalStateException("The web UI has no workspace open");
        }
        return Map.of("workspace", workspace.name() == null ? "" : workspace.name(), "anwendungen",
            workspace.applications());
    }
}
