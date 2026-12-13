package com.example.billing.application.tasks;

/**
 * Reminds the customer of an open bill.
 */
public class RemindTask implements BillingTask {

    @Override
    public String name() {
        return "remind";
    }

    @Override
    public void run(final String billId) {
        // performs the task
    }
}
