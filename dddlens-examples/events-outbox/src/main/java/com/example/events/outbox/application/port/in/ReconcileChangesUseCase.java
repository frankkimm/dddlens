package com.example.events.outbox.application.port.in;

/**
 * Turns the checkpoints of changed customers into entries of the outbox.
 */
public interface ReconcileChangesUseCase {

    /**
     * Reconciles the pending checkpoints.
     */
    void execute();
}
