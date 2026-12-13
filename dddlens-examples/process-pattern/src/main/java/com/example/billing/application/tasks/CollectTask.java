package com.example.billing.application.tasks;

/**
 * Collects the amount of a bill.
 */
public class CollectTask implements BillingTask {

    @Override
    public String name() {
        return "collect";
    }

    @Override
    public void run(final String billId) {
        // performs the task
    }
}
