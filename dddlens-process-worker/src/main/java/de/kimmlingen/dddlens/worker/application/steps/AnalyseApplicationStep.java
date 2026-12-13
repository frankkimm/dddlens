package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.model.AnalysisOutcome;
import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Analyses the application of one instance of the step; the model runs one per application of the workspace.
 */
public class AnalyseApplicationStep implements DocumentationStep {

    private final DddlensPort dddlens;

    /**
     * Creates the step.
     *
     * @param dddlens the web UI of dddlens
     */
    public AnalyseApplicationStep(final DddlensPort dddlens) {
        this.dddlens = Objects.requireNonNull(dddlens, "dddlens");
    }

    @Override
    public String type() {
        return PREFIX + "application.analyse";
    }

    /**
     * {@inheritDoc}. The variable {@code analysiert} tells whether the analysis ran to its end, {@code status} how
     * it ended.
     */
    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        final AnalysisOutcome outcome = dddlens.analyse(DocumentationStep.text(variables, "anwendung", ""));
        final Map<String, Object> result = new HashMap<>();
        result.put("analysiert", outcome.finished());
        result.put("status", outcome.status() == null ? "" : outcome.status());
        return result;
    }
}
