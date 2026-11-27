package com.example.orders.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * Stored order.
 */
@Entity
public class OrderEntity {

    @Id
    private Long id;

    private long amount;

    /**
     * Identity.
     *
     * @return the identity
     */
    public Long getId() {
        return id;
    }

    /**
     * Amount in cent.
     *
     * @return the amount
     */
    public long getAmount() {
        return amount;
    }
}
