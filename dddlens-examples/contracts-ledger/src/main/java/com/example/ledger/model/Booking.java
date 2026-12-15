package com.example.ledger.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * An amount booked under the identifier of an invoice.
 */
@Entity
public class Booking {

    @Id
    private String id;

    private long amount;

    /**
     * For the persistence provider.
     */
    protected Booking() {
    }

    /**
     * Creates a booking.
     *
     * @param id     the identifier of the invoice
     * @param amount the amount
     */
    public Booking(final String id, final long amount) {
        this.id = id;
        this.amount = amount;
    }

    /**
     * The amount.
     *
     * @return the amount
     */
    public long amount() {
        return amount;
    }
}
