package com.example.billing.application.tasks;

/**
 * A task of the billing process; the configuration names the job type under its name.
 */
public interface BillingTask {

    /**
     * The name under which the configuration holds the job type.
     *
     * @return the name
     */
    String name();

    /**
     * Performs the task.
     *
     * @param billId the bill
     */
    void run(String billId);
}
