package com.example.billing.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Stored payment.
 */
@Entity
@Table(name = "payments")
public class PaymentEntity {

    @Id
    private String id;

    private long amount;

    /**
     * Creates an empty entity for the persistence provider.
     */
    protected PaymentEntity() {
    }

    /**
     * Creates the entity.
     *
     * @param id     key
     * @param amount amount
     */
    public PaymentEntity(final String id, final long amount) {
        this.id = id;
        this.amount = amount;
    }
}
