package com.example.invoicing.application.steps;

import java.util.Map;

/**
 * A step of the invoicing process; each implementation names its job type.
 */
public interface InvoiceStep {

    /**
     * The job type the step performs.
     *
     * @return the type
     */
    String type();

    /**
     * Performs the step.
     *
     * @param variables the variables of the process
     * @return the variables the step sets
     */
    Map<String, Object> perform(Map<String, Object> variables);
}
