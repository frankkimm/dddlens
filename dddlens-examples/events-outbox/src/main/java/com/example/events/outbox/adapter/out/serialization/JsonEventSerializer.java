package com.example.events.outbox.adapter.out.serialization;

import com.example.events.outbox.application.port.out.EventSerializerPort;
import com.example.events.outbox.domain.CustomerRenamed;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Writes the events as JSON.
 */
public class JsonEventSerializer implements EventSerializerPort {

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String serialize(final CustomerRenamed event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (final JsonProcessingException e) {
            throw new IllegalStateException("the event cannot be written", e);
        }
    }
}
