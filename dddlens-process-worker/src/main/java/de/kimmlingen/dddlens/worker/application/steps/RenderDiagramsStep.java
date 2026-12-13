package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import java.util.Map;
import java.util.Objects;

/**
 * Starts the full run of the web UI that renders the diagrams and pages of all applications.
 */
public class RenderDiagramsStep implements DocumentationStep {

    private final DddlensPort dddlens;

    /**
     * Creates the step.
     *
     * @param dddlens the web UI of dddlens
     */
    public RenderDiagramsStep(final DddlensPort dddlens) {
        this.dddlens = Objects.requireNonNull(dddlens, "dddlens");
    }

    @Override
    public String type() {
        return PREFIX + "diagrams.render";
    }

    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        return Map.of("lauf", dddlens.render());
    }
}
