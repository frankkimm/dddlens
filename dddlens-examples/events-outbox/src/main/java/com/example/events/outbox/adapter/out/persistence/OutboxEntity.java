package com.example.events.outbox.adapter.out.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Row of the table outbox.
 */
@Entity
@Table(name = "outbox")
public class OutboxEntity {

    /** Identifier. */
    @Id
    public long id;

    /** The serialized event. */
    public String payload;

    /** Whether the entry was sent. */
    public boolean sent;
}
