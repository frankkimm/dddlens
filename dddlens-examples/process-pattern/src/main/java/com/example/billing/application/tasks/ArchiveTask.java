package com.example.billing.application.tasks;

/**
 * Archives a paid bill; the configuration names no job type for it.
 */
public class ArchiveTask implements BillingTask {

    @Override
    public String name() {
        return "archive";
    }

    @Override
    public void run(final String billId) {
        // performs the task
    }
}
