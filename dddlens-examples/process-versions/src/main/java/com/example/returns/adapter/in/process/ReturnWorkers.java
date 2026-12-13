package com.example.returns.adapter.in.process;

import io.camunda.client.annotation.JobWorker;

/**
 * Performs the steps of returns.
 */
public class ReturnWorkers {

    /** Inspects the goods. */
    @JobWorker(type = "returns.inspect")
    public void inspect() {
        // performs the step
    }

    /** Refunds the amount. */
    @JobWorker(type = "returns.refund")
    public void refund() {
        // performs the step
    }

    /** Recycles damaged goods; only the newer version of the model has this step. */
    @JobWorker(type = "returns.recycle")
    public void recycle() {
        // performs the step
    }
}
