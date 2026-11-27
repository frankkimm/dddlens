package com.example.shop.adapter.out.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * A cancelled order in the table {@code cancellations}.
 */
@Entity
@Table(name = "cancellations")
public class CancellationEntity {

    @Id
    private UUID orderId;

    /**
     * Creates the entity for JPA.
     */
    protected CancellationEntity() {
    }

    /**
     * Creates a cancellation.
     *
     * @param orderId the cancelled order
     */
    public CancellationEntity(final UUID orderId) {
        this.orderId = orderId;
    }
}
