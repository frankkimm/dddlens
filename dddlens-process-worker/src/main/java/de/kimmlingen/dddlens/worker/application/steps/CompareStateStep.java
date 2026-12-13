package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import de.kimmlingen.dddlens.worker.domain.StateComparison;
import java.util.Map;
import java.util.Objects;

/**
 * Compares the analysed state with the last recorded one; new findings go to a person before the pages change.
 */
public class CompareStateStep implements DocumentationStep {

    /** State compared with when the instance names none: the last commit of the workspace. */
    static final String LAST_STATE = "HEAD";

    private final DddlensPort dddlens;

    /**
     * Creates the step.
     *
     * @param dddlens the web UI of dddlens
     */
    public CompareStateStep(final DddlensPort dddlens) {
        this.dddlens = Objects.requireNonNull(dddlens, "dddlens");
    }

    @Override
    public String type() {
        return PREFIX + "state.compare";
    }

    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        final StateComparison comparison = dddlens.compareWithWorking(DocumentationStep.text(variables,
            "letzterStand", LAST_STATE));
        return Map.of("neueBefunde", comparison.newFindings(), "unterschiede", comparison.differences());
    }
}
