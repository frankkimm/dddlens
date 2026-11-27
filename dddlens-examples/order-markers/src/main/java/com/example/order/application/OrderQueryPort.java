package com.example.order.application;

import java.util.List;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

/**
 * Reads order summaries.
 */
@SecondaryPort
public interface OrderQueryPort {

    /**
     * Finds the summaries of the orders of a customer.
     *
     * @param customer the customer
     * @return the summaries
     */
    List<OrderSummary> findSummaries(String customer);
}
