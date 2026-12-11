package com.example.events.outbox.domain;

/**
 * A customer.
 *
 * @param id   identifier
 * @param name the name
 */
public record Customer(CustomerId id, String name) {

    /**
     * Renames the customer.
     *
     * @param newName the new name
     * @return the renamed customer
     */
    public Customer rename(final String newName) {
        return new Customer(id, newName);
    }
}
