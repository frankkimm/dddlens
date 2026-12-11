package com.example.events.outbox.application.port.out;

import com.example.events.outbox.domain.CustomerRenamed;

/**
 * Writes events as text.
 */
public interface EventSerializerPort {

    /**
     * Writes an event.
     *
     * @param event the event
     * @return the text
     */
    String serialize(CustomerRenamed event);
}
