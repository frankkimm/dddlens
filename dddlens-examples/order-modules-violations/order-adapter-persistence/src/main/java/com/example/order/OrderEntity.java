package com.example.order;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Stored order.
 */
@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    private long id;

    /**
     * Creates an empty entity for the persistence provider.
     */
    protected OrderEntity() {
    }

    /**
     * Creates the entity.
     *
     * @param id key
     */
    public OrderEntity(final long id) {
        this.id = id;
    }
}
