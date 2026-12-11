package com.example.events.outbox.application.port.out;

import com.example.events.outbox.domain.Customer;

/**
 * Stores the customers.
 */
public interface CustomerRepository {

    /**
     * Loads a customer.
     *
     * @param id identifier
     * @return the customer
     */
    Customer load(String id);

    /**
     * Saves a customer.
     *
     * @param customer the customer
     */
    void save(Customer customer);
}
