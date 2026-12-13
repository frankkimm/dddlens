package de.kimmlingen.dddlens.worker.application.steps;

import java.util.Map;

/**
 * One step of the process that brings the architecture documentation up to date; a worker performs it per job.
 */
public interface DocumentationStep {

    /** Prefix of the job types of dddlens in the process models. */
    String PREFIX = "dddlens.";

    /**
     * The job type the step performs.
     *
     * @return the type
     */
    String type();

    /**
     * Performs the step.
     *
     * @param variables the variables of the process instance
     * @return the variables the step sets
     */
    Map<String, Object> perform(Map<String, Object> variables);

    /**
     * A text variable, or a default if the instance has none.
     *
     * @param variables the variables
     * @param name      name of the variable
     * @param fallback  the default
     * @return the value
     */
    static String text(final Map<String, Object> variables, final String name, final String fallback) {
        final Object value = variables.get(name);
        return value == null || value.toString().isBlank() ? fallback : value.toString();
    }
}
