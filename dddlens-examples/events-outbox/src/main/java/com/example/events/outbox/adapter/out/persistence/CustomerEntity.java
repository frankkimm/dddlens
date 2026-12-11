package com.example.events.outbox.adapter.out.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Row of the table customer.
 */
@Entity
@Table(name = "customer")
public class CustomerEntity {

    /** Identifier. */
    @Id
    public String id;

    /** Name. */
    public String name;
}
