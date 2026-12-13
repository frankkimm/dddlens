package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.model.RecordedState;
import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Records the rendered outputs as one commit; the pages are published from it, and the next run compares with it.
 */
public class PublishPagesStep implements DocumentationStep {

    /** Message of the commit. */
    static final String MESSAGE = "docs: Architekturdokumentation aktualisiert";

    private final DddlensPort dddlens;

    /**
     * Creates the step.
     *
     * @param dddlens the web UI of dddlens
     */
    public PublishPagesStep(final DddlensPort dddlens) {
        this.dddlens = Objects.requireNonNull(dddlens, "dddlens");
    }

    @Override
    public String type() {
        return PREFIX + "pages.publish";
    }

    /**
     * {@inheritDoc}. The variable {@code letzterStand} becomes the recorded commit if there is one.
     */
    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        final RecordedState state = dddlens.record(MESSAGE);
        final Map<String, Object> result = new HashMap<>();
        result.put("veroeffentlicht", state.committed());
        if (state.committed() && state.commit() != null) {
            result.put("letzterStand", state.commit());
        }
        return result;
    }
}
