package com.example.events.outbox.application.port.out;

import java.util.List;

/**
 * Notes which customers changed, until the reconciliation picks them up.
 */
public interface CheckpointPort {

    /**
     * Notes a changed customer.
     *
     * @param customer identifier of the customer
     */
    void addCheckpoint(String customer);

    /**
     * Finds the customers changed since the last reconciliation.
     *
     * @return their identifiers
     */
    List<String> findPending();

    /**
     * Removes the checkpoint of a customer once it is reconciled.
     *
     * @param customer identifier of the customer
     */
    void deleteCheckpoint(String customer);
}
