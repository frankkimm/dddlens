package com.example.events.outbox.application.port.out;

import java.util.List;

/**
 * Holds the events until they are sent.
 */
public interface OutboxPort {

    /**
     * Appends a serialized event.
     *
     * @param payload the event
     */
    void appendEntry(String payload);

    /**
     * Finds the entries not sent yet.
     *
     * @return identifier and event per entry
     */
    List<String[]> findDue();

    /**
     * Marks an entry as sent.
     *
     * @param entry identifier of the entry
     */
    void markSent(long entry);
}
