package com.example.events.outbox.adapter.out.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Row of the table customer_checkpoint.
 */
@Entity
@Table(name = "customer_checkpoint")
public class CheckpointEntity {

    /** Identifier of the changed customer. */
    @Id
    public String customer;
}
