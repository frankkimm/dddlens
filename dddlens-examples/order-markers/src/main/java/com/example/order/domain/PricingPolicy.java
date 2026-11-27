package com.example.order.domain;

import io.domainlifecycles.domain.types.DomainService;

/**
 * Calculates the price of an order.
 */
public class PricingPolicy implements DomainService {

    /**
     * Returns the price of an order.
     *
     * @param order the order
     * @return the price
     */
    public Money priceOf(final Order order) {
        return order.total();
    }
}
